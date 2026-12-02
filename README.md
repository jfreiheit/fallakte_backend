# BEM digital – Fallakte · Backend

REST-API der **BEM-Fallakte**, einer Webanwendung für das Betriebliche Eingliederungsmanagement (BEM).
Fallmanager:innen (AF-Coaches) verwalten damit BEM-Fälle, Formulare, KFZA-Auswertungen, Termine und Dokumente.

Das zugehörige Frontend (Angular) liegt in **[fallakte_frontend](https://github.com/jfreiheit/fallakte_frontend)**.
Planung und Fortschritt: **[GitHub Project 6](https://github.com/users/jfreiheit/projects/6)**.

> **Hinweis:** Dieses Backend (Express + TypeScript + Prisma) wird gerade durch eine Neuimplementierung mit
> **Spring Boot** ersetzt – siehe [US-04](https://github.com/jfreiheit/fallakte_backend/issues/17). Die REST-API bleibt dabei unverändert.

## Technik (aktueller Stand)

| Bereich   | Technologie |
|-----------|-------------|
| Laufzeit  | Node.js 22 |
| Framework | Express, TypeScript |
| Datenbank | PostgreSQL 17 über Prisma ORM |
| Anmeldung | JWT (Bearer-Token), Passwörter mit bcrypt |
| Uploads   | multer, Ablage im Dateisystem (`uploads/<caseId>/`) |

## Lokal starten

Voraussetzungen: Node.js 22+, eine laufende PostgreSQL-Datenbank.

```bash
cp .env.example .env     # Werte eintragen (DB-Zugang, JWT_SECRET, SEED_*)
npm install
npx prisma migrate deploy  # Tabellen anlegen
npm run db:seed            # Demo-Daten (nur bei leerer Datenbank)
npm run dev                # API auf http://localhost:3000
```

Alle Umgebungsvariablen sind in [`.env.example`](./.env.example) beschrieben. **Die Datei `.env` wird nie committet.**

## REST-API

Basis-URL: `http://localhost:3000/api` – alle Pfade außer `/health` und `/auth/login` erfordern einen gültigen JWT
(`Authorization: Bearer <token>`). Fallmanager:innen sehen nur ihre eigenen Fälle.

| Methode | Pfad | Zweck |
|---------|------|-------|
| GET | `/health` | Health-Check |
| POST | `/auth/login` | Anmelden, liefert JWT |
| GET | `/auth/me` | Angemeldete:r Benutzer:in |
| GET / POST | `/users` | Benutzer auflisten / anlegen (nur Admin) |
| DELETE | `/users/:id` | Benutzer löschen (nur Admin) |
| GET / POST | `/cases` | Fälle auflisten / anlegen |
| GET / PATCH / DELETE | `/cases/:id` | Fall lesen / ändern / löschen |
| GET / POST | `/cases/:caseId/documents` | Formulare eines Falls lesen / speichern |
| GET / POST | `/cases/:caseId/kfza` | KFZA-Auswertungen lesen / speichern |
| GET / POST | `/cases/:caseId/attachments` | Hochgeladene Dateien auflisten / hochladen |
| GET | `/cases/:caseId/attachments/:id/download` | Datei herunterladen |
| DELETE | `/cases/:caseId/attachments/:id` | Datei löschen |
| GET / POST | `/cases/:caseId/termine` | Termine lesen / anlegen |
| PATCH / DELETE | `/cases/:caseId/termine/:id` | Termin ändern / löschen |

Eine vollständige OpenAPI-Dokumentation folgt mit dem Spring-Boot-Backend ([US-06](https://github.com/jfreiheit/fallakte_backend/issues/29)).

## Projektstruktur

```
prisma/            Datenmodell (schema.prisma), Migrationen, Demo-Daten (seed.ts)
src/index.ts       Express-App, CORS, Routen
src/db.ts          Prisma-Client
src/middleware/    Anmeldung (JWT) und Rollenprüfung
src/routes/        auth, users, cases, documents, kfza, attachments, termine
docs/              Betrieb und Deployment (docs/betrieb/), Entscheidungen (docs/adr/), bisherige User Stories (docs/user-stories/)
```

## Deployment

Jeder Merge auf `main` wird automatisch auf https://gaw.f4.htw-berlin.de ausgeliefert –
siehe [docs/betrieb/deployment.md](./docs/betrieb/deployment.md).

## Mitarbeiten

Der Ablauf (User Story → Sub-Issue → Feature-Branch → Pull Request) ist in
[`CONTRIBUTING.md`](./CONTRIBUTING.md) beschrieben.

## Lizenz

[EUPL-1.2](./LICENSE) – European Union Public Licence v. 1.2.
