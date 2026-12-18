# 0008 – Abgeschlossene Fälle sind nur lesbar

- **Status:** angenommen
- **Datum:** 2026-12-18
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** Story #87, Sub-Issues #88 (Backend) und jfreiheit/fallakte_frontend#36, ADR 0007

## Kontext
Der BEM-Status eines Falls ließ sich bisher nur über die API ändern. Die Oberfläche bekommt dafür ein Feld (#87). Ist ein
BEM abgeschlossen, soll die Fallakte nicht mehr verändert werden: Sie dokumentiert ein beendetes Verfahren. Zur Sicherheit
soll sich ein versehentlich abgeschlossener Fall aber wieder öffnen lassen.

## Entscheidung
- **Die API setzt die Sperre durch**, nicht nur die Oberfläche. Ist `status = abgeschlossen`, liefern alle schreibenden
  Routen unter `/api/cases/:id/…` **409** „Der Fall ist abgeschlossen und kann nur gelesen werden.“:
  - Formulare speichern
  - KFZA: Auswertung, Entwurf speichern und verwerfen, Maßnahmen
  - Dokumente hochladen und löschen
  - Termine anlegen, ändern und löschen
- Geprüft wird zentral in `FallZugriff.bearbeitbarerFall` und an derselben Stelle wie bisher `eigenerFall`. Die bisherige
  Reihenfolge der Prüfungen bleibt: Wo ein Pflichtfeld vor dem Fall geprüft wird, kommt weiter 400 vor 404 und 409.
- **`PATCH /cases/:id`** an einem abgeschlossenen Fall: Erlaubt ist nur `status`, also auch die **Wiedereröffnung**.
  Enthält der Body ein Profilfeld, kommt 409. Abschließen zusammen mit Profiländerungen bleibt erlaubt, weil der Fall bis
  dahin offen ist.
- **Lesen, Herunterladen und Löschen des ganzen Falls** bleiben erlaubt. Löschen braucht man etwa für Aufbewahrungsfristen.
- Keine Migration: Der Status steht bereits in `cases`.

## Betrachtete Alternativen
- **Sperre nur in der Oberfläche:** verworfen. Über die API oder ein zweites, noch offenes Browserfenster ließe sich
  weiter schreiben.
- **Eigene Route zum Wiedereröffnen:** verworfen. `PATCH status` reicht, und die Oberfläche versteckt den Weg.
- **403 statt 409:** verworfen. Die Rechte sind vorhanden; der Zustand des Falls verhindert die Änderung.

## Konsequenzen
- Bestehende abgeschlossene Fälle sind sofort nur lesbar. Das gilt auch für einen dort liegenden KFZA-Entwurf: Er bleibt
  stehen und lässt sich erst nach dem Wiedereröffnen bearbeiten oder verwerfen.
- Die Prüfung liest den Status ohne Sperre. Ein Schreiben, das zeitgleich mit dem Abschließen läuft, kann noch
  durchgehen. Das ist hingenommen, weil ein Fall nur einer Person gehört.
- Ein Frontend ohne jfreiheit/fallakte_frontend#36 zeigt bei abgeschlossenen Fällen seine allgemeine Fehlermeldung.
- Kein Verlauf: Wer wann abgeschlossen oder wieder geöffnet hat, wird nicht protokolliert.
