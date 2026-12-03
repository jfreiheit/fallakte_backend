import { randomUUID } from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { NextFunction, Request, Response, Router } from 'express';
import multer from 'multer';
import { prisma } from '../db.js';
import { requireAuth, requireRole } from '../middleware/auth.js';

/** Mit mergeParams, da unter /api/cases/:caseId/attachments gemountet */
export const attachmentsRouter = Router({ mergeParams: true });

attachmentsRouter.use(requireAuth, requireRole('fallmanager'));

/** BEM-Schritte, denen laut Fachanforderung Dokumente zugeordnet werden können */
const ALLOWED_DOC_TYPES = ['info', 'analyse', 'massnahmen', 'beendigung', 'kfza', 'vereinbarung'];

/** Erlaubte Dateiformate: Word- und PDF-Dokumente */
const ALLOWED_MIME_TYPES: Record<string, string> = {
  'application/pdf': '.pdf',
  'application/msword': '.doc',
  'application/vnd.openxmlformats-officedocument.wordprocessingml.document': '.docx',
};

const MAX_FILE_SIZE = 20 * 1024 * 1024; // 20 MB

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const UPLOAD_ROOT = path.join(__dirname, '../../uploads');

/** Ordner eines Falls; wird bei Bedarf angelegt */
function caseUploadDir(caseId: number): string {
  const dir = path.join(UPLOAD_ROOT, String(caseId));
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

const storage = multer.diskStorage({
  destination: (req, _file, cb) => {
    const caseId = Number((req.params as { caseId: string }).caseId);
    cb(null, caseUploadDir(caseId));
  },
  filename: (_req, file, cb) => {
    // Zufälliger Dateiname auf Basis des geprüften MIME-Typs – verhindert
    // Path-Traversal/Kollisionen über den vom Client gesendeten Originalnamen.
    const ext = ALLOWED_MIME_TYPES[file.mimetype] ?? '';
    cb(null, `${randomUUID()}${ext}`);
  },
});

const upload = multer({
  storage,
  limits: { fileSize: MAX_FILE_SIZE },
  fileFilter: (_req, file, cb) => {
    if (!ALLOWED_MIME_TYPES[file.mimetype]) {
      cb(new Error('UNSUPPORTED_TYPE'));
      return;
    }
    cb(null, true);
  },
});

/**
 * multer/busboy liest den Dateinamen aus dem multipart-Header als Latin-1, Browser senden UTF-8
 * ("Ärztlicher" kam als "Ãrztlicher" an, #64). Bytes zurückgewinnen und als UTF-8 lesen.
 */
function originalName(latin1: string): string {
  const utf8 = Buffer.from(latin1, 'latin1').toString('utf8');
  return utf8.includes('\uFFFD') ? latin1 : utf8; // war kein gültiges UTF-8 → unverändert lassen
}

/** Prüft, dass der Fall existiert und dem eingeloggten Fallmanager gehört */
async function loadOwnCase(caseId: number, userId: number) {
  const found = await prisma.case.findUnique({ where: { id: caseId } });
  if (!found || found.userId !== userId) return null;
  return found;
}

/** GET /api/cases/:caseId/attachments?docType=info – Dokumente eines Falls (optional gefiltert) */
attachmentsRouter.get('/', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const docType = typeof req.query.docType === 'string' ? req.query.docType : undefined;
    const list = await prisma.attachment.findMany({
      where: { caseId, ...(docType ? { docType } : {}) },
      orderBy: { uploadedAt: 'desc' },
      select: { id: true, caseId: true, docType: true, filename: true, mimeType: true, size: true, uploadedAt: true },
    });
    res.json(list);
  } catch (err) {
    next(err);
  }
});

/** POST /api/cases/:caseId/attachments – Dokument hochladen (multipart/form-data: file, docType) */
attachmentsRouter.post('/', (req: Request, res: Response, next: NextFunction) => {
  const caseId = Number((req.params as { caseId: string }).caseId);
  const userId = req.user!.sub;

  loadOwnCase(caseId, userId)
    .then((found) => {
      if (!found) {
        res.status(404).json({ error: 'Fall nicht gefunden.' });
        return;
      }

      upload.single('file')(req, res, async (err: unknown) => {
        try {
          if (err instanceof multer.MulterError) {
            if (err.code === 'LIMIT_FILE_SIZE') {
              res.status(400).json({ error: 'Datei ist zu groß (max. 20 MB).' });
              return;
            }
            res.status(400).json({ error: 'Datei-Upload fehlgeschlagen.' });
            return;
          }
          if (err instanceof Error && err.message === 'UNSUPPORTED_TYPE') {
            res.status(400).json({ error: 'Nur Word- (.doc, .docx) und PDF-Dateien sind erlaubt.' });
            return;
          }
          if (err) {
            next(err);
            return;
          }

          const file = req.file;
          if (!file) {
            res.status(400).json({ error: 'Feld "file" ist erforderlich.' });
            return;
          }
          const docType = req.body?.docType;
          if (!ALLOWED_DOC_TYPES.includes(docType)) {
            fs.unlink(file.path, () => {});
            res.status(400).json({ error: `Ungültiger Schritt: ${docType}` });
            return;
          }

          const created = await prisma.attachment.create({
            data: {
              caseId,
              docType,
              filename: originalName(file.originalname).slice(0, 255),
              storedName: file.filename,
              mimeType: file.mimetype,
              size: file.size,
            },
            select: { id: true, caseId: true, docType: true, filename: true, mimeType: true, size: true, uploadedAt: true },
          });
          await prisma.case.update({ where: { id: caseId }, data: { letzteAktivitaet: 'gerade eben' } });
          res.status(201).json(created);
        } catch (innerErr) {
          next(innerErr);
        }
      });
    })
    .catch(next);
});

/** GET /api/cases/:caseId/attachments/:id/download – Datei herunterladen */
attachmentsRouter.get('/:id/download', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const attachment = await prisma.attachment.findUnique({ where: { id } });
    if (!attachment || attachment.caseId !== caseId) {
      res.status(404).json({ error: 'Dokument nicht gefunden.' });
      return;
    }
    const filePath = path.join(caseUploadDir(caseId), attachment.storedName);
    if (!fs.existsSync(filePath)) {
      res.status(404).json({ error: 'Datei nicht mehr vorhanden.' });
      return;
    }
    res.setHeader('Content-Type', attachment.mimeType);
    res.setHeader(
      'Content-Disposition',
      `attachment; filename*=UTF-8''${encodeURIComponent(attachment.filename)}`,
    );
    res.sendFile(filePath);
  } catch (err) {
    next(err);
  }
});

/** DELETE /api/cases/:caseId/attachments/:id – Dokument löschen */
attachmentsRouter.delete('/:id', async (req: Request, res: Response, next: NextFunction) => {
  try {
    const caseId = Number((req.params as { caseId: string }).caseId);
    const id = Number(req.params.id);
    const userId = req.user!.sub;
    const found = await loadOwnCase(caseId, userId);
    if (!found) {
      res.status(404).json({ error: 'Fall nicht gefunden.' });
      return;
    }
    const attachment = await prisma.attachment.findUnique({ where: { id } });
    if (!attachment || attachment.caseId !== caseId) {
      res.status(404).json({ error: 'Dokument nicht gefunden.' });
      return;
    }
    await prisma.attachment.delete({ where: { id } });
    const filePath = path.join(caseUploadDir(caseId), attachment.storedName);
    fs.unlink(filePath, () => {});
    res.status(204).send();
  } catch (err) {
    next(err);
  }
});
