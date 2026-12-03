# 0004 – Datenbankschema mit Flyway, Übernahme der Produktion per Baseline

- **Status:** angenommen
- **Datum:** 2026-12-03
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** US-04.2 (#19), ADR 0003

## Kontext
Das Schema der Produktionsdatenbank `gaw` wurde von Prisma aus fünf Migrationen erzeugt (Buchhaltung in
`_prisma_migrations`; ein abgebrochener und wiederholter Versuch von `add_user_model` erklärt den sechsten Eintrag).
Das Spring-Backend soll dieselbe Datenbank ohne Datenmigration übernehmen und künftige Schemaänderungen selbst verwalten.

## Entscheidung
- **Flyway** verwaltet das Schema. `V1__ausgangsschema.sql` ist die *wörtliche* Zusammenfassung der fünf Prisma-Migrationen.
- **Produktion:** `baseline-on-migrate=true`, `baseline-version=1` → Flyway legt nur `flyway_schema_history` mit einem
  Baseline-Eintrag an; V1 wird dort **nicht** ausgeführt, Daten bleiben unverändert. `_prisma_migrations` bleibt liegen
  (für den Rückweg zum Express-Backend) und wird erst nach Abschluss von US-04 entfernt.
- **Leere Datenbanken** (Entwicklung, Tests) erzeugt V1.
- **Hibernate** nur mit `ddl-auto=validate`; Namen 1:1 (`"createdAt"`), Zeitstempel `TIMESTAMP(3)` in UTC
  (`Instant`, auf Millisekunden gekürzt), PostgreSQL-Enums `"BemStatus"`/`"UserRole"` als `NAMED_ENUM`,
  `TEXT[]` als Liste, `JSONB` als unveränderter JSON-Text.
- **Verbindung** weiter über `DATABASE_URL` im Prisma-Format (wird in JDBC-URL/Benutzer/Passwort zerlegt).

## Nachweise (automatisiert, `FlywayBaselineTest`, `EntitiesTest`)
- Datenbank aus den originalen Prisma-Migrationen + Daten → Baseline, nur Eintrag `1/BASELINE`, Daten byte-gleich, Hibernate-Validierung ok.
- `pg_dump --schema-only` von „nur Flyway“ und „wie Produktion“ ist identisch.
- Speichern/Lesen aller Entities inkl. Enum, Array, JSON, UTC-Zeitstempel, Lösch-Kaskade, Altdaten mit `NULL`-Array.
- Abgleich mit dem echten Produktionsschema per Prüfsumme des normalisierten `pg_dump --schema-only` (#19).

## Betrachtete Alternativen
- **Liquibase:** gleichwertig, aber XML/YAML-lastiger; Flyway mit reinem SQL ist für Lehre und Review einfacher.
- **Schema neu von Hibernate erzeugen lassen:** gefährdet Produktionsdaten – verworfen.
- **Prisma weiter für Migrationen nutzen:** hielte Node.js als Abhängigkeit am Leben – verworfen.

## Konsequenzen
- Schemaänderungen nur noch als neue Datei `V2__…sql`; V1 wird nie geändert.
- Solange Express zurückgeholt werden können muss, sind nur **rückwärtsverträgliche** Änderungen erlaubt (Spalten/Tabellen hinzufügen).
