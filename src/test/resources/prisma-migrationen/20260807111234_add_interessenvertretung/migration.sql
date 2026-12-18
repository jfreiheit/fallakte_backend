-- AlterTable
ALTER TABLE "cases" ADD COLUMN     "interessenvertretung" TEXT[] DEFAULT ARRAY[]::TEXT[];
