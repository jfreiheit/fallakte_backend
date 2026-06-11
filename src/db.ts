import { PrismaClient } from '@prisma/client';

/** Gemeinsame Prisma-Client-Instanz für die gesamte App */
export const prisma = new PrismaClient();
