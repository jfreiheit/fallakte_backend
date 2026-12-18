# Spring-Boot-Backend (in Arbeit, US-04)

Neuimplementierung des Express-Backends mit Spring Boot 4.2 / Java 25 – siehe [ADR 0003](../docs/adr/0003-backend-spring-boot.md)
und Story [#17](https://github.com/jfreiheit/fallakte_backend/issues/17). **Noch nicht produktiv**; produktiv ist bis zur
Umstellung (#28) das Express-Backend im Repo-Wurzelverzeichnis.

## Voraussetzungen
- JDK 25 (z. B. Temurin: `brew install --cask temurin@25`)
- Maven ist nicht nötig – der Wrapper `./mvnw` lädt die passende Version (3.10.2).

## Bauen, testen, starten
```bash
cd spring
./mvnw verify                          # Build + Tests, erzeugt target/fallakte-backend.jar
PORT=3000 java -jar target/fallakte-backend.jar
curl http://localhost:3000/api/health  # {"status":"ok","service":"fallakte-server"}
```

Konfiguration über dieselben Umgebungsvariablen wie das Express-Backend:

| Variable | Pflicht | Bedeutung |
|---|---|---|
| `DATABASE_URL` | ja | PostgreSQL im Prisma-Format `postgresql://user:pass@host:port/db?schema=public` |
| `JWT_SECRET` | ja | Schlüssel für Anmelde-Tokens, **mindestens 32 Zeichen** – sonst startet die Anwendung nicht. Erzeugen: `openssl rand -base64 48` |
| `PORT` | nein | Standard 3000 |
| `UPLOAD_DIR` | nein | Ablage der Anhänge, Standard `uploads` (relativ zum Arbeitsverzeichnis). Aufbau wie bei Express: `<UPLOAD_DIR>/<caseId>/<zufälliger Name>`. Produktion: `/opt/fallakte/shared/uploads` (wird mit #28 gesetzt) |

In den Tests ersetzt `src/test/resources/config/application.properties` das Secret durch einen Zufallswert je Lauf.

## Aufbau
Paket `de.htwberlin.fallakte`, je fachlichem Bereich ein Unterpaket:

| Paket | Inhalt |
|---|---|
| `auth` | Anmeldung, Token (JWT), Zugriffsschutz je Pfad (`AuthFilter`), Sperre nach Fehlversuchen – [ADR 0005](../docs/adr/0005-anmeldung-jwt-sperre.md) |
| `common` | einheitliche Fehlerantworten `{"error": "…"}` (`ApiFehler`, `FehlerBehandlung`), JSON-Zeitformat (`JsonKonfig`), Lesen von Bodys mit JavaScript-Semantik (`JsWerte`) |
| `config` | `DATABASE_URL`, Uhr |
| `health` | `GET /api/health` |
| `users` | Benutzerverwaltung `/api/users` (`UsersController`) |
| `cases` | Fälle `/api/cases` (`FaelleController`); `FallZugriff.eigenerFall(id, angemeldet)` prüft für **alle** Routen unter `/api/cases/:id…` die Zugehörigkeit (fremd/unbekannt → 404) |
| `documents`, `kfza` | Formulare und KFZA-Auswertungen unter `/api/cases/:caseId/…` (`DokumenteController`, `KfzaController`); JSON-Spalten werden unverändert gespeichert und ausgeliefert |
| `termine` | Termine je BEM-Schritt `/api/cases/:caseId/termine` (`TermineController`); Datum wird wie JavaScript `new Date()` gelesen (`common/JsDatum`) |
| `attachments` | Word/PDF je BEM-Schritt `/api/cases/:caseId/attachments` (`AnhaengeController`); Dateien im Upload-Verzeichnis (`UploadAblage`): zufällige Namen, jeder Pfad muss im Ordner des Falls liegen (Schutz vor Path-Traversal) |
| `users`, `cases`, `documents`, `kfza`, `attachments`, `termine` | Entities und Repositories ([ADR 0004](../docs/adr/0004-flyway-baseline.md)) |

Controller bekommen den angemeldeten Benutzer als Parameter: `public X methode(TokenInhalt angemeldet)`.
Rolle und Token sind dann schon geprüft.

## API-Vertragstests (`src/test/java/.../vertrag`, #27)

43 Tests beschreiben das Verhalten der API **von außen über HTTP** – Pfade, JSON-Felder (exakt), Status-Codes,
Fehlermeldungen, Sortierung, Rechte. Sie laufen gegen **jedes** Backend und sind der verbindliche Vertrag:
zuerst gegen Express (Ist-Stand), später unverändert gegen Spring.

```bash
# Backend mit frisch migrierter + geseedeter DB starten (Express: npm run build && node dist/index.js), dann:
export JWT_SECRET=… SEED_ADMIN_PASSWORD=… SEED_FALLMANAGER_PASSWORD=…   # dieselben Werte wie das Backend
./mvnw test -Dtest='*VertragTest' -Dcontract.baseUrl=http://localhost:3000
```

Ohne `-Dcontract.baseUrl` werden sie übersprungen (normales `./mvnw verify`). Im CI laufen sie im Job „Build und Tests“
gegen Express.

### Feinheiten, die das Spring-Backend nachbilden muss

| Bereich | Verhalten |
|---|---|
| Zeitstempel | ISO-8601 in UTC mit genau 3 Nachkommastellen: `2026-12-03T08:46:28.123Z` (Spring: `JsonKonfig`, auch `.000`) |
| Fehler | immer `{"error": "<deutscher Text>"}`, keine weiteren Felder |
| Rechte | erst 401 (Token), dann 403 (Rolle), dann 404 (fremder Fall) – Admin bekommt 403 auf alle `/cases…` |
| `/auth/me` | gibt den Token-Inhalt zurück: `sub` (Zahl), `username`, `role`, `iat`, `exp` |
| Token | HS256, 8 h gültig; Spring nimmt nur HS256 an und verlangt `exp` |
| Anmeldung | unbekanntes Konto, falsches Passwort und **Sperre** (nur Spring: 5 Fehlversuche in 15 min → 15 min) liefern alle 401 `Ungültige Anmeldedaten.` |
| `POST /cases` | `berechtigtSeit` Standard = heutiges Datum **ohne führende Nullen** (`3.12.2026`), `letzteAktivitaet` = `gerade eben`; `userId` immer aus dem Token |
| `PATCH /cases` | nur `vorname, nachname, status, berechtigtSeit, abteilung, firma, sektor, email, interessenvertretung`; `letzteAktivitaet`/`userId` werden ignoriert |
| Interessenvertretung | Fehlertext listet das ganze Array kommagetrennt: `Ungültige Interessenvertretung: betriebsrat,foo` |
| `GET /cases/:id` | enthält zusätzlich `documents` und `kfzaAssessments` (nicht Anhänge/Termine) |
| Formulare / KFZA | Pflichtfeld wird **vor** der Fallzugehörigkeit geprüft (400 vor 404); Speichern setzt `letzteAktivitaet` = `gerade eben` |
| Termine | Fallzugehörigkeit wird **vor** den Feldern geprüft; fehlender Schritt → `Ungültiger Schritt: undefined`; Datum wird wie JavaScript `new Date()` gelesen (`2026-12-10` = Mitternacht UTC) |
| Sortierung | Fälle `id` ↑, Formulare `updatedAt` ↓, KFZA `createdAt` ↓, Anhänge `uploadedAt` ↓, Termine `datum` ↑ |
| Anhänge | nur PDF/DOC/DOCX (geprüft wird der angegebene MIME-Typ, nicht der Inhalt), Grenze **unter** 20 MiB (genau 20 MiB → 400, Spring: `max-file-size=20971519B`); Antwort ohne `storedName`; Download mit `Content-Disposition: attachment; filename*=UTF-8''<encodeURIComponent>` (Spring: `JsWerte.encodeURIComponent`, nicht `URLEncoder`); Prüfreihenfolge Fall → Größe → Typ → `file` → Schritt |
| Benutzer | `GET /users` nur Fallmanager, nach Name sortiert, mit `_count.cases`; neue Benutzer sind immer `fallmanager`; Passwort ≥ 6 Zeichen. Nur Spring: `DELETE` löscht nur Fallmanager (Admin-ID → 404), damit sich kein Admin selbst oder den letzten Admin entfernt |

Bewusst **nicht** Teil des Vertrags (Express-Fehlverhalten, Spring macht es richtig): nicht-numerische IDs,
ungültiges JSON und falsche JSON-Typen (z. B. `"vorname": 5`, `"firma": null`) führen bei Express zu 500, bei Spring zu
400 `Ungültige Anfrage.` Fehlertexte mit Werten (`Ungültiger Status: …`) geben den Wert wie JavaScript `String(…)` aus
(`JsWerte.text`).

Anhänge in Spring: Der Upload wird erst nach der Fallprüfung gelesen (`resolve-lazily`) und erst gespeichert, wenn
alle Prüfungen bestanden sind – bei Fehlern bleibt keine Datei liegen. Tomcat-Grenzen sind angehoben:
`max-part-header-size=8KB` (Standard 512 B reicht nicht für lange Dateinamen mit Umlauten) und `max-swallow-size=64MB`
(sonst bricht Tomcat bei vorzeitiger Antwort – zu groß, 403, 404 – nach 2 MB die Verbindung ab, und die Fehlermeldung
kommt im Browser nicht an).

Termin-Datum (`JsDatum`): wie JavaScript – reines Datum = Mitternacht UTC, Uhrzeit ohne Zone = deutsche Zeit, Zahl =
Millisekunden. Bewusst strenger: unmögliche Tage (`2026-02-30`, JS: 2. März), `null` und `true` (JS: 1.1.1970) sowie
Nicht-ISO-Schreibweisen (`Dec 10 2026`) ergeben 400.
