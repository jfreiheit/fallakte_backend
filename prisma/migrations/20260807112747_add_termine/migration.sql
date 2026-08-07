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
