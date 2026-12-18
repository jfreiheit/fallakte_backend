# Wartung

## Updates

- **Sicherheitsupdates** installiert `unattended-upgrades` automatisch. Voraussetzung ist ein intaktes Paketsystem –
  `dpkg --audit` muss leer sein. (Im Dezember 2026 war es durch eine unterbrochene Installation blockiert; dadurch
  hatten sich 78 Updates angestaut.)
- **Monatlich** prüfen: `apt-get -s upgrade | grep -c '^Inst'`; bei Bedarf `apt-get upgrade` und Neustart in einem ruhigen Moment.
- Nach einem Neustart: `systemctl is-active fallakte-api apache2 postgresql 'actions.runner.*'`.
- **Java** (seit #28): Updates aus dem Adoptium-Repo spielt `unattended-upgrades` ein. Ein neues JRE wird erst nach
  `systemctl restart fallakte-api` genutzt; nach Java-Updates daher den Dienst in einem ruhigen Moment neu starten.
- **Speicher:** `free -m` und `systemctl status fallakte-api` (Zeile „Memory“). Das JAR braucht etwa 170 bis 300 MB;
  Swap (1 GB, `/swapfile`) ist nur Puffer und sollte kaum genutzt werden.

## Plattenplatz

Die Platte ist klein (9,8 GB). Größte Verbraucher und was man tun kann:

| Ort | Größe (ca.) | Maßnahme |
|---|---|---|
| `/var/cache/apt` | wächst mit Updates | `apt-get clean` (jederzeit sicher) |
| `/opt/fallakte/backend/releases` | ~280 MB je Release, 3 werden behalten | automatisch; manuell: alte Ordner löschen, **nie** den, auf den `current` zeigt |
| `/opt/fallakte/frontend/releases` | wenige MB | automatisch |
| `/opt/actions-runner` | ~1 GB | alte Runner-Versionen nach Selbst-Update entfernt der Runner selbst |
| `/opt/fallakte/shared/uploads` | Nutzdaten | **nie pauschal löschen** – gehört ins Backup; nur verwaiste Ordner entfernen (siehe unten) |

### Verwaiste Upload-Ordner

Jeder Fall hat seine Dokumente in `/opt/fallakte/shared/uploads/<Fall-ID>/`. Seit #79 löscht die Anwendung den Ordner
mit dem Fall. Bleibt doch einer zurück, z. B. aus der Zeit davor oder weil das Löschen scheiterte (Warnung
„Upload-Ordner von Fall … konnte nicht vollständig gelöscht werden“ im Journal), wird er so gefunden und entfernt.

1. Nur anzeigen (ändert nichts), als root:

```bash
U=/opt/fallakte/shared/uploads
IDS=$(runuser -u postgres -- psql -d gaw -tAc 'select id from cases')
for d in "$U"/*/; do n=$(basename "$d"); echo "$IDS" | grep -qx "$n" || echo "$n $(find "$d" -type f | wc -l) Dateien"; done | tee /root/verwaiste-uploads.txt
```

2. Liste prüfen, dann genau diese Ordner löschen (nur rein numerische Namen):

```bash
while read -r n rest; do case "$n" in ''|*[!0-9]*) echo "übersprungen: $n";; *) rm -rf -- "/opt/fallakte/shared/uploads/$n" && echo "gelöscht: $n";; esac; done < /root/verwaiste-uploads.txt
rm -f /root/verwaiste-uploads.txt
```

Gelöschte Dokumente sind danach noch bis zu 7 Tage in den Upload-Sicherungen (`/var/backups/fallakte/uploads_*.tgz`)
und in der VM-Sicherung der HTW enthalten; dann sind sie verschwunden.

## Datenbank: Eigentümer der Objekte

Flyway-Migrationen laufen beim Start des Backends als `gaw_user`. `ALTER TABLE` und `ALTER TYPE` darf in PostgreSQL nur
der **Eigentümer** des Objekts ausführen. Deshalb müssen alle Tabellen, Sequenzen und Typen im Schema `public`
`gaw_user` gehören. Lese- und Schreibrechte allein genügen nicht.

**Zur Vorgeschichte:** Bis 2026-12-18 gehörten `kfza_assessments`, `form_documents`, `_prisma_migrations` und der Typ
`BemStatus` noch der alten Rolle `fallakte`. Die erste Migration nach der Umstellung, V2 aus #83, scheiterte daran. Der
Deploy fiel automatisch zurück, PostgreSQL rollte V2 vollständig zurück, und es gingen keine Daten verloren. Danach wurde
der Eigentümer korrigiert.

Prüfen, als root. Beide Abfragen müssen **leer** sein:

```bash
runuser -u postgres -- psql -d gaw -c "select c.relname, c.relkind, r.rolname from pg_class c join pg_roles r on r.oid=c.relowner join pg_namespace n on n.oid=c.relnamespace where n.nspname='public' and r.rolname<>'gaw_user' order by 2,1"
runuser -u postgres -- psql -d gaw -c "select t.typname, r.rolname from pg_type t join pg_roles r on r.oid=t.typowner join pg_namespace n on n.oid=t.typnamespace where n.nspname='public' and t.typtype in ('e','c','d') and t.typrelid = 0 and r.rolname<>'gaw_user'"
```

Korrigieren: Bei Tabellen genügt `ALTER TABLE public.<name> OWNER TO gaw_user;`, denn zugehörige ID-Sequenzen und
Indizes wechseln automatisch mit. Bei Typen heißt es `ALTER TYPE public."<Name>" OWNER TO gaw_user;`.

**Wann prüfen?** Nach jeder Wiederherstellung aus einer Sicherung, die vor dem 2026-12-18, 16:37 entstand. Diese Dumps
enthalten noch die alten Eigentümer, und `pg_restore` übernimmt sie. Außerdem, wenn ein Deploy mit „Migration of schema …
failed“ im Journal zurückfällt.

## Runner

- Status auf GitHub: *Repo → Settings → Actions → Runners* (beide müssen „Idle“ oder „Active“ sein).
- Auf gaw: `systemctl status 'actions.runner.*'`, Logs: `journalctl -u 'actions.runner.*' -n 50`.
- Die Runner **aktualisieren sich selbst**. Ist ein Runner länger offline, akzeptiert GitHub ihn ggf. nicht mehr →
  neu registrieren (siehe [server.md](./server.md#neu-einrichten-kurzfassung), Schritt 6, mit `--replace`).
- Runner entfernen: im Runner-Ordner `./svc.sh stop && ./svc.sh uninstall`, dann
  `sudo -u fallakte-deploy ./config.sh remove --token <Token aus den Repo-Einstellungen>`.

## Backups

Zwei Ebenen (US-10, #55):

1. **VM-Sicherung durch die HTW** – täglich, ganzer Server, zweiter Standort.
2. **Konsistente Anwendungssicherung** – täglich **01:30 Uhr** (vor der VM-Sicherung) durch `fallakte-backup.timer`:
   `pg_dump -Fc` der Datenbank `gaw` und `tar` von `/opt/fallakte/shared/uploads` nach `/var/backups/fallakte/`
   (nur root, 7 Tage). Die VM-Sicherung enthält damit immer einen sauberen, einzeln wiederherstellbaren Stand –
   ein Abbild der laufenden Datenbank allein wäre nur „absturzkonsistent“.

Dateien im Repo: [`ops/backup/`](../../ops/backup/) (Skript, Status-Skript, systemd-Service und -Timer).

### Prüfen

```bash
fallakte-backup-status          # Alter der letzten Sicherung, vorhandene Dateien, nächster Lauf (Exit 1 = älter als 26 h)
journalctl -u fallakte-backup -n 20
systemctl --failed              # ein fehlgeschlagener Lauf erscheint hier
```

### Sofort sichern (z. B. vor riskanten Änderungen)

```bash
systemctl start fallakte-backup && fallakte-backup-status
```

### Installation (einmalig, als root)

Dateien aus einem festen Commit laden und Prüfsummen vergleichen (Werte stehen im Installations-Kommentar von #56):

```bash
C=<commit>; B=https://raw.githubusercontent.com/jfreiheit/fallakte_backend/$C/ops/backup
curl -fsSL -o /usr/local/sbin/fallakte-backup        $B/fallakte-backup.sh
curl -fsSL -o /usr/local/sbin/fallakte-backup-status $B/fallakte-backup-status.sh
curl -fsSL -o /etc/systemd/system/fallakte-backup.service $B/fallakte-backup.service
curl -fsSL -o /etc/systemd/system/fallakte-backup.timer   $B/fallakte-backup.timer
sha256sum /usr/local/sbin/fallakte-backup* /etc/systemd/system/fallakte-backup.*   # mit den veröffentlichten Werten vergleichen
chmod 755 /usr/local/sbin/fallakte-backup /usr/local/sbin/fallakte-backup-status
systemctl daemon-reload && systemctl enable --now fallakte-backup.timer
```

### Wiederherstellung proben (ohne Eingriff in die Produktion)

Spielt die neueste Sicherung in eine **Test-Datenbank** ein und vergleicht Anzahl und Inhalt (MD5) jeder Tabelle sowie
alle Uploads mit der Produktion. Danach wird alles wieder gelöscht. Empfohlen: nach größeren Änderungen und etwa
halbjährlich. Abweichungen sind normal, wenn seit der Sicherung in der App gearbeitet wurde.

```bash
D=$(ls -t /var/backups/fallakte/gaw_*.dump | head -1); U=$(ls -t /var/backups/fallakte/uploads_*.tgz | head -1); echo "Teste: $D und $U"
runuser -u postgres -- createdb gaw_restore_test && runuser -u postgres -- pg_restore --no-owner --no-acl -d gaw_restore_test < "$D" && echo "RESTORE OK"
for t in users cases form_documents kfza_assessments attachments termine _prisma_migrations flyway_schema_history; do
  q="select count(*) || ' / ' || coalesce(md5(string_agg(x::text, '|' order by x::text)), '-') from $t x"
  a=$(runuser -u postgres -- psql -tAc "$q" gaw); b=$(runuser -u postgres -- psql -tAc "$q" gaw_restore_test)
  [ "$a" = "$b" ] && s=GLEICH || s=ABWEICHUNG; printf '%-18s %-7s Anzahl Prod=%s Restore=%s\n' "$t" "$s" "${a%% *}" "${b%% *}"
done
T=$(mktemp -d /root/restore-test.XXXXXX); tar xzf "$U" -C "$T" && diff -r "$T/uploads" /opt/fallakte/shared/uploads && echo "UPLOADS IDENTISCH ($(find "$T/uploads" -type f | wc -l) Dateien)"
runuser -u postgres -- dropdb gaw_restore_test; rm -rf "$T"
```

Letzte Probe: **2026-12-03**, alle 7 Tabellen und beide Uploads identisch (#57).

### Ernstfall: Produktion aus einer Sicherung wiederherstellen

Als root. Der aktuelle Stand wird **nicht gelöscht**, sondern umbenannt – so kann man zurück.

```bash
D=/var/backups/fallakte/gaw_<DATUM>.dump; U=/var/backups/fallakte/uploads_<DATUM>.tgz   # gewünschten Stand wählen (ls -l /var/backups/fallakte)
systemctl start fallakte-backup            # 1. aktuellen (kaputten) Stand trotzdem noch sichern, falls möglich
systemctl stop fallakte-api                # 2. App anhalten
ALT=gaw_alt_$(date +%Y%m%d_%H%M)
O=$(runuser -u postgres -- psql -tAc "select pg_get_userbyid(datdba) from pg_database where datname='gaw'" postgres)
runuser -u postgres -- psql -c "alter database gaw rename to $ALT" postgres            # 3. alte DB beiseitelegen
runuser -u postgres -- createdb -O "$O" gaw && runuser -u postgres -- pg_restore -d gaw < "$D" && echo "DB OK"   # 4. einspielen (Besitzer/Rechte bleiben)
mv /opt/fallakte/shared/uploads /opt/fallakte/shared/uploads.$ALT                    # 5. Uploads tauschen
tar xzf "$U" -C /opt/fallakte/shared && ls -ln /opt/fallakte/shared                  #    (tar als root behält Besitzer)
systemctl start fallakte-api && sleep 3 && curl -fsS http://localhost:3000/api/health  # 6. starten + prüfen
```

Danach die [Eigentümer der Datenbankobjekte](#datenbank-eigentümer-der-objekte) prüfen. Ältere Dumps enthalten noch
die Rolle `fallakte`. Dann in der App anmelden und Stichproben machen. Erst wenn alles passt (einige Tage später), aufräumen:
`runuser -u postgres -- dropdb gaw_alt_…` und `rm -rf /opt/fallakte/shared/uploads.gaw_alt_…`.
**Zurück zum alten Stand:** API stoppen, `gaw` löschen, `gaw_alt_…` wieder in `gaw` umbenennen, Uploads-Ordner zurücktauschen.

**Nur ein einzelnes Dokument zurückholen:** `tar tzf "$U"` zeigt den Inhalt; einzelne Datei mit
`tar xzf "$U" -C /opt/fallakte/shared uploads/<pfad>` zurückschreiben.

**Ältere Stände als 7 Tage** liegen nur in der VM-Sicherung der HTW: dort `/var/backups/fallakte/` des gewünschten
Tages anfordern und wie oben einspielen.
