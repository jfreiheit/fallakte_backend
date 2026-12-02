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
| Build | `ng test`, `ng build` → Artefakt `frontend-dist` | Build, Migrationen, Seed und Smoke-Test gegen PostgreSQL-Container → Artefakt `backend-release` (tar mit `dist`, `prisma`, Produktions-`node_modules`) |
| Ziel | `/opt/fallakte/frontend/releases/<commit>` | `/opt/fallakte/backend/releases/<commit>` (+ Link `uploads` → `/opt/fallakte/shared/uploads`) |
| Aktivieren | Link `/opt/fallakte/frontend/current` umsetzen (Apache liefert direkt aus) | Link `/opt/fallakte/backend/current` umsetzen, `sudo systemctl restart fallakte-api.service` |
| Prüfung | ausgelieferte `index.html` = neue (SHA-256) | `GET http://127.0.0.1:3000/api/health` (max. 60 s) |
| Bei Fehler | Job rot | **automatischer Rückfall** auf die vorige Release, Job rot |
| Aufbewahrung | neueste 3 Releases | neueste 3 Releases |

**Datenbank-Migrationen** führt nicht der Runner aus, sondern der Dienst selbst vor jedem Start
(`ExecStartPre=… prisma migrate deploy`, als Benutzer `fallakte`). Der Runner hat dadurch keinen Zugriff auf die
Zugangsdaten in `/opt/fallakte/.env`.

**Pull Requests** werden gebaut und getestet, aber nie ausgeliefert. Workflows aus Pull Requests externer Personen laufen
erst nach Freigabe (Repo-Einstellung „Require approval for all external contributors“). Das GitHub-Environment
`production` erlaubt nur den Branch `main`.

## Status ansehen

- GitHub → Repo → **Actions** → Lauf „CI“ → Job „Deployment gaw“; außerdem Repo-Startseite → **Deployments**.
- Wartet der Job gelb: Der Runner ist offline → [wartung.md](./wartung.md#runner).
- Hinweis „Release nur bereitgestellt“: Apache bzw. der Dienst zeigen nicht auf `…/current`
  (seit der Umstellung am 2026-12-02 nicht mehr zu erwarten).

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
| Health-Check fehlgeschlagen | `journalctl -u fallakte-api -n 100` (enthält auch die Ausgabe von `prisma migrate deploy`) |
| „Apache liefert nicht die neue index.html aus“ | `grep -R DocumentRoot /etc/apache2/sites-enabled/`, `systemctl status apache2` |
| Job wartet auf Runner | `systemctl status 'actions.runner.*'` |
| Kein Platz | `df -h /`, siehe [wartung.md](./wartung.md#plattenplatz) |
