import { PrismaClient, BemStatus } from '@prisma/client';

const prisma = new PrismaClient();

const cases = [
  { vorname: 'Anna', nachname: 'Becker', status: BemStatus.aktiv, berechtigtSeit: '12.03.2024', letzteAktivitaet: 'gestern', abteilung: 'Vertrieb', firma: 'Musterbetrieb GmbH', sektor: 'energie' },
  { vorname: 'Thomas', nachname: 'Weber', status: BemStatus.offen, berechtigtSeit: '04.01.2024', letzteAktivitaet: 'vor 3 Tagen', abteilung: 'Lager', firma: 'Grünanlagen Nord', sektor: 'gala' },
  { vorname: 'Sarah', nachname: 'Müller', status: BemStatus.aktiv, berechtigtSeit: '22.05.2024', letzteAktivitaet: 'heute', abteilung: 'Verwaltung', firma: 'Stadtwerke Berlin', sektor: 'verkehr' },
  { vorname: 'Klaus', nachname: 'Hoffmann', status: BemStatus.ausstehend, berechtigtSeit: '18.06.2024', letzteAktivitaet: 'vor 1 Woche', abteilung: 'Produktion', firma: 'Energienetz Süd', sektor: 'energie' },
  { vorname: 'Petra', nachname: 'Schmidt', status: BemStatus.abgeschlossen, berechtigtSeit: '01.11.2023', letzteAktivitaet: 'vor 2 Monaten', abteilung: 'Buchhaltung', firma: 'Logistik Express', sektor: 'verkehr' },
  { vorname: 'Marco', nachname: 'Fischer', status: BemStatus.aktiv, berechtigtSeit: '30.07.2024', letzteAktivitaet: 'heute', abteilung: 'IT', firma: 'Grünanlagen Nord', sektor: 'gala' },
  { vorname: 'Julia', nachname: 'Wagner', status: BemStatus.offen, berechtigtSeit: '14.08.2024', letzteAktivitaet: 'vor 5 Tagen', abteilung: 'Marketing', firma: 'Musterbetrieb GmbH', sektor: 'energie' },
  { vorname: 'Rainer', nachname: 'Braun', status: BemStatus.abgeschlossen, berechtigtSeit: '03.04.2023', letzteAktivitaet: 'vor 6 Monaten', abteilung: 'Einkauf', firma: 'Stadtwerke Berlin', sektor: 'verkehr' },
];

async function main() {
  const count = await prisma.case.count();
  if (count > 0) {
    console.log(`Seed übersprungen – es existieren bereits ${count} Fälle.`);
    return;
  }
  for (const c of cases) {
    await prisma.case.create({ data: c });
  }
  console.log(`${cases.length} BEM-Fälle angelegt.`);
}

main()
  .catch((e) => {
    console.error(e);
    process.exit(1);
  })
  .finally(() => prisma.$disconnect());
