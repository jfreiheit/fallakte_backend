import { NextFunction, Request, Response, Router } from 'express';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

/** Mit mergeParams, da unter /api/cases/:caseId/kfza gemountet */
export const kfzaRouter = Router({ mergeParams: true });

kfzaRouter.use(requireAuth, requireRole('fallmanager'));

/** GET /api/cases/:caseId/kfza – alle KFZA-Auswertungen eines Falls */
kfzaRouter.get('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const list = await prisma.kfzaAssessment.findMany({
      where: { caseId },
      orderBy: { createdAt: 'desc' },
    });
    res.json(list);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases/:caseId/kfza – KFZA-Auswertung speichern */
kfzaRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const { sektor, answers, customBelastungen, criticalCount, totalQuestions } = req.body ?? {};
    if (!answers || typeof answers !== 'object') {
      res.status(400).json({ error: 'Feld "answers" ist erforderlich.' });
      return;
    }
    const caseExists = await prisma.case.findUnique({ where: { id: caseId } });
    if (!caseExists) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const created = await prisma.kfzaAssessment.create({
      data: {
        caseId,
        sektor: sektor ?? '',
        answers,
        customBelastungen: customBelastungen ?? [],
        criticalCount: criticalCount ?? 0,
        totalQuestions: totalQuestions ?? 0,
      },
    });
    await prisma.case.update({
      where: { id: caseId },
      data: { letzteAktivitaet: 'gerade eben' },
    });
    res.status(201).json(created);
  } catch (err) {
    next(err);
  }
});
