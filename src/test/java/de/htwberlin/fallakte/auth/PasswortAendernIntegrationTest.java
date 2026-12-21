package de.htwberlin.fallakte.auth;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** Startpasswort ändern (#39, Story #38, ADR 0009) – je Akzeptanzkriterium ein Test. */
class PasswortAendernIntegrationTest extends HttpTestBasis {

    private static final String GESPERRT = "Bitte zuerst ein eigenes Passwort vergeben.";
    /** Zufällige Test-Passwörter – nie feste Literale im öffentlichen Repo (Secret-Scanner). */
    private static final String NEU = zufall(20);
    private static final String START = zufall(9);

    private static String zufall(int laenge) {
        String z = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        return z.substring(0, laenge);
    }

    private Antwort aendern(String token, String bisher, String neu) throws Exception {
        return anfrage("POST", "/api/auth/change-password", token, Map.of("currentPassword", bisher, "newPassword", neu));
    }

    @Test
    void ak1MitStartpasswortIstNurDerPasswortwechselErlaubt() throws Exception {
        Konto k = neuerBenutzerMitStartpasswort(UserRole.fallmanager);
        Antwort a = login(k);
        assertThat(a.status()).isEqualTo(200);
        assertThat(a.json().get("user").get("mustChangePassword").asBoolean()).isTrue();
        String token = a.json().get("token").asString();

        fehler(anfrage("GET", "/api/cases", token, null), 403, GESPERRT);
        fehler(anfrage("POST", "/api/cases", token, Map.of("vorname", "A", "nachname", "B")), 403, GESPERRT);
        fehler(anfrage("GET", "/api/cases/1/documents", token, null), 403, GESPERRT);
        assertThat(anfrage("GET", "/api/auth/me", token, null).json().get("mustChangePassword").asBoolean()).isTrue();

        Antwort g = aendern(token, k.passwort(), NEU);
        assertThat(g.status()).as(g.body()).isEqualTo(200);
        assertThat(g.json().get("user").get("mustChangePassword").asBoolean()).isFalse();
        String neuesToken = g.json().get("token").asString();
        assertThat(anfrage("GET", "/api/cases", neuesToken, null).status()).isEqualTo(200);
        fehler(anfrage("GET", "/api/cases", token, null), 403, GESPERRT);

        fehler(login(k), 401, "Ungültige Anmeldedaten.");
        Antwort b = login(k.name(), NEU);
        assertThat(b.json().get("user").get("mustChangePassword").asBoolean()).isFalse();
    }

    @Test
    void ak1AuchAdminsMitStartpasswortSindGesperrt() throws Exception {
        Konto k = neuerBenutzerMitStartpasswort(UserRole.admin);
        String token = token(k);
        fehler(anfrage("GET", "/api/users", token, null), 403, GESPERRT);
        fehler(anfrage("GET", "/api/cases", token, null), 403, "Keine Berechtigung.");
    }

    @Test
    void ak2PasswortregelnMitVerstaendlicherMeldung() throws Exception {
        Konto k = neuerBenutzerMitStartpasswort(UserRole.fallmanager);
        String token = token(k);
        fehler(aendern(token, k.passwort(), zufall(11)), 400, "Das neue Passwort muss mindestens 12 Zeichen haben.");
        fehler(aendern(token, k.passwort(), k.passwort()), 400,
                "Das neue Passwort muss sich vom bisherigen unterscheiden.");
        fehler(aendern(token, k.passwort(), "x".repeat(73)), 400, "Das neue Passwort darf höchstens 72 Zeichen haben.");
        fehler(anfrage("POST", "/api/auth/change-password", token, Map.of("newPassword", NEU)), 400,
                "Bisheriges und neues Passwort sind erforderlich.");
        fehler(anfrage("POST", "/api/auth/change-password", token, Map.of("currentPassword", 1, "newPassword", NEU)),
                400, "Bisheriges und neues Passwort sind erforderlich.");
        assertThat(aendern(token, k.passwort(), zufall(12)).status()).as("12 Zeichen genügen").isEqualTo(200);
    }

    @Test
    void ak3EigenesPasswortJederzeitAendernNurMitBisherigem() throws Exception {
        Konto k = neuerBenutzer(UserRole.fallmanager);
        String token = token(k);
        fehler(aendern(token, zufall(10), NEU), 400, "Das bisherige Passwort ist nicht richtig.");
        assertThat(aendern(token, k.passwort(), NEU).status()).isEqualTo(200);
        assertThat(login(k.name(), NEU).status()).isEqualTo(200);
        fehler(anfrage("POST", "/api/auth/change-password", null, Map.of()), 401, "Nicht authentifiziert.");
    }

    @Test
    void ak3FalscheBisherigePasswoerterSperrenWieBeimLogin() throws Exception {
        Konto k = neuerBenutzer(UserRole.fallmanager);
        String token = token(k);
        for (int i = 0; i < 5; i++) {
            fehler(aendern(token, zufall(10) + i, NEU), 400, "Das bisherige Passwort ist nicht richtig.");
        }
        fehler(aendern(token, k.passwort(), NEU), 401, "Ungültige Anmeldedaten.");
        fehler(login(k), 401, "Ungültige Anmeldedaten.");
    }

    @Test
    void ak4AdminVergibtNeuesStartpasswort() throws Exception {
        String admin = token(neuerBenutzer(UserRole.admin));
        Konto k = neuerBenutzer(UserRole.fallmanager);
        long id = login(k).json().get("user").get("id").asLong();

        fehler(anfrage("POST", "/api/users/" + id + "/password", admin, Map.of()), 400, "Passwort ist erforderlich.");
        fehler(anfrage("POST", "/api/users/" + id + "/password", admin, Map.of("password", zufall(5))), 400,
                "Passwort muss mindestens 6 Zeichen haben.");
        Antwort r = anfrage("POST", "/api/users/" + id + "/password", admin, Map.of("password", START));
        assertThat(r.status()).as(r.body()).isEqualTo(204);

        fehler(login(k), 401, "Ungültige Anmeldedaten.");
        Antwort a = login(k.name(), START);
        assertThat(a.json().get("user").get("mustChangePassword").asBoolean()).isTrue();
        fehler(anfrage("GET", "/api/cases", a.json().get("token").asString(), null), 403, GESPERRT);

        boolean inListe = false;
        for (var u : anfrage("GET", "/api/users", admin, null).json()) {
            if (u.get("id").asLong() == id) {
                inListe = u.get("mustChangePassword").asBoolean();
            }
        }
        assertThat(inListe).as("Übersicht zeigt das Startpasswort").isTrue();
    }

    @Test
    void ak4AdminKontenUndUnbekannteLiefern404() throws Exception {
        String admin = token(neuerBenutzer(UserRole.admin));
        Konto andererAdmin = neuerBenutzer(UserRole.admin);
        long id = login(andererAdmin).json().get("user").get("id").asLong();
        fehler(anfrage("POST", "/api/users/" + id + "/password", admin, Map.of("password", START)), 404,
                "Benutzer nicht gefunden.");
        fehler(anfrage("POST", "/api/users/999999/password", admin, Map.of("password", START)), 404,
                "Benutzer nicht gefunden.");
    }

    @Test
    void ak4NeueKontenHabenEinStartpasswort() throws Exception {
        String admin = token(neuerBenutzer(UserRole.admin));
        Antwort neu = anfrage("POST", "/api/users", admin, Map.of("username", "test.neu." + System.nanoTime(),
                "password", START));
        assertThat(neu.status()).isEqualTo(201);
        assertThat(neu.json().get("mustChangePassword").asBoolean()).isTrue();
    }
}
