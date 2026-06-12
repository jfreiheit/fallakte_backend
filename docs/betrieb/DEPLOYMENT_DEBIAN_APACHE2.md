# Deployment auf Debian 13 + Apache2

Diese App besteht aus:
- Frontend: Angular 21 (statische Build-Dateien)
- Backend: Express + TypeScript + Prisma + PostgreSQL

Empfohlene Architektur:
- Apache2 dient als Webserver und Reverse Proxy
- Backend läuft als systemd-Service auf Port 3000
- PostgreSQL läuft auf dem Server oder auf einem separaten Host

---

## 1. Server vorbereiten

### 1.1 Basispakete installieren

```bash
sudo apt update
sudo apt install -y apache2 git curl ca-certificates gnupg lsb-release
```

### 1.2 Node.js + npm installieren

Auf Debian 13 ist Node.js oft nicht aktuell genug. Am besten über NodeSource:

```bash
curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash -
sudo apt install -y nodejs
node -v
npm -v
```

### 1.3 PostgreSQL installieren (falls lokal auf dem Server)

```bash
sudo apt install -y postgresql postgresql-contrib
sudo -u postgres createuser --superuser deploy
sudo -u postgres createdb gaw
```

Wenn du PostgreSQL auf einem anderen Host betreibst, dann nur die Verbindung konfigurieren.

### 1.4 App-Benutzer anlegen

```bash
id fallakte || sudo useradd -r -s /usr/sbin/nologin -d /opt/fallakte fallakte
sudo mkdir -p /opt/fallakte/releases /opt/fallakte/current
sudo chown -R fallakte:fallakte /opt/fallakte
```

Falls der Nutzer bereits existiert, einfach die bestehenden Berechtigungen übernehmen. Ein Login über `su fallakte` ist hier nicht erforderlich; der Service nutzt ihn nur als systemd-Benutzer.

Wichtig: `/opt/fallakte/current` ist der aktive Deploy-Ordner. Für ein robustes GitLab-Setup ist es besser, den Code in `/opt/fallakte/releases/<commit-sha>` zu deployen und dann `current` auf diesen Release-Ordner zu verlinken.

---

## 2. Datenbank vorbereiten

Die App nutzt in `backend/.env` die Variable `DATABASE_URL`.

Beispiel für lokalen PostgreSQL-Server:

```bash
sudo -u postgres psql
CREATE ROLE fallakte LOGIN PASSWORD 'set-a-strong-password';
ALTER ROLE fallakte WITH SUPERUSER;
CREATE DATABASE gaw OWNER fallakte;
\q
```

Wichtig: Die echte `DATABASE_URL` muss auf dem Server in `/opt/fallakte/current/backend/.env` liegen.

Beispiel:

```env
DATABASE_URL="postgresql://fallakte:YOUR_PASSWORD@127.0.0.1:5432/gaw?schema=public"
PORT=3000
CORS_ORIGIN="https://fallakte.example.com"
```

---

## 3. Backend als systemd-Service starten

Datei: `/etc/systemd/system/fallakte-api.service`

```ini
[Unit]
Description=Fallakte API
After=network.target

[Service]
Type=simple
User=fallakte
WorkingDirectory=/opt/fallakte/current/backend
Environment=NODE_ENV=production
Environment=PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin
ExecStart=/usr/local/bin/npm run start
Restart=always
RestartSec=5

[Install]
WantedBy=multi-user.target
```

Dann aktivieren:

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now fallakte-api.service
sudo systemctl status fallakte-api.service
```

Wichtig: Wenn Node über `nvm` installiert wurde, muss `npm` und `node` über einen systemweiten Pfad erreichbar sein. Der einfachste und sichere Weg ist, Node über die Debian-Pakete zu installieren oder den `nvm`-Pfad in `/usr/local/bin` als echte ausführbare Datei zu verlinken und die Rechte sauber zu setzen.

Zusätzlich muss `WorkingDirectory` auf den Release-Ordner zeigen, z. B. `/opt/fallakte/current/backend`, und dort muss `dist/index.js` wirklich existieren. Wenn `current` auf `/opt/fallakte/releases/<sha>` zeigt, ist das der Pfad, den der Service verwenden soll.

Beispiel mit `nvm`:

```bash
sudo ln -sf /root/.nvm/versions/node/v22.22.3/bin/node /usr/local/bin/node
sudo ln -sf /root/.nvm/versions/node/v22.22.3/bin/npm /usr/local/bin/npm
sudo chmod 755 /usr/local/bin/node /usr/local/bin/npm
```

Dann bleibt `ExecStart=/usr/local/bin/npm run start` korrekt.

Falls `Permission denied` weiterhin besteht, ist die Alternative: Node komplett über Debian-Pakete installieren (`apt install -y nodejs npm`).

Hinweis: Vor dem Start muss im Backend einmal installiert und generiert werden:

```bash
cd /opt/fallakte/current/backend
npm ci
npm run build
npx prisma generate
npx prisma migrate deploy
```

Wichtig: Der Service erwartet `dist/index.js`. Wenn diese Datei nicht vorhanden ist, muss der Build vorher im Release-Ordner ausgeführt werden.

---

## 4. Apache2 konfigurieren

### 4.1 Site aktivieren

Datei: `/etc/apache2/sites-available/fallakte.conf`

```apache
<VirtualHost *:80>
    ServerName fallakte.example.com
    ServerAdmin admin@example.com

    DocumentRoot /opt/fallakte/current/frontend/dist/fallakte/browser

    # Frontend statisch ausliefern
    <Directory /opt/fallakte/current/frontend/dist/fallakte/browser>
        Options Indexes FollowSymLinks
        AllowOverride All
        Require all granted
    </Directory>

    # API via Reverse Proxy
    ProxyPreserveHost On
    ProxyPass /api http://127.0.0.1:3000/api
    ProxyPassReverse /api http://127.0.0.1:3000/api

    ErrorLog ${APACHE_LOG_DIR}/fallakte_error.log
    CustomLog ${APACHE_LOG_DIR}/fallakte_access.log combined
</VirtualHost>
```

Aktivieren:

```bash
sudo a2enmod proxy proxy_http headers rewrite
sudo a2ensite fallakte.conf
sudo apachectl configtest
sudo systemctl reload apache2
```

Falls der Apache-Configtest Fehler zeigt, muss die Konfiguration zuerst korrigiert werden, bevor der Dienst neu geladen wird.

### 4.2 HTTPS mit Let’s Encrypt

```bash
sudo apt install -y certbot python3-certbot-apache
sudo certbot --apache -d fallakte.example.com
```

Dann sollte Apache2 automatisch auf HTTPS umstellen.

---

## 5. Frontend-Build auf dem Server erzeugen

Der Angular-Dev-Server (`ng serve`) darf auf dem Produktivserver nicht verwendet werden.
Die Produktion muss statisch gebaut werden:

```bash
cd /opt/fallakte/current/frontend
npm ci
npm run build
```

Die Ausgabedatei liegt dann typischerweise unter:

`/opt/fallakte/current/frontend/dist/fallakte/browser`

---

## 6. GitLab-Deployment vorbereiten

Für GitLab ist die sauberste Variante:
1. Build im GitLab CI
2. Artefakte in `/opt/fallakte/releases/<commit-sha>` kopieren
3. `current` auf diesen Release-Ordner zeigen lassen
4. `systemctl restart fallakte-api.service`

Kurz gesagt: `current` ist nicht der Git-Repo-Ordner selbst, sondern der aktive Release-Pfad. Die eigentliche Git-Checkout-Logik läuft über die Release-Verzeichnisse.

Beispiel für einen einfachen GitLab-Runner auf dem Server:

```bash
sudo apt install -y gitlab-runner
sudo usermod -aG sudo gitlab-runner
```

Die Runner-Umgebung muss `nodejs`, `npm`, `ssh`, `rsync` haben.

Empfohlener GitLab-Deploy-Workflow:
- `npm ci` im Backend
- `npm run build` im Backend
- `npm ci` im Frontend
- `npm run build` im Frontend
- `rsync` oder `scp` auf den Server übertragen
- `systemctl restart fallakte-api.service`

---

## 7. Wichtige Hinweise für diese App

- Das Frontend nutzt relative API-Pfade (`/api`). Das funktioniert direkt mit Apache2 Reverse Proxy.
- Die CORS-Origin im Backend muss auf die echte Domain gesetzt werden, z. B. `https://fallakte.example.com`.
- Das Backend braucht eine echte `DATABASE_URL` und darf nicht auf `localhost:4200` stehen.
- Für Produktion sollte das Backend auf dem Server nicht mit `npm run dev`, sondern mit `npm run start` laufen.

---

## 8. Minimaler Deploy-Check

Nach dem Setup sollte folgendes funktionieren:

```bash
curl http://127.0.0.1:3000/api/health
curl https://fallakte.example.com/api/health
curl https://fallakte.example.com/
```

Wenn `/api/health` und die Startseite antworten, ist der Server grundsätzlich korrekt vorbereitet.
