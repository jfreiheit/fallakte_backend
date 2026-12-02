import { PrismaClient, BemStatus } from '@prisma/client';
import 'dotenv/config';
import bcrypt from 'bcryptjs';

const prisma = new PrismaClient();

/**
 * Liest ein Startpasswort aus einer Umgebungsvariablen.
 * Passwörter stehen nie im Code; ohne Variable bricht der Seed ab,
 * statt Konten mit leerem oder bekanntem Passwort anzulegen.
 */
function requireEnv(name: string): string {
  const value = process.env[name];
  if (!value || value.trim().length < 12) {
    console.error(
      `Abbruch: Umgebungsvariable ${name} fehlt oder ist kürzer als 12 Zeichen.\n` +
        'Bitte in .env setzen (Vorlage: .env.example).',
    );
    process.exit(1);
  }
  return value;
}

const adminPassword = requireEnv('SEED_ADMIN_PASSWORD');
const fallmanagerPassword = requireEnv('SEED_FALLMANAGER_PASSWORD');

const users = [
  {
    username: 'admin',
    password: adminPassword,
    role: 'admin' as const,
  },
  {
    username: 'maria.koch',
    password: fallmanagerPassword,
    role: 'fallmanager' as const,
  },
  {
    username: 'stefan.berger',
    password: fallmanagerPassword,
    role: 'fallmanager' as const,
  },
];

// Fälle werden nach dem Anlegen der Benutzer mit deren IDs verknüpft.
// maria.koch bekommt die ersten 4, stefan.berger die letzten 4.
const casesForMaria = [
  { vorname: 'Anna',   nachname: 'Becker',   status: BemStatus.aktiv,         berechtigtSeit: '12.03.2024', letzteAktivitaet: 'gestern',         abteilung: 'Vertrieb',    firma: 'Musterbetrieb GmbH', sektor: 'energie' },
  { vorname: 'Thomas', nachname: 'Weber',     status: BemStatus.offen,         berechtigtSeit: '04.01.2024', letzteAktivitaet: 'vor 3 Tagen',     abteilung: 'Lager',       firma: 'Grünanlagen Nord',   sektor: 'gala' },
  { vorname: 'Sarah',  nachname: 'Müller',    status: BemStatus.aktiv,         berechtigtSeit: '22.05.2024', letzteAktivitaet: 'heute',            abteilung: 'Verwaltung',  firma: 'Stadtwerke Berlin',  sektor: 'verkehr' },
  { vorname: 'Klaus',  nachname: 'Hoffmann',  status: BemStatus.ausstehend,    berechtigtSeit: '18.06.2024', letzteAktivitaet: 'vor 1 Woche',     abteilung: 'Produktion',  firma: 'Energienetz Süd',    sektor: 'energie' },
];

const casesForStefan = [
  { vorname: 'Petra',  nachname: 'Schmidt',   status: BemStatus.abgeschlossen, berechtigtSeit: '01.11.2023', letzteAktivitaet: 'vor 2 Monaten',   abteilung: 'Buchhaltung', firma: 'Logistik Express',   sektor: 'verkehr' },
  { vorname: 'Marco',  nachname: 'Fischer',   status: BemStatus.aktiv,         berechtigtSeit: '30.07.2024', letzteAktivitaet: 'heute',            abteilung: 'IT',          firma: 'Grünanlagen Nord',   sektor: 'gala' },
  { vorname: 'Julia',  nachname: 'Wagner',    status: BemStatus.offen,         berechtigtSeit: '14.08.2024', letzteAktivitaet: 'vor 5 Tagen',     abteilung: 'Marketing',   firma: 'Musterbetrieb GmbH', sektor: 'energie' },
  { vorname: 'Rainer', nachname: 'Braun',     status: BemStatus.abgeschlossen, berechtigtSeit: '03.04.2023', letzteAktivitaet: 'vor 6 Monaten',   abteilung: 'Einkauf',     firma: 'Stadtwerke Berlin',  sektor: 'verkehr' },
];

async function main() {
  const userCount = await prisma.user.count();
  if (userCount > 0) {
    console.log(`Seed übersprungen – es existieren bereits ${userCount} Benutzer.`);
    return;
  }

  // Alte Fälle ohne Benutzer (aus der Zeit vor der Auth-Implementierung) bereinigen
  const deleted = await prisma.case.deleteMany();
  if (deleted.count > 0) {
    console.log(`${deleted.count} bestehende Fälle gelöscht (Neustart mit Benutzern).`);
  }

  // Benutzer anlegen
  const createdUsers: Record<string, number> = {};
  for (const u of users) {
    const passwordHash = await bcrypt.hash(u.password, 12);
    const created = await prisma.user.create({
      data: { username: u.username, passwordHash, role: u.role },
    });
    createdUsers[u.username] = created.id;
    console.log(`Benutzer angelegt: ${u.username} (${u.role})`);
  }

  // Fälle für maria.koch
  for (const c of casesForMaria) {
    await prisma.case.create({ data: { ...c, userId: createdUsers['maria.koch'] } });
  }

  // Fälle für stefan.berger
  for (const c of casesForStefan) {
    await prisma.case.create({ data: { ...c, userId: createdUsers['stefan.berger'] } });
  }

  console.log(`${casesForMaria.length + casesForStefan.length} BEM-Fälle angelegt.`);
  console.log('');
  console.log('Demo-Zugänge (Passwörter siehe SEED_ADMIN_PASSWORD / SEED_FALLMANAGER_PASSWORD):');
  console.log('  Admin:       admin');
  console.log('  Fallmanager: maria.koch, stefan.berger');
}

main()
  .catch((e) => {
    console.error(e);
    process.exit(1);
  })
  .finally(() => prisma.$disconnect());
