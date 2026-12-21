# Entwicklung: Aufbau und Tests des Backends

Ergänzt die [README](../README.md) (Start, Konfiguration). Entscheidungen: [ADR](./adr/README.md).

## Schema-Nachweis (`FlywayBaselineTest`)

Die Migration `V1` (Flyway) bildet das Schema nach, das Prisma in Produktion angelegt hatte ([ADR 0004](./adr/0004-flyway-baseline.md)).
`FlywayBaselineTest` spielt dafür die früheren Prisma-Migrationen aus `src/test/resources/prisma-migrationen/` in eine
Datenbank ein und vergleicht deren Schema mit einer Datenbank, die nur Flyway angelegt hat (`pg_dump --schema-only`).
Außerdem prüft er, dass eine Datenbank im Zustand der Produktion per Baseline übernommen wird, ohne dass sich Daten ändern.
Die Prisma-Migrationen sind nur noch Testdaten und dürfen nicht geändert werden.

Der Schemavergleich gilt nur für `V1` (Flyway mit `target = 1` gegen die unberührte Referenz `prisma_referenz`). Spätere
Migrationen (ab `V2`, #83) prüft der Test, indem er sie auf der Datenbank im Zustand der Produktion laufen lässt; eine leere
Datenbank wird vollständig aufgebaut. **Neue Migration:** nur additiv, damit der automatische Rückfall des Deploys auf das
vorige JAR funktioniert (Flyway warnt dann nur), und im Test die erwartete Versionsliste ergänzen.

## KFZA: Entwurf und Maßnahmen (#83)

Je Fall gibt es höchstens einen **Entwurf** (`status = 'entwurf'`, Teil-Unique-Index), den das Frontend automatisch per
`PUT /kfza/entwurf` speichert. `PUT` sperrt den Fall (`SELECT … FOR UPDATE`), damit gleichzeitige Anfragen keinen zweiten
Entwurf anlegen. `POST /kfza` legt eine **abgeschlossene** Auswertung an und löscht den Entwurf. Nur abgeschlossene
erscheinen in `GET /kfza` und in `kfzaAssessments`. An ihnen lässt sich nur `massnahmen` ändern
(`PATCH /kfza/{id}/massnahmen`). Der Entwurf ändert die letzte Aktivität des Falls nicht. Hintergrund:
[ADR 0007](./adr/0007-kfza-entwurf-und-massnahmen.md).

## Abgeschlossene Fälle (#88)

Ein Fall mit `status = abgeschlossen` ist **nur lesbar**. Schreibende Routen holen den Fall über
`FallZugriff.bearbeitbarerFall` statt `eigenerFall` und liefern dann 409 „Der Fall ist abgeschlossen und kann nur gelesen
werden.“. `PATCH /cases/:id` lässt bei abgeschlossenem Fall nur `status` zu, also das Wiedereröffnen. Lesen, Herunterladen
und das Löschen des Falls bleiben erlaubt. **Neue schreibende Route unter `/cases/:id/…`:** `bearbeitbarerFall` verwenden
und einen Fall in `AbgeschlossenVertragTest` ergänzen. Hintergrund: [ADR 0008](./adr/0008-abgeschlossene-faelle-nur-lesen.md).

## Fall löschen

`DELETE /api/cases/:id` löscht den Fall samt Formularen, KFZA-Auswertungen, Anhängen und Terminen per Kaskade in der
Datenbank. **Nach** dem Commit löscht `UploadAblage.ordnerLoeschen` den Ordner `<UPLOAD_DIR>/<caseId>/` mit den Dateien (#79);
symbolische Links werden dabei nur als Link entfernt. Scheitert die Datenbank, bleiben die Dateien. Scheitert das
Dateisystem, ist der Fall trotzdem gelöscht (204) und im Log steht eine Warnung mit der Fall-ID; der Ordner lässt sich
dann nach [wartung.md](./betrieb/wartung.md#verwaiste-upload-ordner) entfernen. Einzelne Dokumente werden genauso erst nach
dem Commit von der Platte gelöscht.

## Aufbau
Paket `de.htwberlin.fallakte`, je fachlichem Bereich ein Unterpaket:

| Paket | Inhalt |
|---|---|
| `auth` | Anmeldung, Token (JWT), Zugriffsschutz je Pfad (`AuthFilter`), Sperre nach Fehlversuchen – [ADR 0005](./adr/0005-anmeldung-jwt-sperre.md); Passwortwechsel und Startpasswort – [ADR 0009](./adr/0009-startpasswort-aendern.md) |
| `common` | einheitliche Fehlerantworten `{"error": "…"}` (`ApiFehler`, `FehlerBehandlung`), JSON-Zeitformat (`JsonKonfig`), Lesen von Bodys mit JavaScript-Semantik (`JsWerte`) |
| `config` | `DATABASE_URL`, Uhr |
| `demo` | Demo-Daten im Profil `dev` (`DemoDaten`) |
| `health` | `GET /api/health` |
| `users` | Benutzerverwaltung `/api/users` (`UsersController`) |
| `cases` | Fälle `/api/cases` (`FaelleController`); `FallZugriff.eigenerFall(id, angemeldet)` prüft für **alle** Routen unter `/api/cases/:id…` die Zugehörigkeit (fremd/unbekannt → 404) |
| `documents`, `kfza` | Formulare und KFZA-Auswertungen unter `/api/cases/:caseId/…` (`DokumenteController`, `KfzaController`); JSON-Spalten werden unverändert gespeichert und ausgeliefert |
| `termine` | Termine je BEM-Schritt `/api/cases/:caseId/termine` (`TermineController`); Datum wird wie JavaScript `new Date()` gelesen (`common/JsDatum`) |
| `attachments` | Word/PDF je BEM-Schritt `/api/cases/:caseId/attachments` (`AnhaengeController`); Dateien im Upload-Verzeichnis (`UploadAblage`): zufällige Namen, jeder Pfad muss im Ordner des Falls liegen (Schutz vor Path-Traversal) |
| `users`, `cases`, `documents`, `kfza`, `attachments`, `termine` | Entities und Repositories ([ADR 0004](./adr/0004-flyway-baseline.md)) |

Controller bekommen den angemeldeten Benutzer als Parameter: `public X methode(TokenInhalt angemeldet)`.
Rolle und Token sind dann schon geprüft.

## API-Vertragstests (`src/test/java/.../vertrag`, #27)

139 Tests beschreiben das Verhalten der API **von außen über HTTP** – Pfade, JSON-Felder (exakt), Status-Codes,
Fehlermeldungen, Sortierung, Rechte. Sie laufen gegen **jedes** Backend und sind der verbindliche Vertrag:
entstanden gegen das frühere Express-Backend (Ist-Stand), dann unverändert gegen Spring erfüllt. Seit dem Entfernen von
Express (#75) sind sie die Regressionstests der API, auf die sich das Frontend verlässt.

`RechteVertragTest` enthält die **vollständige Liste aller 29 Routen** und prüft für jede: ohne Token 401, falsche Rolle
403, fremder und unbekannter Fall 404. Neue Route → dort eintragen (die Anzahl wird mitgeprüft). Die übrigen Klassen
prüfen je Bereich Inhalte und 400er.

```bash
# Backend mit leerer Datenbank im Profil dev starten (siehe README, „Lokal starten“), dann:
export JWT_SECRET=… SEED_ADMIN_PASSWORD=… SEED_FALLMANAGER_PASSWORD=…   # dieselben Werte wie das Backend
./mvnw test -Dtest='*VertragTest' -Dcontract.baseUrl=http://localhost:3000
```

Ohne `-Dcontract.baseUrl` werden sie übersprungen (normales `./mvnw verify`). Im CI-Job „Build und Tests“ laufen sie bei
jedem PR gegen das fertige JAR (Profil `dev`, Demo-Daten aus `DemoDaten`). Der Job prüft außerdem, dass das Profil `dev`
ohne `SEED_*` nicht startet.

Hinweis: `./mvnw verify` **ohne** gesetzte `DATABASE_URL` ausführen – ist sie gesetzt, verbinden sich auch die
Integrationstests mit dieser Datenbank statt mit ihrem Testcontainer.

### Feinheiten des Vertrags (vom Express-Backend übernommen)

| Bereich | Verhalten |
|---|---|
| Zeitstempel | ISO-8601 in UTC mit genau 3 Nachkommastellen: `2026-12-03T08:46:28.123Z` (Spring: `JsonKonfig`, auch `.000`) |
| Fehler | immer `{"error": "<deutscher Text>"}`, keine weiteren Felder |
| Rechte | erst 401 (Token), dann 403 (Rolle), dann 403 (Startpasswort, ADR 0009), dann 404 (fremder Fall) – Admin bekommt 403 auf alle `/cases…` |
| `/auth/me` | gibt den Token-Inhalt zurück: `sub` (Zahl), `username`, `role`, `iat`, `exp` |
| Token | HS256, 8 h gültig; Spring nimmt nur HS256 an und verlangt `exp` |
| Anmeldung | unbekanntes Konto, falsches Passwort und **Sperre** (nur Spring: 5 Fehlversuche in 15 min → 15 min) liefern alle 401 `Ungültige Anmeldedaten.` |
| `POST /cases` | `berechtigtSeit` Standard = heutiges Datum **ohne führende Nullen** (`3.12.2026`), `letzteAktivitaet` = `gerade eben`; `userId` immer aus dem Token |
| `PATCH /cases` | nur `vorname, nachname, status, berechtigtSeit, abteilung, firma, sektor, email, interessenvertretung`; `letzteAktivitaet`/`userId` werden ignoriert |
| Interessenvertretung | Fehlertext listet das ganze Array kommagetrennt: `Ungültige Interessenvertretung: betriebsrat,foo` |
| `GET /cases/:id` | enthält zusätzlich `documents` und `kfzaAssessments` (nicht Anhänge/Termine) |
| Formulare / KFZA | Pflichtfeld wird **vor** der Fallzugehörigkeit geprüft (400 vor 404); Speichern setzt `letzteAktivitaet` = `gerade eben` |
| KFZA seit #83 | Antworten zusätzlich mit `massnahmen` (Standard `{}`) und `updatedAt`. Entwurf: `GET` 200/204, `PUT` 200 (auch unvollständig, ändert die Aktivität nicht), `DELETE` immer 204. `PATCH …/massnahmen` nur für abgeschlossene Auswertungen des Falls, sonst 404 `KFZA-Auswertung nicht gefunden.`. Bei den neuen Routen wird der Fall **vor** den Feldern geprüft; ungültige Maßnahmen → 400 `Ungültige Maßnahmen.` |
| Abgeschlossen seit #88 | Schreiben unter `/cases/:id/…` → 409 `Der Fall ist abgeschlossen und kann nur gelesen werden.` (nach 404, an derselben Stelle der Prüfreihenfolge); `PATCH /cases/:id` mit Profilfeldern → 409, nur mit `status` → 200 (Wiedereröffnen); Lesen, Download und `DELETE /cases/:id` erlaubt |
| Termine | Fallzugehörigkeit wird **vor** den Feldern geprüft; fehlender Schritt → `Ungültiger Schritt: undefined`; Datum wird wie JavaScript `new Date()` gelesen (`2026-12-10` = Mitternacht UTC) |
| Sortierung | Fälle `id` ↑, Formulare `updatedAt` ↓, KFZA `createdAt` ↓, Anhänge `uploadedAt` ↓, Termine `datum` ↑ |
| Anhänge | nur PDF/DOC/DOCX (geprüft wird der angegebene MIME-Typ, nicht der Inhalt), Grenze **unter** 20 MiB (genau 20 MiB → 400, Spring: `max-file-size=20971519B`); Antwort ohne `storedName`; Download mit `Content-Disposition: attachment; filename*=UTF-8''<encodeURIComponent>` (Spring: `JsWerte.encodeURIComponent`, nicht `URLEncoder`); Prüfreihenfolge Fall → Größe → Typ → `file` → Schritt |
| Benutzer | `GET /users` nur Fallmanager, nach Name sortiert, mit `_count.cases`; neue Benutzer sind immer `fallmanager`; Passwort ≥ 6 Zeichen. Nur Spring: `DELETE` löscht nur Fallmanager (Admin-ID → 404), damit sich kein Admin selbst oder den letzten Admin entfernt |

Bewusst **nicht** Teil des Vertrags (früheres Express-Fehlverhalten, Spring macht es richtig): nicht-numerische IDs,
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

## API-Doku (OpenAPI, US-06)

Die OpenAPI-Beschreibung entsteht aus dem Code ([ADR 0010](./adr/0010-api-doku-openapi.md)):

- **Beschreibungen** kommen aus der JavaDoc der Controller-Methoden: erster Satz als Zusammenfassung, `@param` und
  `@return` als Text, `@throws ApiFehler 400 …, 404 …` als Fehlerantworten.
- **JWT und 401/403** ergänzt `doku/OpenApiKonfig` aus `AuthFilter.schutz()`.
- **JSON-Bodies** (die Controller lesen `JsonNode`) beschreibt ein Record in `doku/Anfragen` mit `@Schema(example = …)`.
  Die Methode bekommt dafür `@io.swagger.v3.oas.annotations.parameters.RequestBody(content = @Content(schema = …))`.
- `OpenApiExportTest` schreibt `target/openapi/openapi.yaml` und prüft, dass jede Route vollständig beschrieben ist.
  Neue Route → JavaDoc schreiben, gegebenenfalls einen Record ergänzen, dann muss dieser Test grün sein.
- In Produktion gibt es keine Doku-Endpunkte (`ApiDocsAbgeschaltetTest`). Lokal im Profil `dev`:
  `curl localhost:3000/v3/api-docs.yaml`.

## JavaDoc (US-06, #31)

Jede `public`- und `protected`-Klasse, jeder Konstruktor, jede Methode und jedes Feld braucht JavaDoc mit
Beschreibungssatz. `maven-javadoc-plugin` läuft in `verify` mit `doclint=all` und `failOnWarnings`. Fehlt etwas,
scheitert der Build lokal und in der CI.

- Einzeilige Getter: `/** {@return Vorname der/des Beschäftigten} */`. Die Inline-Form zählt als Beschreibung.
- Controller-Methoden: Beschreibungssatz, `@param`, `@return`, `@throws ApiFehler 400 …, 404 …`. Daraus entsteht
  auch die OpenAPI-Doku.
- Nur prüfen: `./mvnw javadoc:javadoc@javadoc-pruefen`. Das Ergebnis liegt in `target/reports/apidocs/`.
## Doku auf GitHub Pages (#32)

Der Workflow `.github/workflows/pages.yml` baut bei jedem Merge auf `main`:

- `openapi.yaml` (über `OpenApiExportTest`)
- die JavaDoc
- Swagger UI aus `swagger-ui-dist` in fester Version

und veröffentlicht alles unter <https://jfreiheit.github.io/fallakte_backend/>. Die Vorlagen liegen in `docs/pages/`.
Die Swagger UI dort zeigt nur an: „Try it out“ ist aus, weil die Seite nicht beim Backend liegt.
