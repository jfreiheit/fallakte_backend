# Gewünschte Interessenvertretung im Profil angeben

**Status:** umgesetzt · **Datum:** 2026-08-07

## User Story

> Als Fallmanager möchte ich im Profil einer BEM-berechtigten Person auch
> angeben, ob die Teilnahme einer bestimmten Interessenvertretung (z. B.
> Betriebsrat/Personalrat, Gleichstellungsbeauftragte,
> Schwerbehindertenvertretung) gewünscht ist.

## Akzeptanzkriterien

1. Sowohl beim Anlegen eines neuen Falls als auch beim nachträglichen
   Bearbeiten eines bestehenden Profils (siehe
   [profil-bearbeiten.md](./profil-bearbeiten.md)) kann der Fallmanager
   auswählen, welche der drei Interessenvertretungen – Betriebsrat/
   Personalrat, Gleichstellungsbeauftragte, Schwerbehindertenvertretung –
   an der Teilnahme beteiligt werden sollen. Mehrfachauswahl ist möglich,
   keine Auswahl ist ebenfalls gültig (nichts gewünscht).
2. Die getroffene Auswahl wird gespeichert und bleibt über Neuladen/erneutes
   Öffnen des Bearbeiten-Formulars hinweg korrekt erhalten.
3. Die ausgewählten Interessenvertretungen sind im Detail-Panel des Falls
   auf einen Blick sichtbar, ohne das Bearbeiten-Formular öffnen zu müssen.
4. Nur die drei definierten Interessenvertretungen sind gültige Werte;
   andere Werte werden serverseitig abgelehnt.

## Umsetzung

### Datenmodell (Backend)

Neues Feld auf dem bestehenden `Case`-Modell
(`backend/prisma/schema.prisma`):

```prisma
/// Gewünschte Interessenvertretungen bei der Teilnahme, z. B. ["betriebsrat","schwerbehinderung"]
interessenvertretung String[] @default([])
```

Da es sich um eine feste, kleine Menge bekannter Werte handelt (anders als
z. B. `FormDocument.payload`, das beliebige Formularinhalte aufnimmt),
wurde bewusst ein natives PostgreSQL-`String[]`-Array statt eines
JSON-Felds gewählt – einfacher abzufragen und mit klarer Struktur.
Migration: `20260807111234_add_interessenvertretung`.

### Backend-Validierung (`backend/src/routes/cases.ts`)

Eine feste Whitelist der drei gültigen Keys:

```ts
const VALID_INTERESSENVERTRETUNG = ['betriebsrat', 'gleichstellung', 'schwerbehinderung'];

function isValidInteressenvertretung(value: unknown): value is string[] {
  return Array.isArray(value) && value.every((v) => VALID_INTERESSENVERTRETUNG.includes(v));
}
```

Sowohl `POST /api/cases` (Fall anlegen) als auch `PATCH /api/cases/:id`
(Fall aktualisieren, siehe [profil-bearbeiten.md](./profil-bearbeiten.md))
prüfen ein mitgesendetes `interessenvertretung`-Feld gegen diese Whitelist
und antworten mit `400`, falls ein unbekannter Wert enthalten ist. Beim
`PATCH` reiht sich das Feld in die bereits bestehende explizite
Feldliste ein (kein Mass-Assignment-Risiko, siehe
[profil-bearbeiten.md](./profil-bearbeiten.md)).

### Frontend

**Modell** (`frontend/src/app/models/case.model.ts`)

- `BemCase` um `interessenvertretung: string[]` ergänzt.
- `INTERESSENVERTRETUNG_OPTIONS`: die drei Optionen mit Key und
  Anzeige-Label, zentral gepflegt (analog zu `ATTACHMENT_DOC_TYPES` aus
  [dokument-upload.md](./dokument-upload.md) – Backend und Frontend sind
  getrennte Deployables, die Whitelist wird daher an beiden Stellen
  gepflegt, abgeleitet aus derselben Fachanforderung).
- `INTERESSENVERTRETUNG_LABELS`: aus `INTERESSENVERTRETUNG_OPTIONS`
  abgeleitetes `Record<string, string>` für die Anzeige einzelner Keys.

**API-Zugriff**

- `ApiService`: `ApiCase` und `NewCaseInput` um `interessenvertretung`
  ergänzt; `toBemCase()` mappt das Feld durch. Da `updateCase()` bereits
  `Partial<NewCaseInput>` verwendet (siehe
  [profil-bearbeiten.md](./profil-bearbeiten.md)), war dafür keine
  weitere Anpassung nötig.

**UI**

- `NewCaseModal` und `EditCaseModal` bekamen je einen Abschnitt „Gewünschte
  Beteiligung Interessenvertretung“ mit einer Checkbox je Option (gleiche
  Optik wie die bestehende „Erkannte Berechtigungen übernehmen“-Liste im
  Anlegen-Modal). Ein Signal `interessenvertretung = signal<string[]>([])`
  plus `toggleInteressenvertretung(key)` verwaltet die Auswahl; in
  `EditCaseModal` wird das Signal zusätzlich beim Öffnen aus
  `svc.selectedCase()` vorbefüllt (gleicher `effect()` wie für die
  übrigen Profilfelder).
- `DetailPanel` zeigt die ausgewählten Interessenvertretungen als kleine
  Pill-Tags unterhalb des Status-Badges an (`c.interessenvertretung`,
  gemappt über `INTERESSENVERTRETUNG_LABELS`), nur wenn mindestens eine
  ausgewählt ist.

## Betroffene Dateien

Backend:
- `backend/prisma/schema.prisma`, `backend/prisma/migrations/20260807111234_add_interessenvertretung/`
- `backend/src/routes/cases.ts`

Frontend:
- `frontend/src/app/models/case.model.ts`
- `frontend/src/app/services/api.service.ts`
- `frontend/src/app/services/case.service.ts`
- `frontend/src/app/components/new-case-modal/new-case-modal.ts` / `.html`
- `frontend/src/app/components/edit-case-modal/edit-case-modal.ts` / `.html`
- `frontend/src/app/components/detail-panel/detail-panel.ts` / `.html` / `.css`

## Test

Manuell gegen die laufende Anwendung geprüft (Backend `localhost:3000`,
Frontend-Dev-Server; Login als Fallmanager `maria.koch`), per
Puppeteer-Skript sowie ergänzend per `curl` direkt gegen die API:

1. Fall „Anna Becker“ geöffnet → Detail-Panel zeigt zunächst keine
   Interessenvertretungs-Tags (keine Auswahl getroffen).
2. Bearbeiten-Dialog geöffnet → alle drei Checkboxen vorhanden
   („Betriebsrat/Personalrat“, „Gleichstellungsbeauftragte“,
   „Schwerbehindertenvertretung“), initial unmarkiert.
3. „Betriebsrat/Personalrat“ und „Schwerbehindertenvertretung“ markiert,
   gespeichert → Detail-Panel zeigt sofort beide als Tags, exakt in
   dieser Auswahl.
4. Bearbeiten-Dialog erneut geöffnet → beide Checkboxen korrekt
   vorangehakt, „Gleichstellungsbeauftragte“ weiterhin nicht (Persistenz-
   Roundtrip bestätigt).
5. Beide Häkchen wieder entfernt und gespeichert → Detail-Panel zeigt
   wieder keine Tags (Testdaten sauber zurückgesetzt).
6. Per `curl`: `PATCH` mit `interessenvertretung: ["betriebsrat",
   "hackversuch"]` → `400 Ungültige Interessenvertretung`; mit
   `["gleichstellung"]` → `200`, Feld korrekt gespeichert.
7. `npx tsc --noEmit` (Backend und Frontend) sowie `ng build` (Frontend)
   liefen fehlerfrei durch.

Ergebnis: alle Akzeptanzkriterien erfüllt.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Die Auswahl wird aktuell nicht automatisch in andere Formulare (z. B.
  das Anschreiben oder die Dokumentation des Informationsgesprächs)
  übernommen – sie ist reines Stammdatenfeld des Profils. Eine spätere
  Story könnte z. B. das Anschreiben-Formular vorbefüllen oder bei den
  „Anwesende Personen“ im Informationsgespräch einen Hinweis auf die
  gewünschten Interessenvertretungen einblenden.
- Es gibt keine Freitextoption für weitere, nicht gelistete
  Interessenvertretungen – die drei Optionen sind fachlich als
  abschließende Liste vorgegeben (siehe Story-Beispiele).
