# User Stories – Dokumentation

Dieses Verzeichnis dokumentiert fachliche Anforderungen (User Stories), die nach
und nach in der BEM-Fallakte umgesetzt werden. Für jede umgesetzte Story gibt
es eine eigene Markdown-Datei mit:

- der ursprünglichen User Story
- den abgeleiteten Akzeptanzkriterien
- der technischen Umsetzung (betroffene Dateien, Architekturentscheidungen)
- dem durchgeführten Test (manuell/automatisiert) inkl. Ergebnis
- bekannten Einschränkungen bzw. Anschlussarbeiten

## Umgesetzte Stories

| Datum      | Story | Dokument |
|------------|-------|----------|
| 2026-08-07 | Fallmanager filtert Fallübersicht nach Unternehmen | [unternehmensfilter.md](./unternehmensfilter.md) |
| 2026-08-07 | Fallmanager sieht Unternehmen als Spalte in der Fallübersicht | [unternehmensspalte.md](./unternehmensspalte.md) |
| 2026-08-07 | Fallmanager lädt Dokumente (Word/PDF) je BEM-Schritt hoch | [dokument-upload.md](./dokument-upload.md) |
| 2026-08-07 | Sicherheits-Fix: `documents`/`kfza`-Routen nur für den eigenen Fallmanager | [dokumentenzugriff-fallmanager.md](./dokumentenzugriff-fallmanager.md) |
| 2026-08-07 | Fallmanager bearbeitet Profil einer/eines BEM-Berechtigten nachträglich | [profil-bearbeiten.md](./profil-bearbeiten.md) |
| 2026-08-07 | Gewünschte Interessenvertretung im Profil angeben | [interessenvertretung.md](./interessenvertretung.md) |
| 2026-08-07 | Neuer Bereich „Status und Planung“ mit Terminen je BEM-Schritt | [status-und-planung.md](./status-und-planung.md) |
| 2026-08-07 | Anwenderhandbuch per Link in die Anwendung eingebunden (auch ohne Login) | [handbuch-verlinkung.md](./handbuch-verlinkung.md) |
| 2026-08-07 | Produktions-Ausfall behoben: Deploy-Pipeline löschte `backend/dist/` wieder | [deploy-rsync-delete-bug.md](./deploy-rsync-delete-bug.md) |
