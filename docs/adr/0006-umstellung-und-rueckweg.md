# 0006 – Umstellung der Produktion auf Spring Boot und Rückweg zu Express

- **Status:** angenommen
- **Datum:** 2026-12-18
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** Sub-Issue #28 (Story #17), ADR 0002, ADR 0003, ADR 0004

## Kontext
Das Spring-Backend erfüllt denselben API-Vertrag wie Express (115 Vertragstests gegen beide in der CI). Für die
Produktion auf gaw gelten diese Rahmenbedingungen:
- automatischer Deploy bei jedem Merge
- kein Root-Zugriff für Claude oder die Runner
- 2 GB RAM, 1 CPU
- Migrationen liefen bisher als `ExecStartPre` mit Prisma

Die Umstellung muss einen getesteten Rückweg haben (AK8 in #17).

## Entscheidung
- **Deploy-Artefakt ist das JAR** aus dem Job „Spring Boot – Build und Tests“. `deploy` braucht beide Jobs (Express und
  Spring), bis Express entfernt ist (#75).
- **Kein automatischer Wechsel durch einen Merge.** Der Deploy-Job erkennt am `ExecStart` des Dienstes, ob er schon Java
  startet. Startet er noch Node, wird die Release nur bereitgestellt; `current` und der Dienst bleiben unverändert. Die
  eigentliche Umstellung macht der Admin im Wartungsfenster nach einer Generalprobe
  ([umstellung-spring.md](../betrieb/umstellung-spring.md)).
- **systemd-Drop-in im Repo** (`ops/systemd/github-deploy.conf`):
  - `java -Xmx256m -XX:+UseSerialGC -jar fallakte-backend.jar`
  - kein `ExecStartPre` mehr, Flyway migriert beim Start
  - `UPLOAD_DIR=/opt/fallakte/shared/uploads` steht im Drop-in, nicht in `.env`
- **Rückweg:**
  - Der Express-Drop-in liegt auf gaw unter `/opt/fallakte/rueckweg/`.
  - Der Deploy-Job behält die letzte Express-Release beim Aufräumen.
  - Ein Wechsel zurück braucht drei Befehle (Drop-in tauschen, `current` umsetzen, Neustart).
  - Die Datenbank bleibt für Express gültig: Flyway ergänzt nur `flyway_schema_history`, Prisma ignoriert die Tabelle.
- **Automatischer Rückfall** nach fehlgeschlagenem Health-Check nur zwischen JAR-Releases. Der Wechsel zu Express ist
  bewusst manuell, denn er erfordert den Tausch des Drop-ins, also Root.
- **Generalprobe vor der Umstellung** auf einer Kopie der Produktionsdaten (`gaw_cutover_test`):
  - Flyway-Baseline und echte Anmeldung (bcrypt)
  - Abgleich der Fallzahlen und Download eines vorhandenen Dokuments
  - danach Express gegen dieselbe Kopie

## Betrachtete Alternativen
- **Umstellung direkt durch den Merge** (Deploy-Job tauscht den Drop-in): verworfen. Der Runner bräuchte Root-Rechte für
  systemd, und es gäbe weder Generalprobe noch frisches Backup unmittelbar vorher.
- **Parallelbetrieb auf zwei Ports mit Umschalten in Apache:** verworfen. Bei 2 GB RAM liefen Node und Java dauerhaft
  nebeneinander, und Schreibzugriffe aus zwei Backends auf dieselbe Datenbank wären schwer zu überblicken.
- **Migrationen weiter als `ExecStartPre`** (Flyway-CLI): verworfen. Das hieße eine zweite Flyway-Installation; die
  Anwendung kann es selbst.

## Konsequenzen
- Bis zur Umstellung erscheint bei jedem Merge der Hinweis „Release nur bereitgestellt“ (gelbe Warnung im Job, kein Fehler).
- Bestehende Anmeldungen werden bei der Umstellung einmalig ungültig, wenn `JWT_SECRET` ersetzt werden muss (< 32 Zeichen).
- Auf gaw kommen Temurin 25 (Adoptium-apt-Repo, in `unattended-upgrades`) und 1 GB Swap hinzu.
- Mit #75 entfallen der Express-Job, die Rückweg-Release und `/opt/fallakte/rueckweg/`.
