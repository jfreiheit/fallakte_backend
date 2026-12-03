-- V1: Ausgangsschema der BEM-Fallakte (US-04.2, #19, ADR 0004)
--
-- Wörtliche Zusammenfassung der fünf Prisma-Migrationen aus prisma/migrations/ in ihrer Reihenfolge –
-- genau das SQL, aus dem das Produktionsschema entstanden ist. In Produktion wird V1 NICHT ausgeführt:
-- Flyway setzt dort per Baseline (baseline-version=1) auf das bestehende Schema auf. Auf leeren Datenbanken
-- (Entwicklung, Tests) erzeugt V1 dasselbe Schema.
--
-- Diese Datei nie ändern – Schemaänderungen kommen als neue Migration V2__…, V3__… dazu.

-- ===== Prisma-Migration 20260610204720_init =====
-- CreateEnum
CREATE TYPE "BemStatus" AS ENUM ('aktiv', 'offen', 'ausstehend', 'abgeschlossen');

-- CreateTable
CREATE TABLE "cases" (
    "id" SERIAL NOT NULL,
    "vorname" TEXT NOT NULL,
    "nachname" TEXT NOT NULL,
    "status" "BemStatus" NOT NULL DEFAULT 'offen',
    "berechtigtSeit" TEXT NOT NULL,
    "letzteAktivitaet" TEXT NOT NULL DEFAULT '',
    "abteilung" TEXT NOT NULL,
    "firma" TEXT NOT NULL DEFAULT '',
    "sektor" TEXT NOT NULL DEFAULT '',
    "email" TEXT NOT NULL DEFAULT '',
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "cases_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "form_documents" (
    "id" SERIAL NOT NULL,
    "caseId" INTEGER NOT NULL,
    "type" TEXT NOT NULL,
    "payload" JSONB NOT NULL DEFAULT '{}',
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "form_documents_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "kfza_assessments" (
    "id" SERIAL NOT NULL,
    "caseId" INTEGER NOT NULL,
    "sektor" TEXT NOT NULL DEFAULT '',
    "answers" JSONB NOT NULL DEFAULT '{}',
    "customBelastungen" JSONB NOT NULL DEFAULT '[]',
    "criticalCount" INTEGER NOT NULL DEFAULT 0,
    "totalQuestions" INTEGER NOT NULL DEFAULT 0,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "kfza_assessments_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE INDEX "form_documents_caseId_idx" ON "form_documents"("caseId");

-- CreateIndex
CREATE INDEX "kfza_assessments_caseId_idx" ON "kfza_assessments"("caseId");

-- AddForeignKey
ALTER TABLE "form_documents" ADD CONSTRAINT "form_documents_caseId_fkey" FOREIGN KEY ("caseId") REFERENCES "cases"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "kfza_assessments" ADD CONSTRAINT "kfza_assessments_caseId_fkey" FOREIGN KEY ("caseId") REFERENCES "cases"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- ===== Prisma-Migration 20260617134804_add_user_model =====
-- CreateEnum
CREATE TYPE "UserRole" AS ENUM ('admin', 'fallmanager');

-- AlterTable
ALTER TABLE "cases" ADD COLUMN     "userId" INTEGER;

-- CreateTable
CREATE TABLE "users" (
    "id" SERIAL NOT NULL,
    "username" TEXT NOT NULL,
    "passwordHash" TEXT NOT NULL,
    "role" "UserRole" NOT NULL,
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "users_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "users_username_key" ON "users"("username");

-- CreateIndex
CREATE INDEX "cases_userId_idx" ON "cases"("userId");

-- AddForeignKey
ALTER TABLE "cases" ADD CONSTRAINT "cases_userId_fkey" FOREIGN KEY ("userId") REFERENCES "users"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- ===== Prisma-Migration 20260807091648_add_attachments =====
-- CreateTable
CREATE TABLE "attachments" (
    "id" SERIAL NOT NULL,
    "caseId" INTEGER NOT NULL,
    "docType" TEXT NOT NULL,
    "filename" TEXT NOT NULL,
    "storedName" TEXT NOT NULL,
    "mimeType" TEXT NOT NULL,
    "size" INTEGER NOT NULL,
    "uploadedAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "attachments_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "attachments_storedName_key" ON "attachments"("storedName");

-- CreateIndex
CREATE INDEX "attachments_caseId_docType_idx" ON "attachments"("caseId", "docType");

-- AddForeignKey
ALTER TABLE "attachments" ADD CONSTRAINT "attachments_caseId_fkey" FOREIGN KEY ("caseId") REFERENCES "cases"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- ===== Prisma-Migration 20260807111234_add_interessenvertretung =====
-- AlterTable
ALTER TABLE "cases" ADD COLUMN     "interessenvertretung" TEXT[] DEFAULT ARRAY[]::TEXT[];

-- ===== Prisma-Migration 20260807112747_add_termine =====
-- CreateTable
CREATE TABLE "termine" (
    "id" SERIAL NOT NULL,
    "caseId" INTEGER NOT NULL,
    "docType" TEXT NOT NULL,
    "datum" TIMESTAMP(3) NOT NULL,
    "status" TEXT NOT NULL DEFAULT 'geplant',
    "notiz" TEXT NOT NULL DEFAULT '',
    "createdAt" TIMESTAMP(3) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updatedAt" TIMESTAMP(3) NOT NULL,

    CONSTRAINT "termine_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE INDEX "termine_caseId_docType_idx" ON "termine"("caseId", "docType");

-- AddForeignKey
ALTER TABLE "termine" ADD CONSTRAINT "termine_caseId_fkey" FOREIGN KEY ("caseId") REFERENCES "cases"("id") ON DELETE CASCADE ON UPDATE CASCADE;

