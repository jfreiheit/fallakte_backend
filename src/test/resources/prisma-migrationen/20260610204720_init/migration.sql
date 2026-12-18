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
