# 0007 – KFZA: Entwurf auf dem Server und nachtragbare Maßnahmen

- **Status:** angenommen
- **Datum:** 2026-12-18
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** Story #82, Sub-Issues #83 (Backend) und jfreiheit/fallakte_frontend#31, ADR 0004

## Kontext
Der KFZA-Fragebogen hat 26 Fragen, dazu weitere Belastungen und je kritischer Frage eine vereinbarte Maßnahme. Bisher
wurde eine Auswertung erst am Ende als Ganzes gespeichert. Der Knopf „Entwurf speichern“ hatte keine Funktion, und die
Maßnahmen wurden nie gespeichert. Seit jfreiheit/fallakte_frontend#27 lassen sich gespeicherte Auswertungen ansehen, nur
zum Lesen.

Maßnahmen werden im BEM meist erst im Gespräch über die Ergebnisse vereinbart, also nach dem Ausfüllen.

## Entscheidung
- **Entwurf auf dem Server:**
  - Je Fall gibt es höchstens einen Entwurf. Er ist eine Zeile in `kfza_assessments` mit `status = 'entwurf'`, abgesichert durch einen Teil-Unique-Index.
  - Das Frontend speichert ihn automatisch per `PUT /kfza/entwurf`. Gleichzeitige Anfragen werden über eine Zeilensperre auf den Fall serialisiert.
  - `POST /kfza` schließt ab: Es legt eine neue Zeile mit `status = 'abgeschlossen'` an und löscht den Entwurf in derselben Transaktion.
  - `GET /kfza` und `kfzaAssessments` enthalten nur abgeschlossene Auswertungen.
- **Abgeschlossene Auswertungen** sind in Antworten, Branche und Belastungen unveränderlich. Nur `massnahmen` lässt sich per `PATCH /kfza/{id}/massnahmen` ändern; das setzt `updatedAt` und die letzte Aktivität des Falls.
- **Maßnahmen** werden als JSON gespeichert: `{"F3": {"vereinbart": true|false|null, "titel": "…"}}`.
  - Erlaubt sind nur Frage-IDs als Schlüssel, nur diese beiden Felder, ein Titel von höchstens 500 Zeichen und höchstens 50 Einträge.
  - Andernfalls kommt 400 „Ungültige Maßnahmen.“
- **Migration V2** ist die erste Migration nach der Baseline (ADR 0004) und nur additiv. Bestehende Auswertungen werden `abgeschlossen`, `updatedAt = createdAt`.
- Der automatische Entwurf ändert die **letzte Aktivität** des Falls nicht, sonst stünde bei jedem Klick „gerade eben“.

## Betrachtete Alternativen
- **Entwurf im Browser (localStorage):** verworfen. Die BEM-Daten lägen unverschlüsselt auf dem Gerät, wären nur dort verfügbar und blieben nach dem Abmelden erhalten.
- **Eigene Tabelle für Entwürfe:** verworfen. Sie hätte dieselben Spalten und bräuchte beim Abschließen ein Kopieren; ein Statusfeld reicht.
- **Abgeschlossene Auswertungen ganz bearbeitbar:** verworfen. Erhebungen sollen vergleichbar bleiben, also wird eine neue Erhebung angelegt („Als Vorlage übernehmen“).
- **Maßnahmen nur im Entwurf, beim Abschließen festgeschrieben:** verworfen, weil Maßnahmen meist erst später vereinbart werden.

## Konsequenzen
- **API:** Antworten haben zwei zusätzliche Felder, `massnahmen` und `updatedAt`. Bestehende Clients sind davon nicht betroffen. Es gibt 4 neue Routen, insgesamt 27.
- **Rückweg:** Ein JAR ohne V2 startet auf der migrierten Datenbank. Flyway warnt nur („newer than the latest available migration“), und Hibernate prüft nur bekannte Spalten.
  - Lokal geprüft am 2026-12-18.
  - Ein solcher JAR würde allerdings Entwürfe als Auswertungen auflisten. Vor einem längeren Rückweg also Entwürfe löschen: `DELETE FROM kfza_assessments WHERE status = 'entwurf'`.
- **Kein Verlauf:** Änderungen an Maßnahmen haben keinen Verlauf; es gilt der letzte Stand.
- **Nachtrag 2026-12-18, Deploy:**
  - Der erste Deploy scheiterte, weil `kfza_assessments` noch der alten Rolle `fallakte` gehörte. Nur der Eigentümer darf `ALTER TABLE` ausführen.
  - Der automatische Rückfall und das Zurückrollen durch PostgreSQL griffen, Daten gingen nicht verloren.
  - Nachdem der Eigentümer auf `gaw_user` korrigiert war, lief V2 um 16:36:54 durch.
  - Prüfung und Korrektur: [wartung.md](../betrieb/wartung.md#datenbank-eigentümer-der-objekte).
