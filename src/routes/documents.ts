import { NextFunction, Request, Response, Router } from 'express';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

/** Mit mergeParams, da unter /api/cases/:caseId/documents gemountet */
export const documentsRouter = Router({ mergeParams: true });

documentsRouter.use(requireAuth, requireRole('fallmanager'));

/** Prüft, dass der Fall existiert und dem eingeloggten Fallmanager gehört */
async function loadOwnCase(caseId: number, userId: number) {
  const found = await prisma.case.findUnique({ where: { id: caseId } });
  if (!found || found.userId !== userId) return null;
  return found;
}

/** GET /api/cases/:caseId/documents – alle Dokumente eines Falls (nur eigene) */
documentsRouter.get('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const docs = await prisma.formDocument.findMany({
      where: { caseId },
      orderBy: { updatedAt: 'desc' },
    });
    res.json(docs);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases/:caseId/documents – Formular speichern (nur eigene Fälle) */
documentsRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const userId = req.user!.sub;
    const { type, payload } = req.body ?? {};
    if (!type) {
      res.status(400).json({ error: 'Feld "type" ist erforderlich.' });
      return;
    }
    const caseExists = await loadOwnCase(caseId, userId);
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
