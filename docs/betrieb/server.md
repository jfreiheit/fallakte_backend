# Server `gaw.f4.htw-berlin.de`

Stand: Dezember 2026. Debian 13 (trixie), x86_64, 1 CPU, 2 GB RAM, 9,8 GB Platte.
Root-Zugriff hat nur der Admin (SSH nur aus dem HTW-Netz).

## Überblick

```mermaid
flowchart LR
  Browser -- HTTPS 443 --> Apache
  Apache -- "statische Dateien" --> FE["/opt/fallakte/frontend/current"]
  Apache -- "ProxyPass /api" --> API["fallakte-api (Node, :3000)<br>User fallakte"]
  API --> PG[(PostgreSQL 17<br>DB gaw)]
  API --> UP["/opt/fallakte/shared/uploads"]
  RF["Runner gaw-frontend"] -. "ausgehend HTTPS" .-> GitHub
  RB["Runner gaw-backend"] -. "ausgehend HTTPS" .-> GitHub
```

## Benutzer

| Benutzer | Zweck | Rechte |
|---|---|---|
| `fallakte` | führt den API-Dienst aus | liest `/opt/fallakte/.env`, schreibt `shared/uploads` |
| `fallakte-deploy` | führt beide GitHub-Runner aus (System-Benutzer, keine Login-Shell, Home `/opt/actions-runner`) | schreibt `frontend/` und `backend/`; per sudo **nur** `systemctl restart fallakte-api.service` (`/etc/sudoers.d/fallakte-deploy`) |
| `www-data` | Apache | liest `frontend/current` |

## Verzeichnisse

```
/opt/fallakte/
├── .env                        root:fallakte 640 – DATABASE_URL, JWT_SECRET (≥ 32 Zeichen), CORS_ORIGIN (nie ins Repo!)
├── rueckweg/                   root 750 – Drop-ins für Spring und Express (Umstellung #28, bis #75)
├── shared/uploads/             fallakte 2750 – hochgeladene Dokumente, je Fall ein Unterordner
├── frontend/releases/<commit>/ fallakte-deploy:fallakte 2755
├── frontend/current            → aktuelle Frontend-Release (Apache-DocumentRoot)
├── backend/releases/<commit>/  fallakte-deploy:fallakte 2755 – fallakte-backend.jar (bis #28: dist/ + node_modules/), uploads → shared/uploads
└── backend/current             → aktuelle Backend-Release (WorkingDirectory des Dienstes)
/opt/actions-runner/{frontend,backend}/   GitHub-Runner (je Repo einer)
```

## Dienste

| Dienst | Beschreibung |
|---|---|
| `fallakte-api.service` | Backend. Grund-Unit `/etc/systemd/system/fallakte-api.service` + Drop-in `fallakte-api.service.d/github-deploy.conf` (s. u.) |
| `apache2` | HTTP/HTTPS, statisches Frontend, Reverse-Proxy `/api` → `127.0.0.1:3000` (`/etc/apache2/sites-available/fallakte.conf`, zwei VirtualHosts) |
| `postgresql` | Datenbank `gaw` |
| `actions.runner.jfreiheit-fallakte_frontend.gaw-frontend` | GitHub-Runner Frontend |
| `actions.runner.jfreiheit-fallakte_backend.gaw-backend` | GitHub-Runner Backend |

Drop-in für das Deployment:

```ini
# /etc/systemd/system/fallakte-api.service.d/github-deploy.conf
[Service]
WorkingDirectory=/opt/fallakte/backend/current
EnvironmentFile=/opt/fallakte/.env
Environment=CHECKPOINT_DISABLE=1
ExecStartPre=/opt/fallakte/backend/current/node_modules/.bin/prisma migrate deploy
ExecStart=
ExecStart=/usr/bin/node dist/index.js
```

Node.js 22 kommt aus dem NodeSource-Repository (`/usr/bin/node`).

**Seit der Umstellung auf Spring Boot am 2026-12-18 (#28, ADR 0006)** ersetzt [`ops/systemd/github-deploy.conf`](../../ops/systemd/github-deploy.conf)
diesen Drop-in. Er startet `java -Xmx256m … -jar fallakte-backend.jar`, ohne `ExecStartPre`, denn Flyway migriert beim Start,
und setzt `UPLOAD_DIR`. Java 25 kommt aus dem Adoptium-apt-Repo (`temurin-25-jre`, `/usr/bin/java`, in `unattended-upgrades`).
Der Express-Drop-in liegt bis #75 als Rückweg in `/opt/fallakte/rueckweg/`. Ablauf: [umstellung-spring.md](./umstellung-spring.md).

## Firewall (nftables, `/etc/nftables.conf`)

| Richtung | erlaubt |
|---|---|
| eingehend | SSH (22) nur aus `141.45.0.0/16` und `10.4.0.0/16`; HTTP/HTTPS (80/443) von überall (App ist öffentlich); ICMP aus dem HTW-Netz; Sicherheits-Scanner der HTW |
| ausgehend | HTTP/HTTPS zu beliebigen Zielen (nötig für apt und die GitHub-Runner); DNS und NTP nur ins HTW-Netz |

GitHub erreicht den Server **nicht** per SSH – deshalb die Runner auf dem Server (ADR 0002). Ausgehendes HTTPS darf nicht
eingeschränkt werden, sonst verlieren die Runner die Verbindung zu GitHub.

## Neu einrichten (Kurzfassung)

1. Debian 13, Pakete: `apache2 postgresql nodejs` (NodeSource 22), `curl rsync sudo`; Apache-Module `proxy proxy_http headers rewrite ssl`.
2. Benutzer `fallakte` und `fallakte-deploy` (System, `--shell /usr/sbin/nologin`, Home von `fallakte-deploy` = `/opt/actions-runner`).
3. Verzeichnisse und Rechte wie oben anlegen; `.env` aus `.env.example` des Backend-Repos erstellen (`root:fallakte 640`).
4. Grund-Unit `fallakte-api.service` (User `fallakte`, `Restart=always`) + Drop-in wie oben; Apache-VirtualHost mit
   `DocumentRoot /opt/fallakte/frontend/current` und `ProxyPass /api http://127.0.0.1:3000/api`.
5. sudo-Regel: `fallakte-deploy ALL=(root) NOPASSWD: /usr/bin/systemctl restart fallakte-api.service`.
6. Runner je Repo: Paket von <https://github.com/actions/runner/releases> laden, SHA-256 prüfen, nach
   `/opt/actions-runner/<repo>` entpacken, `bin/installdependencies.sh`, dann mit Einmal-Token aus
   *Repo → Settings → Actions → Runners → New self-hosted runner*:
   ```bash
   sudo -u fallakte-deploy ./config.sh --unattended --replace --url https://github.com/jfreiheit/fallakte_<repo> \
        --token <TOKEN> --name gaw-<repo> --labels gaw --work _work
   ./svc.sh install fallakte-deploy && ./svc.sh start
   ```
7. In beiden Repos einen Merge auf `main` auslösen (oder den letzten CI-Lauf neu starten) → erste Releases werden ausgeliefert.
