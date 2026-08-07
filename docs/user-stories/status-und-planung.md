# Neuer Bereich „Status und Planung“ mit Terminen je BEM-Schritt

**Status:** umgesetzt · **Datum:** 2026-08-07

## User Story

> In der rechten Spalte zu jeder Fallakte gibt es die Oberpunkte „Vor dem
> BEM-Beginn“ und „Dokumentation“. Das ist gut und soll erstmal genau so
> bleiben. Aber es soll ein weiterer Oberpunkt „Status und Planung“
> eingebaut werden. Darin soll aufgelistet werden: 1. wann das Anschreiben
> erstellt wurde, 2. wann das Informationsgespräch geplant ist bzw.
> durchgeführt wurde, 3. wann die Analyse geplant ist bzw. durchgeführt
> wurde, 4. wann die Maßnahmen vereinbart wurden bzw. wann das geplant
> ist, 5. wann der KFZA ausgefüllt wurde bzw. wann das geplant ist, 6.
> wann die Vereinbarungen getroffen wurden bzw. wann das geplant ist und
> 7. wann das Beendigungsprotokoll erstellt wurde bzw. wann das geplant
> ist. Dazu muss es möglich sein, für die einzelnen Schritte Termine
> hinzuzufügen und diese zu ändern. Für die einzelnen Schritte können auch
> mehrere Termine erstellt werden.

## Akzeptanzkriterien

1. Die bestehenden Oberpunkte „Vor BEM-Beginn“ und „Dokumentation“ im
   Detail-Panel bleiben unverändert (Reihenfolge, Inhalt, Verhalten).
2. Ein neuer dritter Oberpunkt „Status und Planung“ erscheint darunter,
   mit genau den sieben in der Story genannten Schritten in der
   angegebenen Reihenfolge: Anschreiben, Informationsgespräch, Analyse,
   Maßnahmen, KFZA, Vereinbarung, Beendigungsprotokoll.
3. Zu jedem Schritt lassen sich beliebig viele Termine erfassen (nicht nur
   einer) – jeweils mit Datum und einem Status „Geplant“ oder
   „Durchgeführt“.
4. Bestehende Termine lassen sich nachträglich ändern (Datum, Status,
   Notiz).
5. Termine lassen sich auch wieder löschen (sinnvolle Ergänzung zu
   „hinzufügen“ und „ändern“, um Fehleingaben korrigieren zu können).
6. Ein Fallmanager kann nur Termine der eigenen Fälle sehen/anlegen/
   ändern/löschen.
7. Nur die sieben definierten Schritte sind gültige Werte; andere Werte
   werden serverseitig abgelehnt.

## Umsetzung

### Datenmodell (Backend)

Neues, eigenständiges Prisma-Modell `Termin`
(`backend/prisma/schema.prisma`):

```prisma
model Termin {
  id        Int      @id @default(autoincrement())
  case      Case     @relation(fields: [caseId], references: [id], onDelete: Cascade)
  caseId    Int
  docType   String   // BEM-Schritt, entspricht DocType im Frontend
  datum     DateTime
  status    String   @default("geplant") // 'geplant' | 'durchgefuehrt'
  notiz     String   @default("")

  createdAt DateTime @default(now())
  updatedAt DateTime @updatedAt

  @@index([caseId, docType])
}
```

Migration: `20260807112747_add_termine`.

**Bewusste Design-Entscheidung:** Termine wurden **nicht** in
`FormDocument` (die bestehenden gespeicherten Formulare) integriert,
obwohl es dort für jeden Schritt bereits Einträge geben kann. Der Grund:
`FormDocument.createdAt` ist der Zeitpunkt, an dem ein Formular *in der
App gespeichert* wurde – nicht das fachliche Datum, an dem ein Gespräch
tatsächlich stattfindet/stattgefunden hat oder geplant ist. Ein
Informationsgespräch kann z. B. für nächste Woche geplant sein, ohne dass
dazu schon ein Formular ausgefüllt wurde; ein Termin kann verschoben und
später erneut angesetzt werden, ohne dass das etwas mit dem Speichern
eines Dokuments zu tun hat. Termine sind daher ein eigenständiges,
schrittbezogenes Konzept mit eigener Mehrfachkardinalität (viele Termine
pro Schritt), analog zu `Attachment` (viele Dateien pro Schritt, siehe
[dokument-upload.md](./dokument-upload.md)).

Ebenfalls bewusst: Anders als die übrigen `Case`-Datumsfelder
(`berechtigtSeit`, `letzteAktivitaet`), die als Anzeige-Strings im
Prototyp-Stil gespeichert sind, verwendet `Termin.datum` einen echten
`DateTime`-Typ – Termine müssen sortierbar sein und sind ein komplett
neues Feature ohne Altlast aus dem HTML-Prototyp.

### Backend-API (`backend/src/routes/termine.ts`)

Neuer Router, gemountet unter `/api/cases/:caseId/termine`
(`backend/src/index.ts`), nach demselben Muster wie `attachments.ts`:

| Methode | Pfad | Zweck |
|---------|------|-------|
| GET     | `/api/cases/:caseId/termine?docType=info` | Termine eines Falls, optional nach Schritt gefiltert |
| POST    | `/api/cases/:caseId/termine` | Neuen Termin anlegen (`{ docType, datum, status?, notiz? }`) |
| PATCH   | `/api/cases/:caseId/termine/:id` | Termin ändern (`{ datum?, status?, notiz? }`) |
| DELETE  | `/api/cases/:caseId/termine/:id` | Termin löschen |

Absicherung, konsistent mit den übrigen `:caseId`-Routen (siehe
[dokumentenzugriff-fallmanager.md](./dokumentenzugriff-fallmanager.md)):

- `loadOwnCase()` prüft bei **jeder** Route, dass der Fall existiert und
  dem eingeloggten Fallmanager gehört (`404` sonst) – diese Lücke wurde
  hier von Anfang an vermieden statt sie erst nachträglich zu schließen.
- `docType` wird gegen eine feste Whitelist der sieben Schritte geprüft
  (`anschreiben`, `info`, `analyse`, `massnahmen`, `kfza`,
  `vereinbarung`, `beendigung`).
- `status` wird gegen `['geplant', 'durchgefuehrt']` geprüft (ASCII-Keys
  ohne Umlaut, konsistent mit den bestehenden `DocType`-Werten wie
  `massnahmen`/`beendigung` – Umlaute nur in Anzeige-Labels, nie in
  gespeicherten Schlüsseln).
- `datum` wird geparst und auf Gültigkeit geprüft (`400` bei fehlendem
  oder ungültigem Datum).
- Bei `PATCH`/`DELETE` wird zusätzlich geprüft, dass der Termin
  tatsächlich zum angegebenen Fall gehört (`existing.caseId !== caseId`
  → `404`).

### Frontend

**Neues Modell** (`frontend/src/app/models/termin.model.ts`)

- `Termin`-Interface, `TerminStatus` (`'geplant' | 'durchgefuehrt'`),
  `TERMIN_STATUS_LABELS` für die Anzeige.
- `TERMIN_STEPS`: die sieben Schritte mit `DocType`-Key und Anzeigelabel,
  in exakt der von der Story vorgegebenen Reihenfolge – einzige
  Referenzstelle für Reihenfolge und Beschriftung im Frontend.

**API-Zugriff**

- `ApiService`: `getTermine()`, `createTermin()`, `updateTermin()`,
  `deleteTermin()`.
- `CaseService`: dieselben Aufrufe als Promise-Methoden gekapselt
  (`listTermine`, `createTermin`, `updateTermin`, `deleteTermin`), analog
  zu den bestehenden Attachment-Methoden.

**Neue Komponente** `StatusPlanung`
(`frontend/src/app/components/status-planung/`)

- Input `caseId = input.required<number>()`; lädt bei Wechsel des Falls
  automatisch alle Termine des Falls in einem Request (`effect()` im
  Konstruktor) und gruppiert sie clientseitig nach Schritt
  (`terminesFor(type)`), statt sieben Einzel-Requests zu stellen.
- Rendert für jeden der sieben `TERMIN_STEPS` einen Block mit allen
  zugehörigen Terminen (Datum, Status-Punkt farbcodiert
  Gelb=geplant/Grün=durchgeführt, optionale Notiz) sowie einem
  „+ Termin“-Button.
- Ein einzelnes `draft`-Signal (`{ id: number | null; docType; datum;
  status; notiz } | null`) steuert ein Inline-Formular: `id === null`
  bedeutet „neuer Termin“ (Formular erscheint unten am jeweiligen
  Schritt), ein gesetztes `id` bedeutet „bestehenden Termin bearbeiten“
  (Formular ersetzt die entsprechende Zeile an Ort und Stelle). Es kann
  jeweils nur ein Formular gleichzeitig offen sein – bewusst einfach
  gehalten, da Termine pro Schritt einzeln erfasst werden und Nutzer
  ohnehin nacheinander eingeben.
- Löschen mit Bestätigungsdialog (`confirm()`), analog zu `Attachments`.

**Einbindung** (`frontend/src/app/components/detail-panel/`)

`StatusPlanung` wird nach der bestehenden `@for`-Schleife über
`sections` (die unverändert bleibt) als dritter Abschnitt ergänzt:

```html
<div class="panel-sec">Status und Planung</div>
<app-status-planung [caseId]="c.id"/>
```

Die beiden bestehenden Oberpunkte „Vor BEM-Beginn“ und „Dokumentation“
(aus `PANEL_SECTIONS` in `document.model.ts`) wurden dafür **nicht**
angefasst.

## Betroffene Dateien

Backend:
- `backend/prisma/schema.prisma`, `backend/prisma/migrations/20260807112747_add_termine/`
- `backend/src/routes/termine.ts` (neu)
- `backend/src/index.ts`

Frontend:
- `frontend/src/app/models/termin.model.ts` (neu)
- `frontend/src/app/services/api.service.ts`
- `frontend/src/app/services/case.service.ts`
- `frontend/src/app/components/status-planung/status-planung.ts` / `.html` / `.css` (neu)
- `frontend/src/app/components/detail-panel/detail-panel.ts` / `.html`

## Test

Manuell gegen die laufende Anwendung geprüft (Backend `localhost:3000`,
Frontend-Dev-Server; Login als Fallmanager `maria.koch`), per
Puppeteer-Skript sowie ergänzend per `curl` direkt gegen die API:

1. Fall „Anna Becker“ geöffnet → Detail-Panel zeigt „Vor BEM-Beginn“ und
   „Dokumentation“ unverändert, darunter neu „Status und Planung“ mit
   genau den sieben Schritten in der vorgegebenen Reihenfolge
   (`Anschreiben, Informationsgespräch, Analyse, Maßnahmen, KFZA,
   Vereinbarung, Beendigungsprotokoll`), alle zunächst mit „Noch kein
   Termin erfasst.“
2. Termin für „Informationsgespräch“ hinzugefügt (Datum, Status
   „Geplant“, Notiz) → erscheint sofort in der Liste.
3. Zweiten Termin für denselben Schritt hinzugefügt → beide Termine
   gleichzeitig sichtbar (Mehrfachkardinalität pro Schritt bestätigt).
4. Ersten Termin bearbeitet (Status auf „Durchgeführt“ geändert) →
   Änderung sofort sichtbar, zweiter Termin unverändert.
5. Beide Termine gelöscht → Schritt zeigt wieder „Noch kein Termin
   erfasst.“ (Testdaten sauber zurückgesetzt).
6. Per `curl`: ungültiger Schritt (`datenschutz`) → `400`; fehlendes
   Datum → `400`; ungültiger Status → `400`; gültige Anfrage → `201`;
   Zugriff auf Termine eines fremden Falls → `404`.
7. `npx tsc --noEmit` (Backend und Frontend) sowie `ng build` (Frontend)
   liefen fehlerfrei durch.

Ergebnis: alle Akzeptanzkriterien erfüllt.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Es gibt aktuell keine Erinnerungs-/Benachrichtigungsfunktion für
  bevorstehende geplante Termine (z. B. im Notif-Banner). Das war nicht
  Teil der Story, wäre aber eine naheliegende Erweiterung, da die
  Datengrundlage (Termin-Datum + Status) dafür bereits vorhanden ist.
- Die Uhrzeit wird nicht separat erfasst, nur das Datum (`<input
  type="date">`), passend zur Formulierung „wann … geplant ist“ in der
  Story. Falls künftig eine Uhrzeit gewünscht ist, ließe sich das
  Eingabefeld auf `datetime-local` umstellen, ohne das Datenmodell zu
  ändern (`datum` ist bereits ein voller `DateTime`-Wert).
- `docType` eines bestehenden Termins lässt sich nicht nachträglich
  ändern (nur Datum/Status/Notiz) – ein falsch zugeordneter Termin muss
  gelöscht und unter dem richtigen Schritt neu angelegt werden. Das war
  nicht gefordert und hätte die Bedienung unnötig verkompliziert.
