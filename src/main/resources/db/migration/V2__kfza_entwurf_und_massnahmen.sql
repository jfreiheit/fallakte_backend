-- #83 (Story #82): KFZA-Entwurf, der automatisch gespeichert wird, und vereinbarte Maßnahmen.
-- Nur additiv: bestehende Auswertungen gelten als abgeschlossen, ein älterer JAR läuft weiter (ddl-auto=validate).

ALTER TABLE "kfza_assessments"
    ADD COLUMN "status" TEXT NOT NULL DEFAULT 'abgeschlossen',
    ADD COLUMN "massnahmen" JSONB NOT NULL DEFAULT '{}',
    ADD COLUMN "updatedAt" TIMESTAMP(3);

UPDATE "kfza_assessments" SET "updatedAt" = "createdAt";

ALTER TABLE "kfza_assessments"
    ALTER COLUMN "updatedAt" SET NOT NULL,
    ALTER COLUMN "updatedAt" SET DEFAULT CURRENT_TIMESTAMP,
    ADD CONSTRAINT "kfza_assessments_status_check" CHECK ("status" IN ('entwurf', 'abgeschlossen'));

-- Höchstens ein Entwurf je Fall
CREATE UNIQUE INDEX "kfza_assessments_ein_entwurf_je_fall" ON "kfza_assessments" ("caseId") WHERE "status" = 'entwurf';
