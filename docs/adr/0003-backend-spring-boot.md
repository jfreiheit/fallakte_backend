# 0003 – Backend wird mit Spring Boot neu implementiert

- **Status:** angenommen
- **Datum:** 2026-12-03
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** Story US-04 (#17), Plan als Kommentar in #17

## Kontext
Das Backend ist ein kleines Express-5-/TypeScript-/Prisma-Projekt (≈ 900 Zeilen, 7 Router, 23 Endpunkte, 6 Tabellen).
Es soll langfristig wartbar sein, vollständig per OpenAPI und JavaDoc dokumentiert werden (US-06) und an der HTW von
Studierenden und Lehrenden weiterentwickelt werden können, die überwiegend Java/Spring kennen. Produktionsdaten
und das Frontend dürfen von der Umstellung nichts merken.

## Entscheidung
- **Neuimplementierung** mit Spring Boot 4.2, Java 25 (LTS), Maven (Wrapper), Spring Web MVC, Spring Data JPA,
  Spring Security (JWT), Flyway, springdoc-openapi, Testcontainers (PostgreSQL 17).
- **Vertrag zuerst:** Eine HTTP-Black-Box-Testsuite (#27) beschreibt das Verhalten des Express-Backends (Pfade,
  JSON-Felder, Status-Codes, Fehlermeldungen) und läuft zuerst gegen Express, dann unverändert gegen Spring.
  Ein Endpunkt gilt erst als fertig, wenn die Suite gegen beide grün ist.
- **Schema bleibt:** Flyway übernimmt das bestehende Prisma-Schema per Baseline; Hibernate nur mit `ddl-auto=validate`.
- **Während der Migration** liegt der Java-Code im Ordner `spring/` dieses Repos; Express bleibt bis zur Umstellung (#28)
  produktiv. Einige Tage nach erfolgreicher Umstellung wird Express gelöscht und `spring/` an die Wurzel verschoben.
- **Java auf gaw:** Temurin 25 aus dem offiziellen Adoptium-apt-Repo, aufgenommen in `unattended-upgrades`.
- **Bewusste Verhaltensänderungen** gegenüber Express (nur Sicherheit): Start ohne `JWT_SECRET` (≥ 32 Zeichen) schlägt
  fehl; Sperre nach Fehlversuchen beim Login (in-memory, siehe ADR zu US-04.3); bestehende Tokens werden bei der
  Umstellung ungültig (einmalige Neuanmeldung).

## Betrachtete Alternativen
- **Express behalten und modernisieren:** geringster Aufwand, aber nicht die gewünschte Plattform für Lehre und Weiterentwicklung.
- **Langlebiger Migrations-Branch statt `spring/`-Ordner:** widerspricht dem Ablauf mit kurzen Feature-Branches und erzeugt Konflikte.
- **Java-Laufzeit im Release mitliefern (jlink):** keine Installation nötig, aber Java-Sicherheitsupdates nur mit neuem Deploy – verworfen.
- **Schema mit Hibernate neu erzeugen:** würde Produktionsdaten gefährden – verworfen.

## Konsequenzen
- Bis zur Umstellung laufen zwei Backends im Repo; CI baut und testet beide (Jobs „Build und Tests“ und „Spring Boot – Build und Tests“).
- Speicher: das JAR braucht im Leerlauf ≈ 170 MB RSS (gemessen lokal, `-Xmx256m`); gaw hat 2 GB ohne Swap → vor der Umstellung Swap-Datei als Puffer.
- Release-Größe sinkt von ≈ 280 MB (Node inkl. `node_modules`) auf ≈ 20–50 MB (JAR).

## Nachtrag 2026-12-18 – Vertragsnachweis in der CI (#27), Ablösung von Express (#75)
- Die Vertragstests laufen bei jedem PR gegen **beide** Backends: Express (Job „Build und Tests“, Seed per `seed.ts`) und
  das Spring-JAR (Job „Spring Boot – Build und Tests“, Demo-Daten im Profil `dev`). Beide Jobs sind voneinander unabhängig.
- `RechteVertragTest` prüft 401/403/404 für jede der 23 Routen; zusammen mit den Bereichstests sind alle Endpunkte
  inklusive Fehlerfällen abgedeckt (115 Tests).
- Das Entfernen von Express und das Verschieben von `spring/` an die Wurzel ist als eigenes Sub-Issue #75 geplant (nach #28).
  Dann entfällt der Express-Job; die Vertragstests bleiben als Regressionstests gegen Spring.

## Nachtrag 2026-12-18 – Abschluss (#28, #75)
- Seit 2026-12-18 läuft Spring Boot in Produktion (#28, [ADR 0006](./0006-umstellung-und-rueckweg.md)).
- Mit #75 ist Express aus dem Repo entfernt, der Java-Code liegt an der Wurzel (`git mv`, Historie erhalten). Die CI hat
  nur noch den Job „Build und Tests“ (Spring, inklusive Vertragstests); er ist der einzige Pflicht-Check für `main`.
- Abweichend vom ursprünglichen Plan bleiben die Prisma-Migrationen als Testdaten (`src/test/resources/prisma-migrationen/`):
  `FlywayBaselineTest` weist damit weiterhin nach, dass `V1` dem Produktionsschema entspricht.
- Auf dem Server bleibt der Rückweg zu Express (Release, Node.js, Drop-in) bis etwa eine Woche nach der Umstellung;
  danach räumt der Admin ihn ab (letzter Schritt von #75).
