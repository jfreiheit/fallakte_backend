import { NextFunction, Request, Response, Router } from 'express';
import { Prisma } from '@prisma/client';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

export const casesRouter = Router();

const VALID_STATUS = ['aktiv', 'offen', 'ausstehend', 'abgeschlossen'];

/** Erlaubte Interessenvertretungen (entspricht INTERESSENVERTRETUNG_OPTIONS im Frontend) */
const VALID_INTERESSENVERTRETUNG = ['betriebsrat', 'gleichstellung', 'schwerbehinderung'];

/** Prüft, dass `value` ein Array aus ausschließlich erlaubten Interessenvertretungs-Keys ist */
function isValidInteressenvertretung(value: unknown): value is string[] {
  return Array.isArray(value) && value.every((v) => VALID_INTERESSENVERTRETUNG.includes(v));
}

// Alle Case-Routen erfordern Fallmanager-Rolle
casesRouter.use(requireAuth, requireRole('fallmanager'));

/** GET /api/cases – Fälle des eingeloggten Fallmanagers */
casesRouter.get('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const userId = req.user!.sub;
    const cases = await prisma.case.findMany({
      where: { userId },
      orderBy: { id: 'asc' },
    });
    res.json(cases);
  } catch (err) {
    next(err);
  }
});

/** GET /api/cases/:id – einzelner Fall (nur eigene) */
casesRouter.get('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const found = await prisma.case.findUnique({
      where: { id },
      include: { documents: true, kfzaAssessments: true },
    });
    if (!found || found.userId !== userId) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    res.json(found);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases – neuen Fall anlegen (userId aus JWT) */
casesRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const userId = req.user!.sub;
    const { vorname, nachname, status, berechtigtSeit, letzteAktivitaet, abteilung, firma, sektor, email, interessenvertretung } = req.body ?? {};
    if (!vorname || !nachname) {
      res.status(400).json({ error: 'Vorname und Nachname sind erforderlich.' });
      return;
    }
    if (status && !VALID_STATUS.includes(status)) {
      res.status(400).json({ error: `Ungültiger Status: ${status}` });
      return;
    }
    if (interessenvertretung !== undefined && !isValidInteressenvertretung(interessenvertretung)) {
      res.status(400).json({ error: `Ungültige Interessenvertretung: ${interessenvertretung}` });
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
        interessenvertretung: interessenvertretung ?? [],
        userId,
      },
    });
    res.status(201).json(created);
  } catch (err) {
    next(err);
  }
});

/** PATCH /api/cases/:id – Fall aktualisieren (nur eigene) */
casesRouter.patch('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const existing = await prisma.case.findUnique({ where: { id } });
    if (!existing || existing.userId !== userId) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const { vorname, nachname, status, berechtigtSeit, abteilung, firma, sektor, email, interessenvertretung } = req.body ?? {};
    if (status !== undefined && !VALID_STATUS.includes(status)) {
      res.status(400).json({ error: `Ungültiger Status: ${status}` });
      return;
    }
    if (interessenvertretung !== undefined && !isValidInteressenvertretung(interessenvertretung)) {
      res.status(400).json({ error: `Ungültige Interessenvertretung: ${interessenvertretung}` });
      return;
    }
    // Explizite Feldliste statt req.body direkt zu übernehmen: verhindert,
    // dass z. B. userId per Mass Assignment umgeschrieben werden kann.
    const data: Prisma.CaseUpdateInput = {};
    if (vorname !== undefined) data.vorname = vorname;
    if (nachname !== undefined) data.nachname = nachname;
    if (status !== undefined) data.status = status;
    if (berechtigtSeit !== undefined) data.berechtigtSeit = berechtigtSeit;
    if (abteilung !== undefined) data.abteilung = abteilung;
    if (firma !== undefined) data.firma = firma;
    if (sektor !== undefined) data.sektor = sektor;
    if (email !== undefined) data.email = email;
    if (interessenvertretung !== undefined) data.interessenvertretung = interessenvertretung;

    const updated = await prisma.case.update({ where: { id }, data });
    res.json(updated);
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2025') {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    next(err);
  }
});

/** DELETE /api/cases/:id – Fall löschen (nur eigene) */
casesRouter.delete('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const existing = await prisma.case.findUnique({ where: { id } });
    if (!existing || existing.userId !== userId) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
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
