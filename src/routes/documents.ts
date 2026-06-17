import { NextFunction, Request, Response, Router } from 'express';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

/** Mit mergeParams, da unter /api/cases/:caseId/documents gemountet */
export const documentsRouter = Router({ mergeParams: true });

documentsRouter.use(requireAuth, requireRole('fallmanager'));

/** GET /api/cases/:caseId/documents – alle Dokumente eines Falls */
documentsRouter.get('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const docs = await prisma.formDocument.findMany({
      where: { caseId },
      orderBy: { updatedAt: 'desc' },
    });
    res.json(docs);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases/:caseId/documents – Formular speichern */
documentsRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const { type, payload } = req.body ?? {};
    if (!type) {
      res.status(400).json({ error: 'Feld "type" ist erforderlich.' });
      return;
    }
    const caseExists = await prisma.case.findUnique({ where: { id: caseId } });
    if (!caseExists) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const created = await prisma.formDocument.create({
      data: { caseId, type, payload: payload ?? {} },
    });
    // Letzte Aktivität des Falls aktualisieren
    await prisma.case.update({
      where: { id: caseId },
      data: { letzteAktivitaet: 'gerade eben' },
    });
    res.status(201).json(created);
  } catch (err) {
    next(err);
  }
});
