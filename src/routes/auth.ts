import { NextFunction, Request, Response, Router } from 'express';
import bcrypt from 'bcryptjs';
import jwt from 'jsonwebtoken';
import { prisma } from '../db.js';
import { requireAuth } from '../middleware/auth.js';

export const authRouter = Router();

const JWT_SECRET = process.env.JWT_SECRET ?? 'fallakte-dev-secret';

/** POST /api/auth/login – Anmeldung mit Benutzername + Passwort */
authRouter.post('/login', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const { username, password } = req.body ?? {};
    if (!username || !password) {
      res.status(400).json({ error: 'Benutzername und Passwort sind erforderlich.' });
      return;
    }
    const user = await prisma.user.findUnique({ where: { username } });
    if (!user || !(await bcrypt.compare(String(password), user.passwordHash))) {
      res.status(401).json({ error: 'Ungültige Anmeldedaten.' });
      return;
    }
    const token = jwt.sign(
      { sub: user.id, username: user.username, role: user.role },
      JWT_SECRET,
      { expiresIn: '8h' },
    );
    res.json({
      token,
      user: { id: user.id, username: user.username, role: user.role },
    });
  } catch (err) {
    next(err);
  }
});

/** GET /api/auth/me – Gibt den aktuell eingeloggten Benutzer zurück */
authRouter.get('/me', requireAuth, (req: Request, res: Response) => {
  res.json(req.user);
});
