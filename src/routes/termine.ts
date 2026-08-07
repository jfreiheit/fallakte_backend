import { NextFunction, Request, Response, Router } from 'express';
import { Prisma } from '@prisma/client';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

/** Mit mergeParams, da unter /api/cases/:caseId/termine gemountet */
export const termineRouter = Router({ mergeParams: true });

termineRouter.use(requireAuth, requireRole('fallmanager'));

/** BEM-Schritte, für die im Bereich "Status und Planung" Termine erfasst werden können */
const VALID_DOC_TYPES = ['anschreiben', 'info', 'analyse', 'massnahmen', 'kfza', 'vereinbarung', 'beendigung'];

const VALID_STATUS = ['geplant', 'durchgefuehrt'];

/** Prüft, dass der Fall existiert und dem eingeloggten Fallmanager gehört */
async function loadOwnCase(caseId: number, userId: number) {
  const found = await prisma.case.findUnique({ where: { id: caseId } });
  if (!found || found.userId !== userId) return null;
  return found;
}

/** GET /api/cases/:caseId/termine?docType=info – Termine eines Falls (optional gefiltert) */
termineRouter.get('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const docType = typeof req.query.docType === 'string' ? req.query.docType : undefined;
    const list = await prisma.termin.findMany({
      where: { caseId, ...(docType ? { docType } : {}) },
      orderBy: { datum: 'asc' },
    });
    res.json(list);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases/:caseId/termine – neuen Termin anlegen */
termineRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const { docType, datum, status, notiz } = req.body ?? {};
    if (!VALID_DOC_TYPES.includes(docType)) {
      res.status(400).json({ error: `Ungültiger Schritt: ${docType}` });
      return;
    }
    const parsedDatum = new Date(datum);
    if (!datum || Number.isNaN(parsedDatum.getTime())) {
      res.status(400).json({ error: 'Feld "datum" ist erforderlich und muss ein gültiges Datum sein.' });
      return;
    }
    if (status !== undefined && !VALID_STATUS.includes(status)) {
      res.status(400).json({ error: `Ungültiger Status: ${status}` });
      return;
    }
    const created = await prisma.termin.create({
      data: {
        caseId,
        docType,
        datum: parsedDatum,
        status: status ?? 'geplant',
        notiz: notiz ?? '',
      },
    });
    res.status(201).json(created);
  } catch (err) {
    next(err);
  }
});

/** PATCH /api/cases/:caseId/termine/:id – Termin aktualisieren (Datum, Status, Notiz) */
termineRouter.patch('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const existing = await prisma.termin.findUnique({ where: { id } });
    if (!existing || existing.caseId !== caseId) {
      res.status(404).json({ error: 'Termin nicht gefunden.' });
      return;
    }
    const { datum, status, notiz } = req.body ?? {};
    const data: Prisma.TerminUpdateInput = {};
    if (datum !== undefined) {
      const parsedDatum = new Date(datum);
      if (Number.isNaN(parsedDatum.getTime())) {
        res.status(400).json({ error: 'Feld "datum" muss ein gültiges Datum sein.' });
        return;
      }
      data.datum = parsedDatum;
    }
    if (status !== undefined) {
      if (!VALID_STATUS.includes(status)) {
        res.status(400).json({ error: `Ungültiger Status: ${status}` });
        return;
      }
      data.status = status;
    }
    if (notiz !== undefined) data.notiz = notiz;

    const updated = await prisma.termin.update({ where: { id }, data });
    res.json(updated);
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2025') {
      res.status(404).json({ error: 'Termin nicht gefunden.' });
      return;
    }
    next(err);
  }
});

/** DELETE /api/cases/:caseId/termine/:id – Termin löschen */
termineRouter.delete('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const existing = await prisma.termin.findUnique({ where: { id } });
    if (!existing || existing.caseId !== caseId) {
      res.status(404).json({ error: 'Termin nicht gefunden.' });
      return;
    }
    await prisma.termin.delete({ where: { id } });
    res.status(204).send();
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2025') {
      res.status(404).json({ error: 'Termin nicht gefunden.' });
      return;
    }
    next(err);
  }
});
