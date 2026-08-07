import 'dotenv/config';
import express, { type NextFunction, type Request, type Response } from 'express';
import cors from 'cors';
import { authRouter } from './routes/auth.js';
import { usersRouter } from './routes/users.js';
import { casesRouter } from './routes/cases.js';
import { documentsRouter } from './routes/documents.js';
import { kfzaRouter } from './routes/kfza.js';
import { attachmentsRouter } from './routes/attachments.js';
import { termineRouter } from './routes/termine.js';

const app = express();
const PORT = Number(process.env.PORT ?? 3000);
const CORS_ORIGIN = process.env.CORS_ORIGIN ?? 'http://localhost:4200';

app.use(cors({ origin: CORS_ORIGIN }));
app.use(express.json());

// Health-Check
app.get('/api/health', (_req, res) => {
  res.json({ status: 'ok', service: 'fallakte-server' });
});

// Routen
app.use('/api/auth', authRouter);
app.use('/api/users', usersRouter);
app.use('/api/cases', casesRouter);
app.use('/api/cases/:caseId/documents', documentsRouter);
app.use('/api/cases/:caseId/kfza', kfzaRouter);
app.use('/api/cases/:caseId/attachments', attachmentsRouter);
app.use('/api/cases/:caseId/termine', termineRouter);

// 404 für unbekannte API-Pfade
app.use('/api', (_req, res) => {
  res.status(404).json({ error: 'Endpunkt nicht gefunden.' });
});

// Zentrale Fehlerbehandlung
app.use((err: unknown, _req: Request, res: Response, _next: NextFunction) => {
  console.error(err);
  res.status(500).json({ error: 'Interner Serverfehler.' });
});

app.listen(PORT, () => {
  console.log(`BEM-Fallakte API läuft auf http://localhost:${PORT}`);
});
