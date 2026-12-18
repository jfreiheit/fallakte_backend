# CLAUDE.md – fallakte_backend

Backend (REST-API) der BEM-Fallakte. Frontend: `../fallakte_frontend` bzw. https://github.com/jfreiheit/fallakte_frontend.
Überblick, Start und API-Tabelle: [README.md](./README.md).

## Arbeitsweise (verbindlich)

- **Erst planen, dann umsetzen:** Vor jeder Aufgabe einen Plan präsentieren und Freigabe abwarten. Rückfragen sind erwünscht.
- Jede Änderung ist eine **User Story** mit Akzeptanzkriterien in [Project 6](https://github.com/users/jfreiheit/projects/6),
  zerlegt in **Sub-Issues**. Pro Sub-Issue ein Branch `feature/<Issue-Nr>-<kurzname>`, Pull Request auf `main` mit „Closes #…“.
- Stories, die Frontend **und** Backend betreffen, liegen in diesem Repo; Sub-Issues im Repo, in dem gearbeitet wird.
- Eigene PRs dürfen nach grünem Build und dokumentierten Tests selbst gemergt werden (Squash, Branch löschen).
- Immer möglichst **aktuelle Versionen** verwenden.
- Jede Story aktualisiert die Entwicklungsdoku (`docs/`); Entscheidungen werden als ADR festgehalten (`docs/adr/`, folgt mit US-07).

## Sicherheit

- Das Repo ist **öffentlich** (Open Source, EUPL-1.2). Niemals Passwörter, Schlüssel oder echte Personendaten committen.
- Konfiguration nur über Umgebungsvariablen, Vorlage `.env.example`; `.env` ist per `.gitignore` ausgeschlossen.
- Demo-Startpasswörter: `SEED_ADMIN_PASSWORD`, `SEED_FALLMANAGER_PASSWORD` (Seed bricht ohne sie ab).
- `JWT_SECRET` ist in Produktion gesetzt; es darf keinen Fallback-Wert im Code geben (im Spring-Boot-Backend Pflicht, ≥ 32 Zeichen).

## Produktion

- Server `gaw.f4.htw-berlin.de` (Debian 13, 2 GB RAM, Apache2 als Reverse-Proxy für `/api` → Port 3000, systemd-Dienst `fallakte-api`).
- **Deployment automatisch** bei Merge auf `main`: Build auf GitHub-Runnern, Auslieferung durch Self-hosted Runner auf gaw
  (`/opt/fallakte/backend/releases/<sha>`, Link `current`, Health-Check, automatischer Rückfall). Details: `docs/betrieb/`, ADR 0002.
- GitHub erreicht gaw **nicht** per SSH (Firewall: SSH nur aus dem HTW-Netz) – nichts per SSH-Push planen.
- Konfiguration auf dem Server in `/opt/fallakte/.env` (`root:fallakte 640`). Migrationen: bis zur Umstellung (#28) Prisma per
  `ExecStartPre`, danach Flyway beim Start der Anwendung. Deploy-Artefakt ist das JAR; solange der Dienst Node startet, wird
  es nur bereitgestellt (ADR 0006, `docs/betrieb/umstellung-spring.md`).
- Claude hat **keinen** Root-SSH-Zugriff: Befehle für den Server dem Nutzer geben und Ausgabe zurückmelden lassen
  (keine `set -e` in solchen Befehlsblöcken – beendet die SSH-Sitzung).
- Backups: täglich 01:30 `fallakte-backup.timer` → `/var/backups/fallakte` (7 Tage), siehe `docs/betrieb/wartung.md` (US-10).

## Stand der Umstrukturierung (Dezember 2026)

1. US-02: Repos getrennt, Historie übernommen und bereinigt (erledigt).
2. US-03: Deployment via GitHub Actions (seit 2026-12-02 live).
3. US-04: Neuimplementierung mit Spring Boot 4.2 / Java 25 / Maven / Flyway – API und Schema bleiben 1:1 gleich (ADR 0003).
   Code bis zur Umstellung (#28) in `spring/` (`./mvnw verify`, JDK 25). Reihenfolge: #18 → #27 (Vertragstests zuerst
   gegen Express) → #19 ✓ → #20 ✓ (ADR 0005) → #21 ✓/#22 ✓ → #23 ✓/#25 ✓ → #24 ✓ → #26 ✓ → #27 Teil 2 ✓ → #28 → #75
   (Express entfernen, `spring/` an die Wurzel).
4. US-06/07: OpenAPI + JavaDoc (GitHub Pages, im Wiki verlinkt), Entwicklungsdoku mit ADRs.

## Datenmodell-Hinweise (aktuelles Prisma-Schema)

- Tabellen: `users`, `cases`, `form_documents`, `kfza_assessments`, `attachments`, `termine`.
- `Case.berechtigtSeit` / `letzteAktivitaet` sind **Anzeige-Strings** („12.03.2024“, „gestern“), kein `DateTime`.
- `FormDocument.payload`, `KfzaAssessment.answers` / `customBelastungen` sind **JSON**-Spalten; `Case.interessenvertretung` ist `text[]`.
- Jeder Fall gehört einem Fallmanager (`Case.userId`); alle Routen unter `/cases/:caseId/...` prüfen die Zugehörigkeit (fremde Fälle → 404).
