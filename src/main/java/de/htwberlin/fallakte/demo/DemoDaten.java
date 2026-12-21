package de.htwberlin.fallakte.demo;

import de.htwberlin.fallakte.auth.Passwoerter;
import de.htwberlin.fallakte.cases.BemCase;
import de.htwberlin.fallakte.cases.BemCaseRepository;
import de.htwberlin.fallakte.cases.BemStatus;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Demo-Daten für die lokale Entwicklung – dieselben wie früher {@code prisma/seed.ts} des Express-Backends (bis #75 im Repo).
 *
 * <p>Nur im Profil {@code dev} und nur bei leerer Benutzertabelle: legt {@code admin}, {@code maria.koch} und
 * {@code stefan.berger} an sowie 8 Fälle (die ersten 4 für Maria, die letzten 4 für Stefan). Die Passwörter kommen
 * aus {@code SEED_ADMIN_PASSWORD} und {@code SEED_FALLMANAGER_PASSWORD}; fehlt eine oder ist sie kürzer als
 * 12 Zeichen, startet die Anwendung im Profil {@code dev} nicht – auch bei befüllter Datenbank, damit der Fehler
 * sofort auffällt.
 *
 * <p>Läuft beim Start nach Flyway, aber <b>bevor</b> der Server Anfragen annimmt ({@link SmartInitializingSingleton}).
 * Ein {@code ApplicationRunner} liefe erst danach – dann könnten Health-Check und erste Anmeldungen vor dem Ende der
 * Befüllung kommen.
 */
@Component
@Profile("dev")
public class DemoDaten implements SmartInitializingSingleton {

    private static final Logger LOG = LoggerFactory.getLogger(DemoDaten.class);
    /** Mindestlänge der Startpasswörter (wie früher {@code seed.ts}). */
    static final int MIN_LAENGE = 12;

    /** Ein Demo-Fall; {@code fuer} ist der Anmeldename des Fallmanagers. */
    record DemoFall(String fuer, String vorname, String nachname, BemStatus status, String berechtigtSeit,
            String letzteAktivitaet, String abteilung, String firma, String sektor) {
    }

    /** Die 8 Fälle aus dem früheren {@code seed.ts}, in derselben Reihenfolge (IDs aufsteigend wie dort). */
    static final List<DemoFall> FAELLE = List.of(
            new DemoFall("maria.koch", "Anna", "Becker", BemStatus.aktiv, "12.03.2024", "gestern", "Vertrieb", "Musterbetrieb GmbH", "energie"),
            new DemoFall("maria.koch", "Thomas", "Weber", BemStatus.offen, "04.01.2024", "vor 3 Tagen", "Lager", "Grünanlagen Nord", "gala"),
            new DemoFall("maria.koch", "Sarah", "Müller", BemStatus.aktiv, "22.05.2024", "heute", "Verwaltung", "Stadtwerke Berlin", "verkehr"),
            new DemoFall("maria.koch", "Klaus", "Hoffmann", BemStatus.ausstehend, "18.06.2024", "vor 1 Woche", "Produktion", "Energienetz Süd", "energie"),
            new DemoFall("stefan.berger", "Petra", "Schmidt", BemStatus.abgeschlossen, "01.11.2023", "vor 2 Monaten", "Buchhaltung", "Logistik Express", "verkehr"),
            new DemoFall("stefan.berger", "Marco", "Fischer", BemStatus.aktiv, "30.07.2024", "heute", "IT", "Grünanlagen Nord", "gala"),
            new DemoFall("stefan.berger", "Julia", "Wagner", BemStatus.offen, "14.08.2024", "vor 5 Tagen", "Marketing", "Musterbetrieb GmbH", "energie"),
            new DemoFall("stefan.berger", "Rainer", "Braun", BemStatus.abgeschlossen, "03.04.2023", "vor 6 Monaten", "Einkauf", "Stadtwerke Berlin", "verkehr"));

    private final UserRepository users;
    private final BemCaseRepository cases;
    private final Passwoerter passwoerter;
    private final TransactionTemplate transaktion;
    private final String adminPasswort;
    private final String fallmanagerPasswort;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param users Benutzer
     * @param cases Fälle
     * @param passwoerter bcrypt
     * @param transaktion alles oder nichts
     * @param adminPasswort aus {@code SEED_ADMIN_PASSWORD}
     * @param fallmanagerPasswort aus {@code SEED_FALLMANAGER_PASSWORD}
     * @throws IllegalStateException wenn ein Passwort fehlt oder zu kurz ist
     */
    public DemoDaten(UserRepository users, BemCaseRepository cases, Passwoerter passwoerter,
            TransactionTemplate transaktion,
            @Value("${fallakte.seed.admin-password:}") String adminPasswort,
            @Value("${fallakte.seed.fallmanager-password:}") String fallmanagerPasswort) {
        this.users = users;
        this.cases = cases;
        this.passwoerter = passwoerter;
        this.transaktion = transaktion;
        this.adminPasswort = pruefen("SEED_ADMIN_PASSWORD", adminPasswort);
        this.fallmanagerPasswort = pruefen("SEED_FALLMANAGER_PASSWORD", fallmanagerPasswort);
    }

    @Override
    public void afterSingletonsInstantiated() {
        befuellen();
    }

    /**
     * Legt die Demo-Daten an, wenn es noch keine Benutzer gibt.
     *
     * @return {@code true}, wenn befüllt wurde; {@code false}, wenn übersprungen
     */
    public boolean befuellen() {
        Boolean befuellt = transaktion.execute(status -> {
            long anzahl = users.count();
            if (anzahl > 0) {
                LOG.info("Demo-Daten übersprungen – es existieren bereits {} Benutzer.", anzahl);
                return false;
            }
            // Demo-Zugänge gelten als bereits geändert, sonst müsste jede Vorführung erst Passwörter wechseln (ADR 0009)
            users.save(demoKonto("admin", adminPasswort, UserRole.admin));
            int maria = users.save(demoKonto("maria.koch", fallmanagerPasswort, UserRole.fallmanager)).getId();
            int stefan = users.save(demoKonto("stefan.berger", fallmanagerPasswort, UserRole.fallmanager)).getId();
            for (DemoFall d : FAELLE) {
                var f = new BemCase();
                f.setVorname(d.vorname());
                f.setNachname(d.nachname());
                f.setStatus(d.status());
                f.setBerechtigtSeit(d.berechtigtSeit());
                f.setLetzteAktivitaet(d.letzteAktivitaet());
                f.setAbteilung(d.abteilung());
                f.setFirma(d.firma());
                f.setSektor(d.sektor());
                f.setUserId(d.fuer().equals("maria.koch") ? maria : stefan);
                cases.save(f);
            }
            return true;
        });
        if (Boolean.TRUE.equals(befuellt)) {
            LOG.info("Demo-Daten angelegt: 3 Benutzer, {} BEM-Fälle. Zugänge (Passwörter siehe SEED_ADMIN_PASSWORD / "
                    + "SEED_FALLMANAGER_PASSWORD): admin; Fallmanager maria.koch, stefan.berger", FAELLE.size());
        }
        return Boolean.TRUE.equals(befuellt);
    }

    private User demoKonto(String name, String passwort, UserRole rolle) {
        User u = new User(name, passwoerter.hashen(passwort), rolle);
        u.setMustChangePassword(false);
        return u;
    }

    private static String pruefen(String variable, String wert) {
        if (wert == null || wert.strip().length() < MIN_LAENGE) {
            throw new IllegalStateException("Profil dev: Umgebungsvariable " + variable
                    + " fehlt oder ist kürzer als " + MIN_LAENGE + " Zeichen (Startpasswort der Demo-Konten).");
        }
        return wert;
    }
}
