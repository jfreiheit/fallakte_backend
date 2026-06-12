import { NextFunction, Request, Response, Router } from 'express';
import { Prisma } from '@prisma/client';
import { prisma } from '../db.js';

export const casesRouter = Router();

const VALID_STATUS = ['aktiv', 'offen', 'ausstehend', 'abgeschlossen'];

/** GET /api/cases – alle Fälle (neueste zuerst) */
casesRouter.get('/', async (_req: Request, res: Response, next: NextFunction) => {
  try {
    const cases = await prisma.case.findMany({ orderBy: { id: 'asc' } });
    res.json(cases);
  } catch (err) {
    next(err);
  }
});

/** GET /api/cases/:id – einzelner Fall inkl. Dokumente und KFZA */
casesRouter.get('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    const found = await prisma.case.findUnique({
      where: { id },
      include: { documents: true, kfzaAssessments: true },
    });
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    res.json(found);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases – neuen Fall anlegen */
casesRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const { vorname, nachname, status, berechtigtSeit, letzteAktivitaet, abteilung, firma, sektor, email } = req.body ?? {};
    if (!vorname || !nachname) {
      res.status(400).json({ error: 'Vorname und Nachname sind erforderlich.' });
      return;
    }
    if (status && !VALID_STATUS.includes(status)) {
      res.status(400).json({ error: `Ungültiger Status: ${status}` });
      return;
    }
    const created = await prisma.case.create({
      data: {
        vorname,
        nachname,
        status: status ?? 'offen',
        berechtigtSeit: berechtigtSeit ?? new Date().toLocaleDateString('de-DE'),
        letzteAktivitaet: letzteAktivitaet ?? 'gerade eben',
        abteilung: abteilung ?? '',
        firma: firma ?? '',
        sektor: sektor ?? '',
        email: email ?? '',
      },
    });
    res.status(201).json(created);
  } catch (err) {
    next(err);
  }
});

/** PATCH /api/cases/:id – Fall aktualisieren */
casesRouter.patch('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    const { status } = req.body ?? {};
    if (status && !VALID_STATUS.includes(status)) {
      res.status(400).json({ error: `Ungültiger Status: ${status}` });
      return;
    }
    const updated = await prisma.case.update({ where: { id }, data: req.body ?? {} });
    res.json(updated);
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2025') {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    next(err);
  }
});

/** DELETE /api/cases/:id – Fall löschen */
casesRouter.delete('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    await prisma.case.delete({ where: { id } });
    res.status(204).send();
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2025') {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    next(err);
  }
});
