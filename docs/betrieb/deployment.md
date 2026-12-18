# Deployment

Jeder Merge auf `main` geht **automatisch** live – im Frontend- und im Backend-Repo unabhängig voneinander.
Grundlage: [ADR 0002](../adr/0002-deployment-self-hosted-runner.md).

## Ablauf

```mermaid
sequenceDiagram
  participant PR as Pull Request
  participant GH as GitHub-Runner (ubuntu-latest)
  participant R as Runner auf gaw (fallakte-deploy)
  participant S as gaw: Apache / fallakte-api
  PR->>GH: Merge auf main
  GH->>GH: Job "Build und Tests"
  GH->>GH: Artefakt hochladen
  R->>GH: holt Job "Deployment gaw" ab (nur ausgehendes HTTPS)
  R->>R: Artefakt → releases/<commit>, current umschalten
  R->>S: Backend: systemctl restart + /api/health
  R->>S: Frontend: ausgelieferte index.html vergleichen
```

| | Frontend (`fallakte_frontend`) | Backend (`fallakte_backend`) |
|---|---|---|
| Workflow | `.github/workflows/ci.yml` | `.github/workflows/ci.yml` |
| Build | `ng test`, `ng build` → Artefakt `frontend-dist` | `./mvnw verify`, Vertragstests gegen das JAR (PostgreSQL-Service) → Artefakt `backend-jar` |
| Ziel | `/opt/fallakte/frontend/releases/<commit>` | `/opt/fallakte/backend/releases/<commit>/fallakte-backend.jar` (+ Link `uploads` → `/opt/fallakte/shared/uploads`) |
| Aktivieren | Link `/opt/fallakte/frontend/current` umsetzen (Apache liefert direkt aus) | Link `/opt/fallakte/backend/current` umsetzen, `sudo systemctl restart fallakte-api.service` |
| Prüfung | ausgelieferte `index.html` = neue (SHA-256) | `GET http://127.0.0.1:3000/api/health` (max. 90 s) |
| Bei Fehler | Job rot | **automatischer Rückfall** auf die vorige JAR-Release, Job rot |
| Aufbewahrung | neueste 3 Releases | neueste 3 JAR-Releases (eine Express-Release für den Rückweg bleibt unberührt, bis der Admin sie entfernt) |

**Datenbank-Migrationen** führt nicht der Runner aus, sondern die Anwendung selbst beim Start (Flyway, als Benutzer
`fallakte`). Der Runner hat dadurch keinen Zugriff auf die
Zugangsdaten in `/opt/fallakte/.env`.

**Startet der Dienst Node** (Rückweg zu Express genutzt, [umstellung-spring.md](./umstellung-spring.md)), stellt der
Job die JAR-Release nur bereit: `current` bleibt, kein Neustart, gelbe Warnung „Release nur bereitgestellt“.

**Pull Requests** werden gebaut und getestet, aber nie ausgeliefert. Workflows aus Pull Requests externer Personen laufen
erst nach Freigabe (Repo-Einstellung „Require approval for all external contributors“). Das GitHub-Environment
`production` erlaubt nur den Branch `main`.

## Status ansehen

- GitHub → Repo → **Actions** → Lauf „CI“ → Job „Deployment gaw“; außerdem Repo-Startseite → **Deployments**.
- Wartet der Job gelb: Der Runner ist offline → [wartung.md](./wartung.md#runner).
- Hinweis „Release nur bereitgestellt“: Der Dienst startet Node, d. h. jemand ist zu Express zurückgekehrt
  (umstellung-spring.md, Abschnitt 4). Seit der Umstellung am 2026-12-18 sonst nicht zu erwarten.

## Rollback (frühere Version wieder aktivieren)

Auf gaw als root:

```bash
# verfügbare Versionen (neueste zuerst) und aktuell aktive
ls -1t /opt/fallakte/backend/releases/;  readlink /opt/fallakte/backend/current
ls -1t /opt/fallakte/frontend/releases/; readlink /opt/fallakte/frontend/current

# Backend auf eine ältere Version setzen
ln -sfn /opt/fallakte/backend/releases/<commit> /opt/fallakte/backend/current && systemctl restart fallakte-api
curl -s http://127.0.0.1:3000/api/health

# Frontend auf eine ältere Version setzen (kein Neustart nötig)
ln -sfn /opt/fallakte/frontend/releases/<commit> /opt/fallakte/frontend/current
```

> ⚠️ Ein Backend-Rollback macht **Datenbank-Migrationen nicht rückgängig**. Ältere Versionen funktionieren nur, wenn
> die neuere Migration abwärtskompatibel war (z. B. nur neue Spalten oder Tabellen). Deshalb gilt: Migrationen immer
> abwärtskompatibel planen; Spalten erst in einer späteren Version entfernen.

Dauerhaft behoben wird ein Fehler immer über einen neuen Pull Request (z. B. Revert) – der nächste Deploy überschreibt
einen manuellen Rollback.

## Fehlersuche

| Symptom | Prüfen |
|---|---|
| Health-Check fehlgeschlagen | `journalctl -u fallakte-api -n 100` (Spring-Start inkl. Flyway; häufig: `JWT_SECRET` zu kurz, Datenbank nicht erreichbar) |
| „Migration of schema … failed! Changes successfully rolled back.“ | Die Datenbank ist unverändert, der Deploy ist zurückgefallen. Oft gehört ein Objekt nicht `gaw_user`: [wartung.md, Eigentümer](./wartung.md#datenbank-eigentümer-der-objekte) prüfen, korrigieren und den Deploy-Job neu starten (`gh run rerun <id> --failed`). |
| Zurück zu Express | [umstellung-spring.md, Abschnitt 4](./umstellung-spring.md#4-rückweg-zu-express-falls-später-ein-fehler-auffällt) |
| „Apache liefert nicht die neue index.html aus“ | `grep -R DocumentRoot /etc/apache2/sites-enabled/`, `systemctl status apache2` |
| Job wartet auf Runner | `systemctl status 'actions.runner.*'` |
| Kein Platz | `df -h /`, siehe [wartung.md](./wartung.md#plattenplatz) |
