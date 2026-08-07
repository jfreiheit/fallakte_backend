# Unternehmensspalte in der Fallübersicht

**Status:** umgesetzt · **Datum:** 2026-08-07

## User Story

> Als Fallmanager möchte ich in der Übersicht über alle meine Fallakten in
> einer Spalte auch das Unternehmen sehen, in der die Person beschäftigt ist.

## Akzeptanzkriterien

1. Die Tabelle „Meine BEM-Fälle" zeigt eine eigene Spalte „Unternehmen" mit
   dem Firmennamen des jeweiligen Falls.
2. Die Spalte ist für jeden Fall korrekt befüllt (entspricht dem Wert, der
   auch im Unternehmensfilter zur Auswahl steht, siehe
   [unternehmensfilter.md](./unternehmensfilter.md)).
3. Die mobile Kartenansicht (Breakpoint ≤ 768px) bleibt kompakt – dort war
   bereits „Berechtigung seit" und „Letzte Aktivität" ausgeblendet; das gilt
   konsistent auch für die neue Spalte.

## Umsetzung

Das Feld `firma` war bereits im Frontend-Modell `BemCase` vorhanden (siehe
[unternehmensfilter.md](./unternehmensfilter.md)) und musste nur noch in der
Tabelle dargestellt werden.

### `case-list.html`

- Neue Kopfzeile `<th>Unternehmen</th>` zwischen „Name" und „BEM-Status"
  eingefügt.
- Neue Zelle `<td>{{ p.firma }}</td>` an derselben Position in jeder
  Tabellenzeile ergänzt.

### `case-list.css`

Durch die neue Spalte verschieben sich die `nth-child`-Indizes der
bestehenden mobilen Kartenansicht (Tabelle → Karten via Flexbox). Die Regeln
wurden entsprechend um eins nach hinten verschoben und die neue Spalte
(`nth-child(3)`, Unternehmen) auf Mobile ebenfalls ausgeblendet, damit die
Karten wie zuvor nur Name, Status und Abteilung zeigen:

```
td:first-child   → Checkbox        (weiterhin ausgeblendet)
td:nth-child(2)  → Name            (weiterhin flex:1)
td:nth-child(3)  → Unternehmen     (neu, auf Mobile ausgeblendet)
td:nth-child(4)  → BEM-Status      (weiterhin flex-shrink:0)
td:nth-child(5)  → Berechtigung seit (weiterhin ausgeblendet)
td:nth-child(6)  → Letzte Aktivität  (weiterhin ausgeblendet)
```

Keine Änderungen an `case-list.ts` nötig – die Komponente bindet ohnehin
bereits gegen `svc.filteredCases()`, welches vollständige `BemCase`-Objekte
inklusive `firma` liefert.

## Betroffene Dateien

- `frontend/src/app/components/case-list/case-list.html`
- `frontend/src/app/components/case-list/case-list.css`

## Test

Manuell gegen die laufende Anwendung geprüft (Backend `localhost:3000`,
Frontend-Dev-Server; Login als Fallmanager `maria.koch`):

1. Desktop-Ansicht (1280×800): Tabellenkopf zeigt
   `["", "Name", "Unternehmen", "BEM-Status", "Berechtigung seit", "Letzte Aktivität"]`;
   erste Zeile zeigt korrekt „Musterbetrieb GmbH" in der Unternehmensspalte.
2. Mobile-Ansicht (390×844): Karten zeigen weiterhin nur Name, Abteilung und
   Status – die Unternehmensspalte bleibt wie gewünscht ausgeblendet, damit
   die Kartenansicht kompakt bleibt.
3. `npx tsc --noEmit` über das Frontend-Projekt lief fehlerfrei durch.

Ergebnis: alle Akzeptanzkriterien erfüllt.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Auf Mobilgeräten ist das Unternehmen weiterhin nur über den
  Unternehmensfilter bzw. das Detail-Panel eines Falls einsehbar, nicht direkt
  in der Kartenansicht. Falls das gewünscht ist, müsste die Karte um eine
  zusätzliche Zeile ergänzt werden (bewusst nicht umgesetzt, um die
  kompakte mobile Darstellung nicht zu überladen).
