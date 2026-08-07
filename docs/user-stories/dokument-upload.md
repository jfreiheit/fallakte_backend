# Dokument-Upload je BEM-Schritt

**Status:** umgesetzt · **Datum:** 2026-08-07

## User Story

> Als Fallmanager möchte ich in den einzelnen Schritten des BEM-Falls, also
> beim Informationsgespräch, bei der Analyse, bei den Maßnahmen, beim
> Beendigungsprotokoll, beim KFZA und bei der Vereinbarung jeweils die
> Möglichkeit haben, Dokumente (Word-Dokumente oder PDF) hochzuladen und den
> jeweiligen Schritten in der Fallakte zuzuordnen.

## Akzeptanzkriterien

1. In den sechs genannten Schritten (`info`, `analyse`, `massnahmen`,
   `beendigung`, `kfza`, `vereinbarung`) steht jeweils ein Bereich
   „Dokumente" zur Verfügung, über den Dateien hochgeladen werden können.
2. Erlaubt sind ausschließlich Word- (`.doc`, `.docx`) und PDF-Dateien, bis
   maximal 20 MB. Andere Dateitypen bzw. zu große Dateien werden mit einer
   verständlichen Fehlermeldung abgelehnt – sowohl clientseitig (sofortiges
   Feedback) als auch serverseitig (verbindliche Prüfung).
3. Hochgeladene Dokumente sind eindeutig dem jeweiligen Fall **und** dem
   jeweiligen BEM-Schritt zugeordnet – ein im Informationsgespräch
   hochgeladenes Dokument taucht nicht bei der Analyse desselben Falls auf.
4. Je Dokument werden Dateiname, Größe und Upload-Zeitpunkt angezeigt.
   Dokumente können heruntergeladen und wieder gelöscht werden.
5. Die Funktion ist nicht bei „Anschreiben" und „Datenschutzerklärung"
   verfügbar (diese beiden Schritte gehören nicht zur „Dokumentation"-Gruppe
   und wurden in der Story nicht genannt).
6. Ein Fallmanager kann nur auf Dokumente eigener Fälle zugreifen (Upload,
   Liste, Download, Löschen) – analog zur bestehenden Zugriffskontrolle bei
   Fällen.

## Umsetzung

### Datenmodell (Backend)

Neues Prisma-Modell `Attachment` (`backend/prisma/schema.prisma`):

```prisma
model Attachment {
  id         Int      @id @default(autoincrement())
  case       Case     @relation(fields: [caseId], references: [id], onDelete: Cascade)
  caseId     Int
  docType    String   // BEM-Schritt, entspricht DocType im Frontend
  filename   String   // Ursprünglicher Dateiname (nur Anzeige)
  storedName String   @unique // Zufälliger Dateiname im Upload-Verzeichnis
  mimeType   String
  size       Int
  uploadedAt DateTime @default(now())

  @@index([caseId, docType])
}
```

Migration: `20260807091648_add_attachments`.

Die Dateien selbst liegen **nicht** in der Datenbank, sondern im
Dateisystem unter `backend/uploads/<caseId>/<storedName>` (Verzeichnis via
`.gitignore` ausgeschlossen). `storedName` ist ein zufälliger, aus dem
geprüften MIME-Typ abgeleiteter Dateiname (`crypto.randomUUID()` +
Endung) – der vom Client gesendete Originalname fließt **nicht** in den
Pfad ein, das schließt Path-Traversal- und Kollisionsrisiken über
manipulierte Dateinamen aus. Der Originalname wird ausschließlich zur
Anzeige und für den Download-Dateinamen in `filename` gespeichert.

### Backend-API (`backend/src/routes/attachments.ts`)

Neuer Router, gemountet unter `/api/cases/:caseId/attachments`
(`backend/src/index.ts`), mit `multer` für den Datei-Upload:

| Methode | Pfad | Zweck |
|---------|------|-------|
| GET     | `/api/cases/:caseId/attachments?docType=info` | Dokumente eines Falls, optional nach Schritt gefiltert |
| POST    | `/api/cases/:caseId/attachments` | Dokument hochladen (`multipart/form-data`: `file`, `docType`) |
| GET     | `/api/cases/:caseId/attachments/:id/download` | Datei herunterladen |
| DELETE  | `/api/cases/:caseId/attachments/:id` | Dokument löschen (DB-Eintrag + Datei) |

Serverseitige Absicherung:

- `docType` wird gegen eine Whitelist der sechs erlaubten Schritte geprüft
  (`ALLOWED_DOC_TYPES`).
- `multer`-`fileFilter` akzeptiert ausschließlich die drei MIME-Typen
  `application/pdf`, `application/msword`,
  `application/vnd.openxmlformats-officedocument.wordprocessingml.document`;
  alles andere wird mit `400` und Klartextmeldung abgelehnt.
- `limits.fileSize` begrenzt Uploads auf 20 MB (`multer.MulterError` mit
  Code `LIMIT_FILE_SIZE` wird explizit auf eine verständliche Meldung
  gemappt statt als generischer 500er durchzureichen).
- Jede Route prüft per `loadOwnCase()`, dass der Fall existiert **und**
  dem `userId` aus dem JWT gehört (gleiches Muster wie in
  `routes/cases.ts`) – ein Fallmanager kann keine Dokumente fremder Fälle
  lesen, hochladen oder löschen.
- Beim Download wird der Originaldateiname über
  `Content-Disposition: attachment; filename*=UTF-8''<encodeURIComponent(...)>`
  gesetzt (RFC-5987-konform kodiert), damit auch Umlaute im Dateinamen
  korrekt ankommen und keine Header-Injection über den Dateinamen möglich
  ist.
- Bricht der Upload nach dem Speichern der Datei an der `docType`-Prüfung
  ab, wird die bereits geschriebene Datei wieder gelöscht (kein verwaister
  Datei-Rest).

### Frontend

**Modell** (`frontend/src/app/models/document.model.ts`)

- `Attachment`-Interface (Spiegel des Backend-Objekts).
- `ATTACHMENT_DOC_TYPES`: die sechs erlaubten `DocType`-Werte, zentral an
  einer Stelle gepflegt und sowohl für die Anzeige-Steuerung (siehe unten)
  als auch als Referenz für die serverseitige Whitelist genutzt (Backend
  und Frontend sind getrennte Deployables, die Liste wird daher an beiden
  Stellen gepflegt, aber aus derselben Fachanforderung abgeleitet).

**API-Zugriff** (`frontend/src/app/services/api.service.ts`,
`case.service.ts`)

- `ApiService`: `getAttachments()`, `uploadAttachment()` (per `FormData`),
  `downloadAttachment()` (per `responseType: 'blob'`, damit der
  Authorization-Header des `authInterceptor` mitgeschickt wird – ein
  einfacher `<a href>`-Download würde das JWT nicht mitsenden), sowie
  `deleteAttachment()`.
- `CaseService` kapselt dieselben Aufrufe als Promise-basierte Methoden
  (`listAttachments`, `uploadAttachment`, `downloadAttachment`,
  `deleteAttachment`), analog zu den bestehenden `saveDocument()` /
  `saveKfza()`.

**Neue Komponente** `Attachments`
(`frontend/src/app/components/attachments/`)

- Inputs (Signal-basiert, wie im übrigen Projekt üblich, siehe
  `KfzaForm`): `caseId = input.required<number>()`,
  `docType = input.required<DocType>()`.
- Lädt bei jedem Wechsel von `caseId`/`docType` automatisch die passende
  Dokumentenliste neu (`effect()` im Konstruktor).
- Datei-Auswahl über verstecktes `<input type="file">`, ausgelöst durch
  einen Button; clientseitige Vorprüfung von Dateiendung und Größe als
  sofortiges Feedback (die verbindliche Prüfung bleibt serverseitig).
- Zeigt je Dokument Icon, Dateiname, Größe (B/KB/MB) und Zeitstempel sowie
  Download-/Lösch-Aktionen (Löschen mit Bestätigungsdialog).
- Eigenständiges Styling (`attachments.css`) im bestehenden Design
  (Farbtokens aus `styles.css`, Radien `var(--r-sm)`/`var(--r-md)`).

**Einbindung** (`frontend/src/app/components/form-view/form-view.ts` /
`.html`)

Statt die Komponente in jedem der sechs Formularzweige einzeln
einzubauen, sitzt sie einmal **außerhalb** des bestehenden
`@switch (svc.formType())`-Blocks:

```html
@if (showAttachments() && p.id !== 0) {
  <div class="fsec">Dokumente</div>
  <app-attachments [caseId]="p.id" [docType]="svc.formType()!"/>
}
```

`showAttachments` ist ein `computed()`, das `svc.formType()` gegen
`ATTACHMENT_DOC_TYPES` prüft. Das deckt `info` und `analyse` (eigene
`@case`-Zweige), `massnahmen`/`beendigung`/`vereinbarung` (laufen über den
`@default`-Zweig) und `kfza` (rendert `<app-kfza-form>`) einheitlich mit
einer einzigen Komponenteninstanz ab, ohne `KfzaForm` selbst anfassen zu
müssen. Für `anschreiben` und `datenschutz` bleibt `showAttachments()`
`false`. Die Bedingung `p.id !== 0` blendet den Bereich zusätzlich in der
Vorlagen-Vorschau aus (`formCaseId() === 0`, siehe `PLACEHOLDER_CASE` in
`case.service.ts`), da dort kein realer Fall zum Zuordnen existiert.

## Betroffene Dateien

Backend:
- `backend/prisma/schema.prisma`, `backend/prisma/migrations/20260807091648_add_attachments/`
- `backend/src/routes/attachments.ts` (neu)
- `backend/src/index.ts`
- `backend/.gitignore`
- `backend/package.json` (Abhängigkeit `multer`, `@types/multer`)

Frontend:
- `frontend/src/app/models/document.model.ts`
- `frontend/src/app/services/api.service.ts`
- `frontend/src/app/services/case.service.ts`
- `frontend/src/app/components/attachments/attachments.ts` / `.html` / `.css` (neu)
- `frontend/src/app/components/form-view/form-view.ts` / `.html`

## Test

Manuell gegen die laufende Anwendung geprüft (Backend `localhost:3000`,
Frontend-Dev-Server; Login als Fallmanager `maria.koch`), per
Puppeteer-Skript nachgestellt:

1. Fall geöffnet → Schritt „Informationsgespräch" → Bereich „Dokumente"
   sichtbar mit Upload-Button und Hinweistext.
2. Ungültige Datei (`.txt`) hochgeladen → Fehlermeldung „Nur Word- (.doc,
   .docx) und PDF-Dateien sind erlaubt." erscheint, keine Zeile in der
   Liste.
3. Gültige PDF-Datei hochgeladen → erscheint sofort in der Liste mit
   Größe und Zeitstempel.
4. Zum Schritt „KFZA" desselben Falls gewechselt → Dokumentenliste dort
   leer (Zuordnung ist schrittspezifisch, nicht fallweit).
5. Zurück zu „Informationsgespräch" → hochgeladenes Dokument weiterhin
   vorhanden (Persistenz über Navigation/Neuladen der Komponente hinweg).
6. Dokument gelöscht (mit Bestätigungsdialog) → Liste zeigt wieder den
   Leerzustand „Noch keine Dokumente hochgeladen."; Datei und
   Datenbankeintrag serverseitig konsistent entfernt (per Prisma-Query und
   Dateisystem-Check verifiziert).
7. Schritt „Anschreiben" geöffnet → kein Dokumente-Bereich vorhanden
   (Story schließt diesen Schritt bewusst aus).
8. `npx tsc --noEmit` (Backend und Frontend) sowie `ng build` liefen
   fehlerfrei durch.

Ergebnis: alle Akzeptanzkriterien erfüllt.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Es gibt keinen Fortschrittsbalken beim Hochladen großer Dateien, nur
  einen Text „Wird hochgeladen…" am Button.
- Dateien werden lokal auf dem Server-Dateisystem abgelegt
  (`backend/uploads/`). Für einen produktiven Mehr-Server-Betrieb müsste
  dies auf einen gemeinsamen Object-Storage (z. B. S3-kompatibel)
  umgestellt werden – für den aktuellen Einzelserver-Betrieb ausreichend.
- Es findet keine Antiviren-/Inhaltsprüfung der hochgeladenen Dateien
  statt (nur MIME-Typ- und Größenprüfung).
- ~~Die bestehenden Routen `documents.ts` und `kfza.ts` prüfen – anders
  als die neue `attachments.ts` und die bestehende `cases.ts` – nicht, ob
  der Fall dem eingeloggten Fallmanager gehört.~~ Behoben am 2026-08-07,
  siehe [dokumentenzugriff-fallmanager.md](./dokumentenzugriff-fallmanager.md).
