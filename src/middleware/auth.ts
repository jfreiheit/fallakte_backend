import { NextFunction, Request, Response } from 'express';
import jwt from 'jsonwebtoken';

const JWT_SECRET = process.env.JWT_SECRET ?? 'fallakte-dev-secret';

export interface AuthUser {
  sub: number;
  username: string;
  role: 'admin' | 'fallmanager';
}

// Express Request um req.user erweitern
declare global {
  namespace Express {
    interface Request {
      user?: AuthUser;
    }
  }
}

/** Prüft das Bearer-Token und setzt req.user. Bricht mit 401 ab wenn fehlt/ungültig. */
export function requireAuth(req: Request, res: Response, next: NextFunction): void {
  const header = req.headers.authorization;
  if (!header?.startsWith('Bearer ')) {
    res.status(401).json({ error: 'Nicht authentifiziert.' });
    return;
  }
  try {
    const payload = jwt.verify(header.slice(7), JWT_SECRET) as unknown as AuthUser;
    req.user = payload;
    next();
  } catch {
    res.status(401).json({ error: 'Ungültiges oder abgelaufenes Token.' });
  }
}

/** Middleware-Factory: prüft ob req.user eine der erlaubten Rollen hat. */
export function requireRole(...roles: Array<'admin' | 'fallmanager'>) {
  return (req: Request, res: Response, next: NextFunction): void => {
    if (!req.user || !roles.includes(req.user.role)) {
      res.status(403).json({ error: 'Keine Berechtigung.' });
      return;
    }
    next();
  };
}
