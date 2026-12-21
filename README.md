# BEM digital – Fallakte · Backend

REST-API der **BEM-Fallakte**, einer Webanwendung für das Betriebliche Eingliederungsmanagement (BEM).
Fallmanager:innen (AF-Coaches) verwalten damit BEM-Fälle, Formulare, KFZA-Auswertungen, Termine und Dokumente.

Das zugehörige Frontend (Angular) liegt in **[fallakte_frontend](https://github.com/jfreiheit/fallakte_frontend)**.
Planung und Fortschritt: **[GitHub Project 6](https://github.com/users/jfreiheit/projects/6)**.

## Technik

| Bereich   | Technologie |
|-----------|-------------|
| Laufzeit  | Java 25 (Temurin) |
| Framework | Spring Boot 4.2, Maven (Wrapper `./mvnw`) |
| Datenbank | PostgreSQL 17, JPA/Hibernate, Migrationen mit Flyway |
| Anmeldung | JWT (HS256, Bearer-Token), Passwörter mit bcrypt, Sperre nach Fehlversuchen ([ADR 0005](./docs/adr/0005-anmeldung-jwt-sperre.md)) |
| Uploads   | Ablage im Dateisystem (`<UPLOAD_DIR>/<caseId>/<zufälliger Name>`) |

Bis Dezember 2026 war das Backend in Express/TypeScript/Prisma geschrieben; die API ist unverändert geblieben
([ADR 0003](./docs/adr/0003-backend-spring-boot.md)).

## Lokal starten

Voraussetzungen: JDK 25 (z. B. `brew install --cask temurin@25`), eine PostgreSQL-Datenbank (z. B. per Docker).
Maven ist nicht nötig, der Wrapper lädt die passende Version.

```bash
docker run -d --name fallakte-pg -e POSTGRES_PASSWORD=dev -p 5432:5432 postgres:17   # falls keine DB vorhanden
cp .env.example .env     # Werte eintragen, dann:
set -a; . ./.env; set +a
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev   # API auf http://localhost:3000, Tabellen legt Flyway an
curl http://localhost:3000/api/health                   # {"status":"ok","service":"fallakte-server"}
```

Im Profil `dev` befüllt `DemoDaten` eine **leere** Datenbank mit Demo-Konten (`admin`, `maria.koch`, `stefan.berger`) und
je 4 Fällen; die Startpasswörter kommen aus `SEED_ADMIN_PASSWORD` und `SEED_FALLMANAGER_PASSWORD` (je ≥ 12 Zeichen, sonst
startet die Anwendung nicht). Ohne Profil `dev`, also auch in Produktion, gibt es keine Demo-Daten.

| Variable | Pflicht | Bedeutung |
|---|---|---|
| `DATABASE_URL` | ja | `postgresql://user:pass@host:port/db?schema=public` |
| `JWT_SECRET` | ja | Schlüssel für Anmelde-Tokens, **mindestens 32 Zeichen**, sonst startet die Anwendung nicht (`openssl rand -base64 48`) |
| `PORT` | nein | Standard 3000 |
| `UPLOAD_DIR` | nein | Ablage der Anhänge, Standard `uploads` (relativ zum Arbeitsverzeichnis); Produktion `/opt/fallakte/shared/uploads` |
| `SPRING_PROFILES_ACTIVE` | nein | `dev` für Demo-Daten; in Produktion **nie** setzen |
| `SEED_ADMIN_PASSWORD`, `SEED_FALLMANAGER_PASSWORD` | nur im Profil `dev` | Startpasswörter der Demo-Konten |

Vorlage: [`.env.example`](./.env.example). **Die Datei `.env` wird nie committet.**

## Bauen und testen

```bash
./mvnw verify                          # Build und Tests (Testcontainers, Docker muss laufen) → target/fallakte-backend.jar
java -jar target/fallakte-backend.jar  # mit den Umgebungsvariablen von oben
```

`./mvnw verify` **ohne** gesetzte `DATABASE_URL` ausführen; sonst verbinden sich auch die Integrationstests mit dieser
Datenbank statt mit ihrem Testcontainer. Die API-Vertragstests (115 Tests über HTTP gegen ein laufendes Backend), der
Aufbau der Pakete und der Schema-Nachweis gegenüber dem früheren Prisma-Schema sind in
[docs/entwicklung.md](./docs/entwicklung.md) beschrieben.

## REST-API

Basis-URL: `http://localhost:3000/api` – alle Pfade außer `/health` und `/auth/login` erfordern einen gültigen JWT
(`Authorization: Bearer <token>`). Fallmanager:innen sehen nur ihre eigenen Fälle. Solange ein Konto noch sein
Startpasswort hat (`mustChangePassword`), sind nur `/auth/me` und `/auth/change-password` erlaubt, alles andere liefert 403
([ADR 0009](docs/adr/0009-startpasswort-aendern.md)).

| Methode | Pfad | Zweck |
|---------|------|-------|
| GET | `/health` | Health-Check |
| POST | `/auth/login` | Anmelden, liefert JWT |
| GET | `/auth/me` | Angemeldete:r Benutzer:in |
| POST | `/auth/change-password` | Eigenes Passwort ändern (≥ 12 Zeichen), liefert neues JWT |
| GET / POST | `/users` | Benutzer auflisten / anlegen (nur Admin) |
| POST | `/users/:id/password` | Neues Startpasswort vergeben (nur Admin) |
| DELETE | `/users/:id` | Benutzer löschen (nur Admin) |
| GET / POST | `/cases` | Fälle auflisten / anlegen |
| GET / PATCH / DELETE | `/cases/:id` | Fall lesen / ändern / löschen |
| GET / POST | `/cases/:caseId/documents` | Formulare eines Falls lesen / speichern |
| GET / POST | `/cases/:caseId/kfza` | Abgeschlossene KFZA-Auswertungen lesen / speichern (Speichern schließt den Entwurf ab) |
| GET / PUT / DELETE | `/cases/:caseId/kfza/entwurf` | KFZA-Entwurf lesen (204 ohne Entwurf) / automatisch speichern / verwerfen |
| PATCH | `/cases/:caseId/kfza/:id/massnahmen` | Vereinbarte Maßnahmen einer Auswertung nachtragen |
| GET / POST | `/cases/:caseId/attachments` | Hochgeladene Dateien auflisten / hochladen |
| GET | `/cases/:caseId/attachments/:id/download` | Datei herunterladen |
| DELETE | `/cases/:caseId/attachments/:id` | Datei löschen |
| GET / POST | `/cases/:caseId/termine` | Termine lesen / anlegen |
| PATCH / DELETE | `/cases/:caseId/termine/:id` | Termin ändern / löschen |

Ist ein Fall **abgeschlossen**, liefern alle schreibenden Routen unter `/cases/:id/…` den Status 409. Bei `PATCH /cases/:id` ist dann nur `status` erlaubt, also das Wiedereröffnen. Lesen und `DELETE /cases/:id` gehen weiter ([ADR 0008](docs/adr/0008-abgeschlossene-faelle-nur-lesen.md)).

**Vollständige API-Doku:** Swagger UI und `openapi.yaml` unter <https://jfreiheit.github.io/fallakte_backend/api/>,
JavaDoc unter <https://jfreiheit.github.io/fallakte_backend/javadoc/>. Beides wird bei jedem Merge auf `main` neu erzeugt
([ADR 0010](docs/adr/0010-api-doku-openapi.md)). Lokal im Profil `dev`: `http://localhost:3000/v3/api-docs.yaml`.

## Projektstruktur

```
pom.xml, mvnw                      Maven-Projekt (Wrapper)
src/main/java/de/htwberlin/fallakte/   Anwendung, je fachlichem Bereich ein Paket (auth, cases, documents, kfza, …)
src/main/resources/db/migration/   Flyway-Migrationen
src/test/java/…/vertrag/           API-Vertragstests
src/test/resources/prisma-migrationen/  frühere Prisma-Migrationen (nur für den Schema-Nachweis)
ops/                               systemd-Drop-in und Backup-Skripte für den Server
docs/                              Entwicklung, Betrieb (docs/betrieb/), Entscheidungen (docs/adr/), frühere User Stories
```

## Deployment

Jeder Merge auf `main` wird automatisch auf https://gaw.f4.htw-berlin.de ausgeliefert –
siehe [docs/betrieb/deployment.md](./docs/betrieb/deployment.md).

## Mitarbeiten

Der Ablauf (User Story → Sub-Issue → Feature-Branch → Pull Request) ist in
[`CONTRIBUTING.md`](./CONTRIBUTING.md) beschrieben.

## Lizenz

[EUPL-1.2](./LICENSE) – European Union Public Licence v. 1.2.
