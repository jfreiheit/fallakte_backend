-- #39 (Story #38): Startpasswort muss beim ersten Login geändert werden.
-- Standardwert true: Auch alle bei Einführung vorhandenen Konten müssen beim nächsten Login ein neues Passwort
-- vergeben (AK5). Nur additiv: ein älterer JAR läuft weiter (ddl-auto=validate ignoriert die Spalte).

ALTER TABLE "users" ADD COLUMN "mustChangePassword" BOOLEAN NOT NULL DEFAULT true;
