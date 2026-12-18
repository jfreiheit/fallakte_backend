# Umstellung der Produktion auf das Spring-Boot-Backend (#28)

Grundlage: [ADR 0006](../adr/0006-umstellung-und-rueckweg.md). Alle Befehle **als root auf gaw**, Block für Block.
Die Blöcke enthalten bewusst kein `set -e` (das würde die SSH-Sitzung beenden). Nach jedem Block die Ausgabe prüfen.

Überblick:

1. **Vorbereitung** (jederzeit, ohne Auswirkung auf den Betrieb): Java 25, Swap-Datei, `.env` prüfen, Drop-ins ablegen
2. **Generalprobe** mit einer Kopie der Produktionsdaten: Spring und danach der Rückweg zu Express
3. **Umstellung** im Wartungsfenster (etwa 5 Minuten): frisches Backup, Drop-in tauschen, Neustart, Health-Check
4. **Regressions-Checkliste** in Produktion ([regressions-checkliste.md](./regressions-checkliste.md))

Seit dem Merge von #28 liefert jeder Merge auf `main` ein JAR nach `/opt/fallakte/backend/releases/<commit>/` aus.
Solange der Dienst noch Node startet, wird die Release **nur bereitgestellt** (Hinweis im Job „Deployment gaw“):
`current` bleibt auf Express, und der Dienst wird nicht neu gestartet.

> **Durchgeführt am 2026-12-18** (Release `9efee4e`): Vorbereitung, Generalprobe und Umstellung ohne Fehler; Start in
> 13 s, rund 1,3 GB RAM frei, Swap ungenutzt. `JWT_SECRET` war 31 Zeichen lang und wurde ersetzt. Regressions-Checkliste
> in Produktion ohne Befund. Die Anleitung bleibt für den Rückweg (Abschnitt 4) und als Vorlage stehen.

## 1. Vorbereitung

### 1.1 Java 25 (Temurin, Adoptium-apt-Repo)

```bash
install -d -m 0755 /etc/apt/keyrings
curl -fsSL https://packages.adoptium.net/artifactory/api/gpg/key/public | gpg --dearmor -o /etc/apt/keyrings/adoptium.gpg
echo "deb [signed-by=/etc/apt/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb trixie main" > /etc/apt/sources.list.d/adoptium.list
apt-get update && apt-get install -y temurin-25-jre
java -version
# Sicherheitsupdates für Java automatisch einspielen (das Repo meldet sich als Origin "Artifactory")
printf 'Unattended-Upgrade::Origins-Pattern {\n  "origin=Artifactory,site=packages.adoptium.net";\n};\n' > /etc/apt/apt.conf.d/51unattended-upgrades-adoptium
unattended-upgrade --dry-run -d 2>&1 | grep -i -m3 "adoptium\|artifactory"
```

Erwartet: `openjdk version "25…" … Temurin`; die letzte Zeile zeigt das Adoptium-Repo unter den erlaubten Quellen.

### 1.2 Swap-Datei (1 GB, Puffer für Speicherspitzen)

```bash
df -h / | tail -1
fallocate -l 1G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
grep -q '^/swapfile ' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
echo 'vm.swappiness=10' > /etc/sysctl.d/90-fallakte-swap.conf && sysctl -p /etc/sysctl.d/90-fallakte-swap.conf
free -m
```

### 1.3 `.env` prüfen (gibt keine Werte aus)

```bash
grep -o '^[A-Z_]*=' /opt/fallakte/.env
awk '/^JWT_SECRET=/{v=substr($0, index($0,"=")+1); gsub(/^["\x27]|["\x27]$/,"",v); print "JWT_SECRET-Länge:", length(v)}' /opt/fallakte/.env
```

Spring startet nur mit `JWT_SECRET` ab 32 Zeichen. Ist der Wert kürzer, wird er ersetzt (alle Anmeldungen werden bei der
Umstellung ohnehin ungültig):

```bash
cp -p /opt/fallakte/.env /opt/fallakte/.env.vor-spring
NEU=$(openssl rand -base64 48 | tr -d '\n/+=' | cut -c1-48); sed -i "s|^JWT_SECRET=.*|JWT_SECRET=$NEU|" /opt/fallakte/.env; unset NEU
awk '/^JWT_SECRET=/{v=substr($0, index($0,"=")+1); print "JWT_SECRET-Länge:", length(v)}' /opt/fallakte/.env
```

Hinweis: Express liest dieselbe `.env`. Ein neues Secret meldet nur alle Benutzer:innen ab, sonst ändert sich nichts.
`CORS_ORIGIN` braucht Spring nicht (Apache liefert Frontend und API unter derselben Adresse aus); die Variable kann bis #75 stehen bleiben.

### 1.4 Drop-ins für Spring und den Rückweg ablegen

```bash
install -d -m 0750 /opt/fallakte/rueckweg
# Rückweg: exakt der Drop-in, mit dem Express heute läuft
cp -p /etc/systemd/system/fallakte-api.service.d/github-deploy.conf /opt/fallakte/rueckweg/github-deploy.conf.express
curl -fsSL https://raw.githubusercontent.com/jfreiheit/fallakte_backend/main/ops/systemd/github-deploy.conf -o /opt/fallakte/rueckweg/github-deploy.conf.spring
grep -n 'ExecStart=' /opt/fallakte/rueckweg/*
```

Erwartet: `…express` startet `/usr/bin/node dist/index.js`, `…spring` startet `/usr/bin/java … -jar fallakte-backend.jar`.

## 2. Generalprobe mit einer Kopie der Produktionsdaten

Der Produktionsbetrieb läuft dabei unverändert weiter. Die Kopie heißt `gaw_cutover_test`, Spring läuft auf Port 3001
und Express auf Port 3002. Beide Ports sind nur lokal erreichbar.

### 2.1 Kopie anlegen, Spring dagegen starten

```bash
J=$(ls -1t /opt/fallakte/backend/releases/*/fallakte-backend.jar | head -1); echo "JAR: $J"
D=$(ls -t /var/backups/fallakte/gaw_*.dump | head -1); echo "Backup: $D"
set -a; . /opt/fallakte/.env; set +a
DBUSER=$(echo "$DATABASE_URL" | sed -E 's|^[a-z]+://([^:]+):.*|\1|'); echo "DB-Benutzer: $DBUSER"
TESTURL=$(echo "$DATABASE_URL" | sed -E 's#/gaw(\?|$)#/gaw_cutover_test\1#'); echo "$TESTURL" | sed -E 's#//[^@]*@#//***@#'
runuser -u postgres -- createdb -O "$DBUSER" gaw_cutover_test && runuser -u postgres -- pg_restore --no-owner --no-acl --role="$DBUSER" -d gaw_cutover_test < "$D" && echo "RESTORE OK"
runuser -u fallakte -- env DATABASE_URL="$TESTURL" JWT_SECRET="$JWT_SECRET" PORT=3001 UPLOAD_DIR=/opt/fallakte/shared/uploads \
  java -Xmx256m -jar "$J" > /tmp/probe-spring.log 2>&1 & echo "Spring-PID $!"
curl -s --retry 60 --retry-delay 2 --retry-connrefused -f http://127.0.0.1:3001/api/health; echo
grep -E "Flyway|Successfully|Demo-Daten|ERROR" /tmp/probe-spring.log | cut -c1-200
runuser -u postgres -- psql -d gaw_cutover_test -c 'select version, description, success from flyway_schema_history'
```

Erwartet: `{"status":"ok",…}`; die Flyway-Tabelle enthält genau eine Zeile `1 | Prisma-Schema (Express-Backend) | t`
(Baseline, an den Daten ändert sich nichts). Kein `ERROR`, keine Demo-Daten (das Profil `dev` ist nicht aktiv).

### 2.2 Anmeldung (bcrypt) und Daten prüfen

```bash
# Passwort wird nicht angezeigt; enthält es " oder \, den Login im Browser gegen Port 3001 per SSH-Tunnel prüfen
read -r -p "Admin-Benutzername: " AU; read -r -s -p "Passwort: " AP; echo
curl -s -o /tmp/login.json -w 'Login HTTP %{http_code}\n' -H 'Content-Type: application/json' \
  -d "$(printf '{"username":"%s","password":"%s"}' "$AU" "$AP")" http://127.0.0.1:3001/api/auth/login; unset AP
TA=$(sed -E 's/.*"token":"([^"]+)".*/\1/' /tmp/login.json); rm -f /tmp/login.json
echo "API (Fallmanager: Fälle):"; curl -s -H "Authorization: Bearer $TA" http://127.0.0.1:3001/api/users | grep -oE '"username":"[^"]*"|"cases":[0-9]+' | paste - -
echo "DB:"; runuser -u postgres -- psql -d gaw_cutover_test -tAc "select u.username, count(c.id) from users u left join cases c on c.\"userId\"=u.id where u.role='fallmanager' group by u.username order by u.username"
```

Erwartet: `Login HTTP 200`; die Fallzahlen aus API und Datenbank stimmen überein.

Anhänge: Ein Token für den Fallmanager mit den meisten Dokumenten wird lokal signiert. Die Kopie und der Port sind nur
lokal erreichbar. Damit wird ein vorhandenes Dokument heruntergeladen und mit der Datei auf der Platte verglichen:

```bash
read -r CID AID FM SN < <(runuser -u postgres -- psql -d gaw_cutover_test -tA -F' ' -c "select a.\"caseId\", a.id, c.\"userId\", a.\"storedName\" from attachments a join cases c on c.id=a.\"caseId\" order by a.\"uploadedAt\" desc limit 1")
FN=$(runuser -u postgres -- psql -d gaw_cutover_test -tAc "select username from users where id=$FM")
b64() { openssl base64 -A | tr '+/' '-_' | tr -d '='; }; NOW=$(date +%s)
H=$(printf '{"alg":"HS256","typ":"JWT"}' | b64); P=$(printf '{"sub":%s,"username":"%s","role":"fallmanager","iat":%s,"exp":%s}' "$FM" "$FN" "$NOW" $((NOW+600)) | b64)
TF="$H.$P.$(printf '%s.%s' "$H" "$P" | openssl dgst -sha256 -hmac "$JWT_SECRET" -binary | b64)"
echo "Fälle von $FN laut API: $(curl -s -H "Authorization: Bearer $TF" http://127.0.0.1:3001/api/cases | grep -o '"id":' | wc -l)"
curl -s -D - -o /tmp/probe-dl -H "Authorization: Bearer $TF" "http://127.0.0.1:3001/api/cases/$CID/attachments/$AID/download" | grep -iE '^HTTP|^content-(type|disposition)'
sha256sum /tmp/probe-dl "/opt/fallakte/shared/uploads/$CID/$SN" | awk '{print $1}' | uniq -c; rm -f /tmp/probe-dl
```

Erwartet: `HTTP/1.1 200`, passender `Content-Type`. Die letzte Zeile zeigt **eine** Prüfsumme mit der Anzahl `2`, die
heruntergeladene Datei ist also identisch mit der auf der Platte.

### 2.3 Rückweg proben: Express gegen dieselbe Kopie (jetzt mit Flyway-Tabelle)

```bash
pkill -u fallakte -f "java -Xmx256m -jar $J"; sleep 3
EX=$(ls -1dt /opt/fallakte/backend/releases/*/ | while read -r d; do [ -f "$d/dist/index.js" ] && { echo "${d%/}"; break; }; done); echo "Express-Release: $EX"
runuser -u fallakte -- env DATABASE_URL="$TESTURL" CHECKPOINT_DISABLE=1 sh -c "cd $EX && node_modules/.bin/prisma migrate deploy" 2>&1 | tail -3
# absoluter Pfad: unterscheidet die Probe vom Dienst (der startet "node dist/index.js")
runuser -u fallakte -- env DATABASE_URL="$TESTURL" JWT_SECRET="$JWT_SECRET" PORT=3002 node "$EX/dist/index.js" > /tmp/probe-express.log 2>&1 &
curl -s --retry 30 --retry-delay 1 --retry-connrefused -f http://127.0.0.1:3002/api/health; echo
echo "Fälle von $FN laut Express: $(curl -s -H "Authorization: Bearer $TF" http://127.0.0.1:3002/api/cases | grep -o '"id":' | wc -l)"
```

Erwartet: `No pending migrations to apply`, Health ok, dieselbe Fallzahl wie bei Spring. Spring-Tokens gelten bei Express (gleiches Secret).

### 2.4 Aufräumen

```bash
pkill -u fallakte -f "node $EX/dist/index.js"; sleep 2
runuser -u postgres -- dropdb gaw_cutover_test && echo "Kopie gelöscht"
rm -f /tmp/probe-spring.log /tmp/probe-express.log; unset TA TF JWT_SECRET DATABASE_URL TESTURL
systemctl is-active fallakte-api && curl -s http://127.0.0.1:3000/api/health; echo
```

`pkill` trifft nur die Probe (absoluter Pfad), nicht den Dienst. Die letzte Zeile muss `active` und Health ok zeigen.

## 3. Umstellung (Wartungsfenster)

Alle Benutzer:innen müssen sich danach einmal neu anmelden. Vorher Bescheid geben.

```bash
B=/opt/fallakte/backend
REL=$(ls -1dt $B/releases/*/ | while read -r d; do [ -f "$d/fallakte-backend.jar" ] && { echo "${d%/}"; break; }; done); echo "Spring-Release: $REL"
ALT=$(readlink -f $B/current); echo "Express-Release (Rückweg): $ALT"
systemctl start fallakte-backup.service; ls -lt /var/backups/fallakte | head -3
if [ -z "$REL" ] || [ -z "$(find /var/backups/fallakte -name 'gaw_*.dump' -mmin -10)" ]; then
  echo "=== ABBRUCH: kein Spring-Release oder kein frisches Backup – nichts geändert ==="
else
  cp /opt/fallakte/rueckweg/github-deploy.conf.spring /etc/systemd/system/fallakte-api.service.d/github-deploy.conf
  ln -sfn "$REL" $B/current.new && mv -T $B/current.new $B/current
  systemctl daemon-reload && systemctl restart fallakte-api
  if curl -sf --retry 45 --retry-delay 2 --retry-connrefused http://127.0.0.1:3000/api/health; then
    echo; echo "=== SPRING LIVE ==="; journalctl -u fallakte-api -n 5 --no-pager | cut -c1-200
    systemctl show -p ExecStart --value fallakte-api.service | grep -o 'java[^;]*jar'
    free -m | grep -E "Speicher|Swap"
  else
    echo "=== FEHLER – Rückweg zu Express ==="; journalctl -u fallakte-api -n 40 --no-pager | cut -c1-200
    cp /opt/fallakte/rueckweg/github-deploy.conf.express /etc/systemd/system/fallakte-api.service.d/github-deploy.conf
    ln -sfn "$ALT" $B/current.new && mv -T $B/current.new $B/current
    systemctl daemon-reload && systemctl restart fallakte-api
    curl -s --retry 30 --retry-delay 2 --retry-connrefused http://127.0.0.1:3000/api/health; echo
  fi
fi
```

Erwartet: frische Sicherungsdateien von eben (ohne frisches Datenbank-Backup bricht der Block ab, ohne etwas zu ändern),
danach `=== SPRING LIVE ===` und die Startzeile mit `java … jar`.
Von außen prüfen: <https://gaw.f4.htw-berlin.de/api/health>. Danach die [Regressions-Checkliste](./regressions-checkliste.md) durchgehen.

## 4. Rückweg zu Express (falls später ein Fehler auffällt)

Solange #75 nicht erledigt ist, behält der Deploy-Job die letzte Express-Release.

**Seit #83 (Migration V2):** Express läuft weiter, weil die neuen Spalten von `kfza_assessments` Standardwerte haben.
Es zeigt aber KFZA-Entwürfe als Auswertungen an und kennt keine Maßnahmen. Vor dem Umschalten deshalb Entwürfe löschen:
`runuser -u postgres -- psql -d gaw -c "DELETE FROM kfza_assessments WHERE status = 'entwurf'"`
([ADR 0007](../adr/0007-kfza-entwurf-und-massnahmen.md)).

```bash
B=/opt/fallakte/backend
EX=$(ls -1dt $B/releases/*/ | while read -r d; do [ -f "$d/dist/index.js" ] && { echo "${d%/}"; break; }; done); echo "Express-Release: $EX"
cp /opt/fallakte/rueckweg/github-deploy.conf.express /etc/systemd/system/fallakte-api.service.d/github-deploy.conf
ln -sfn "$EX" $B/current.new && mv -T $B/current.new $B/current
systemctl daemon-reload && systemctl restart fallakte-api
curl -s --retry 30 --retry-delay 2 --retry-connrefused http://127.0.0.1:3000/api/health; echo
```

Die Datenbank bleibt dabei gültig: Flyway hat nur die Tabelle `flyway_schema_history` ergänzt, Prisma ignoriert sie.
Daten, die unter Spring entstanden sind, bleiben erhalten. Danach legen weitere Merges auf `main` nur noch bereit
(der Job erkennt, dass der Dienst Node startet). Zurück zu Spring geht es mit Abschnitt 3.
