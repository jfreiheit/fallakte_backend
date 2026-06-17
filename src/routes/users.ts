import { NextFunction, Request, Response, Router } from 'express';
import bcrypt from 'bcryptjs';
import { Prisma } from '@prisma/client';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

export const usersRouter = Router();

// Alle User-Routen erfordern Admin-Rolle
usersRouter.use(requireAuth, requireRole('admin'));

/** GET /api/users – Alle Fallmanager (für Admin-Übersicht) */
usersRouter.get('/', async (_req: Request, res: Response, next: NextFunction) => {
  try {
    const users = await prisma.user.findMany({
      where: { role: 'fallmanager' },
      select: {
        id: true,
        username: true,
        role: true,
        createdAt: true,
        _count: { select: { cases: true } },
      },
      orderBy: { username: 'asc' },
    });
    res.json(users);
  } catch (err) {
    next(err);
  }
});

/** POST /api/users – Neuen Fallmanager anlegen */
usersRouter.post('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const { username, password } = req.body ?? {};
    if (!username || !password) {
      res.status(400).json({ error: 'Benutzername und Passwort sind erforderlich.' });
      return;
    }
    if (String(password).length < 6) {
      res.status(400).json({ error: 'Passwort muss mindestens 6 Zeichen haben.' });
      return;
    }
    const passwordHash = await bcrypt.hash(String(password), 12);
    const user = await prisma.user.create({
      data: { username: String(username), passwordHash, role: 'fallmanager' },
      select: { id: true, username: true, role: true, createdAt: true },
    });
    res.status(201).json(user);
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2002') {
      res.status(409).json({ error: 'Benutzername bereits vergeben.' });
      return;
    }
    next(err);
  }
});

/** DELETE /api/users/:id – Fallmanager löschen */
usersRouter.delete('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const id = Number(req.params.id);
    await prisma.user.delete({ where: { id } });
    res.status(204).send();
  } catch (err) {
    if (err instanceof Prisma.PrismaClientKnownRequestError && err.code === 'P2025') {
      res.status(404).json({ error: 'Benutzer nicht gefunden.' });
      return;
    }
    next(err);
  }
});
