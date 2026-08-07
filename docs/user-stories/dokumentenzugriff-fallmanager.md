# Zugriffskontrolle: Formulardokumente und KFZA nur für den eigenen Fallmanager

**Status:** umgesetzt · **Datum:** 2026-08-07 · **Art:** Sicherheits-Fix (offener Punkt aus [dokument-upload.md](./dokument-upload.md))

## Anforderung

> Behebe diese offenen Punkte. Die Routen `documents` und `kfza` sollen
> auch nur für den jeweiligen eingeloggten Fallmanager verfügbar sein.

## Ausgangslage

Bei der Umsetzung des Dokument-Uploads (siehe
[dokument-upload.md](./dokument-upload.md)) wurde für die neue Route
`attachments.ts` eine Eigentumsprüfung eingebaut (ein Fallmanager sieht nur
Anhänge eigener Fälle) – nach dem Muster, das in `routes/cases.ts` bereits
für Fälle selbst existierte. Dabei fiel auf, dass die beiden älteren Routen
`routes/documents.ts` (Formulardokumente wie Informationsgespräch, Analyse
usw.) und `routes/kfza.ts` (KFZA-Auswertungen) diese Prüfung **nicht**
hatten: Sie verlangten zwar ein gültiges JWT mit Rolle `fallmanager`
(`requireAuth`, `requireRole('fallmanager')`), prüften aber nicht, ob der
angefragte `caseId` überhaupt dem eingeloggten Nutzer gehört. Ein
Fallmanager konnte dadurch – bei Kenntnis oder Erraten einer fremden
`caseId` – Formulardokumente und KFZA-Auswertungen anderer Fallmanager
lesen und sogar neue anlegen.

## Umsetzung

In beiden Routern wurde dieselbe `loadOwnCase()`-Hilfsfunktion ergänzt, die
bereits in `attachments.ts` verwendet wird:

```ts
async function loadOwnCase(caseId: number, userId: number) {
  const found = await prisma.case.findUnique({ where: { id: caseId } });
  if (!found || found.userId !== userId) return null;
  return found;
}
```

### `backend/src/routes/documents.ts`

- `GET /` (Dokumente eines Falls auflisten): prüft jetzt vor der Abfrage
  per `loadOwnCase(caseId, req.user!.sub)`, dass der Fall existiert und dem
  eingeloggten Fallmanager gehört; sonst `404`.
- `POST /` (Formular speichern): die bisherige reine
  Existenzprüfung (`prisma.case.findUnique`) wurde durch die
  Eigentumsprüfung ersetzt.

### `backend/src/routes/kfza.ts`

- `GET /` (KFZA-Auswertungen auflisten) und `POST /` (KFZA-Auswertung
  speichern): analog um dieselbe Eigentumsprüfung ergänzt.

In beiden Fällen liefert ein Zugriff auf einen fremden Fall weiterhin
`404 Fall nicht gefunden.` – bewusst kein `403`, um (wie bei `cases.ts`
und `attachments.ts` bereits üblich) nicht zu verraten, ob die `caseId`
grundsätzlich existiert.

## Betroffene Dateien

- `backend/src/routes/documents.ts`
- `backend/src/routes/kfza.ts`

## Test

Manuell per `curl` gegen die laufende API geprüft, mit echten Tokens für
zwei verschiedene Fallmanager (`maria.koch`, Fälle 10–13; `stefan.berger`,
Fälle 14–17):

| Aufruf | Ergebnis |
|---|---|
| `maria.koch` → `GET /api/cases/10/documents` (eigener Fall) | `200` |
| `maria.koch` → `GET /api/cases/14/documents` (Fall von `stefan.berger`) | `404` |
| `maria.koch` → `GET /api/cases/14/kfza` (fremder Fall) | `404` |
| `maria.koch` → `POST /api/cases/14/documents` (fremder Fall) | `404` |
| `maria.koch` → `POST /api/cases/14/kfza` (fremder Fall) | `404` |
| `stefan.berger` → `GET /api/cases/14/documents` (eigener Fall) | `200` |
| `maria.koch` → `GET /api/cases/14/attachments` (fremder Fall, zur Kontrolle) | `404` (unverändertes, bereits korrektes Verhalten) |

`npx tsc --noEmit` im Backend läuft weiterhin fehlerfrei durch.

Ergebnis: Fallmanager können nach dem Fix nur noch auf Formulardokumente
und KFZA-Auswertungen der eigenen Fälle zugreifen, konsistent mit dem
bereits bestehenden Verhalten von `cases.ts` und `attachments.ts`.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Die Prüfung erfolgt weiterhin pro Route manuell (kein gemeinsames
  Middleware-Modul). Bei künftigen neuen `:caseId`-Routen sollte bewusst
  auf dieses Muster geachtet werden; ein gemeinsamer
  `requireOwnCase`-Middleware-Helfer wäre eine sinnvolle spätere
  Vereinfachung, war aber für diesen gezielten Fix nicht nötig.
