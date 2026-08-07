# Profil einer/eines BEM-Berechtigten nachträglich bearbeiten

**Status:** umgesetzt · **Datum:** 2026-08-07

## User Story

> Als Fallmanager möchte ich die Profile der BEM-berechtigten Personen noch
> nachträglich ändern können.

## Akzeptanzkriterien

1. Aus der Fallakte heraus (Detail-Panel) kann ein Fallmanager die
   Stammdaten der/des BEM-Berechtigten bearbeiten: Vorname, Nachname,
   Funktion/Tätigkeit, Unternehmen, Branche/Sektor und E-Mail-Adresse.
2. Das Bearbeiten-Formular ist mit den aktuellen Werten des Falls
   vorbefüllt.
3. Nach dem Speichern sind die Änderungen sofort in der Fallübersicht
   (Tabelle), im Detail-Panel und – bei erneutem Öffnen – im
   Bearbeiten-Formular selbst sichtbar, ohne dass ein manueller Reload
   nötig ist.
4. Vorname und Nachname dürfen nicht leer gespeichert werden.
5. Ein Fallmanager kann nur Profile der eigenen Fälle bearbeiten.
6. Beim Aktualisieren eines Falls können ausschließlich die genannten
   Profilfelder verändert werden – keine internen/system-verwalteten
   Felder wie die Zuordnung zum Fallmanager (`userId`).

## Umsetzung

### Backend (`backend/src/routes/cases.ts`)

Die bestehende Route `PATCH /api/cases/:id` existierte bereits (u. a. für
Statusänderungen vorgesehen), wurde für diese Story aber inhaltlich
gehärtet:

**Vorher** wurde der komplette Request-Body ungeprüft an Prisma
durchgereicht:

```ts
const updated = await prisma.case.update({ where: { id }, data: req.body ?? {} });
```

Das ist eine klassische *Mass-Assignment*-Lücke: Ein Client hätte per
`PATCH` z. B. `{ "userId": 3 }` mitschicken und damit einen Fall einem
anderen Fallmanager zuschieben können – unabhängig vom eigentlichen
Bearbeitungsformular.

**Jetzt** werden die erlaubten Felder explizit destrukturiert und nur bei
Vorhandensein einzeln in ein `Prisma.CaseUpdateInput`-Objekt übernommen
(`vorname`, `nachname`, `status`, `berechtigtSeit`, `abteilung`, `firma`,
`sektor`, `email`). `userId`, `id`, `createdAt`, `updatedAt` und
`letzteAktivitaet` lassen sich über diese Route nicht mehr setzen. Die
bestehende Eigentumsprüfung (`existing.userId !== userId` → `404`) und die
`status`-Validierung blieben erhalten.

### Frontend

**Modell** (`frontend/src/app/models/case.model.ts`)

- `BemCase` um das Feld `email: string` ergänzt. Es wurde zwar beim
  Anlegen eines Falls bereits ans Backend gesendet, aber nie ins
  Frontend-Modell zurückgemappt – ohne dieses Feld hätte das
  Bearbeiten-Formular die hinterlegte E-Mail-Adresse nicht anzeigen
  können. `api.service.ts#toBemCase()` und der Platzhalter-Fall in
  `case.service.ts` wurden entsprechend ergänzt.

**API-Zugriff**

- `ApiService.updateCase(id, patch: Partial<NewCaseInput>)`: `PATCH
  /api/cases/:id`, mapped die Antwort wie `createCase()` zurück auf
  `BemCase`.
- `CaseService.updateCaseProfile(id, patch)`: kapselt den Aufruf als
  Promise und schreibt das Ergebnis direkt in das zentrale `cases`-Signal
  zurück (`list.map(c => c.id === id ? updated : c)`) – Tabelle,
  Detail-Panel und alle davon abgeleiteten `computed()`-Signale
  (`filteredCases`, `companies`, `selectedCase`) aktualisieren sich dadurch
  automatisch, ohne einen erneuten `reloadCases()`-Roundtrip.

**Neue Komponente** `EditCaseModal`
(`frontend/src/app/components/edit-case-modal/`)

- Eigenständiges Modal, strukturell an `NewCaseModal` angelehnt (gleiche
  Formularbausteine `.fsec`/`.fg`/`.ff`), aber ohne den
  anlegen-spezifischen Abschnitt „Erkannte Berechtigungen übernehmen“.
- Steuerung über zwei neue Signale in `CaseService`:
  `editModalOpen`, `openEditModal()`, `closeEditModal()`.
- Ein `effect()` im Konstruktor befüllt die Formularfelder aus
  `svc.selectedCase()`, sobald `editModalOpen()` auf `true` wechselt –
  das Modal bearbeitet also immer den aktuell im Detail-Panel geöffneten
  Fall, es muss keine `caseId` separat durchgereicht werden.
- `save()` validiert Vor-/Nachname (nicht leer) und ruft
  `svc.updateCaseProfile()` auf; bei Erfolg schließt das Modal, bei
  Fehler erscheint ein Alert („Läuft der API-Server?“, analog zu den
  bestehenden Speicherfunktionen im Projekt).

**Einbindung**

- Neuer „Bearbeiten“-Button (Stift-Icon) im Detail-Panel-Header
  (`detail-panel.html`/`.css`), links neben dem bestehenden
  Schließen-Button, ruft `svc.openEditModal()` auf.
- `EditCaseModal` global in `app.ts`/`app.html` registriert, analog zu
  `NewCaseModal`.

## Betroffene Dateien

Backend:
- `backend/src/routes/cases.ts`

Frontend:
- `frontend/src/app/models/case.model.ts`
- `frontend/src/app/services/api.service.ts`
- `frontend/src/app/services/case.service.ts`
- `frontend/src/app/components/edit-case-modal/edit-case-modal.ts` / `.html` / `.css` (neu)
- `frontend/src/app/components/detail-panel/detail-panel.html` / `.css`
- `frontend/src/app/app.ts` / `.html`

## Test

Manuell gegen die laufende Anwendung geprüft (Backend `localhost:3000`,
Frontend-Dev-Server; Login als Fallmanager `maria.koch`), per
Puppeteer-Skript sowie ergänzend per `curl` direkt gegen die API:

1. Fall „Anna Becker“ geöffnet, Bearbeiten-Button geklickt → Modal öffnet
   sich, alle Felder korrekt mit den aktuellen Werten vorbefüllt
   (`Unternehmen: Musterbetrieb GmbH`, `Sektor: energie`, `Vorname: Anna`,
   `Nachname: Becker`, `Funktion: Vertrieb`, `E-Mail: ""`).
2. Feld „Funktion / Tätigkeit“ geändert und gespeichert → Modal schließt,
   Detail-Panel zeigt sofort den neuen Wert.
3. Bearbeiten-Modal erneut geöffnet → zeigt korrekt den zuletzt
   gespeicherten Wert (Persistenz-Roundtrip über das Backend bestätigt).
4. Ursprünglichen Wert wiederhergestellt und gespeichert → Detail-Panel
   zeigt wieder den Ausgangszustand (Testdaten sauber zurückgesetzt).
5. Per `curl` mit dem Token von `maria.koch`: `PATCH` auf einen Fall von
   `stefan.berger` → `404` (Eigentumsprüfung greift).
6. Per `curl`: `PATCH` auf einen eigenen Fall mit zusätzlichem Feld
   `"userId": 3` im Body → Antwort zeigt weiterhin `"userId": 2` (Feld
   wird ignoriert, Mass-Assignment-Lücke geschlossen), das mitgesendete
   erlaubte Feld (`abteilung`) wurde hingegen korrekt übernommen.
7. `npx tsc --noEmit` (Backend und Frontend) sowie `ng build`
   (Frontend) liefen fehlerfrei durch.

Ergebnis: alle Akzeptanzkriterien erfüllt.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Der BEM-Status (`aktiv`/`offen`/`ausstehend`/`abgeschlossen`) ist
  bewusst **nicht** Teil dieses Bearbeiten-Formulars, da die Story sich
  auf das *Profil* der Person bezieht, nicht auf den Fall-Workflow-Status.
  Eine eigene UI zur Statusänderung ist weiterhin ein offener Punkt (siehe
  `CLAUDE.md` → „Offene Punkte“); die Backend-Route unterstützt das
  Feld `status` bereits.
- „Berechtigt seit“ (`berechtigtSeit`) ist über dieses Formular ebenfalls
  nicht editierbar (Fokus auf die Personen-/Unternehmensdaten); die
  Backend-Route unterstützt auch dieses Feld bereits, falls das später
  gewünscht wird.
