package de.htwberlin.fallakte.auth;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Anmeldung, Token-Prüfung, Rollen und Sperre über echtes HTTP gegen PostgreSQL.
 *
 * <p>Das Verhalten, das auch Express hat, prüfen zusätzlich die Vertragstests ({@code vertrag/}); hier geht es um
 * das Zusammenspiel der Teile und um die Sperre, die es nur im Spring-Backend gibt.
 */
class AuthIntegrationTest extends HttpTestBasis {

    @Test
    void anmeldenUndMeAbrufen() throws Exception {
        Konto k = neuerBenutzer(UserRole.fallmanager);
        Antwort a = login(k);
        assertThat(a.status()).isEqualTo(200);
        assertThat(a.json().get("user").get("username").asString()).isEqualTo(k.name());
        assertThat(a.json().get("user").get("role").asString()).isEqualTo("fallmanager");

        Antwort me = anfrage("GET", "/api/auth/me", a.json().get("token").asString(), null);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.json().propertyNames()).containsExactly("sub", "username", "role", "iat", "exp",
                "mustChangePassword");
        assertThat(me.json().get("mustChangePassword").asBoolean()).isFalse();
        assertThat(me.json().get("sub").asLong()).isEqualTo(a.json().get("user").get("id").asLong());
    }

    @Test
    void fehlendeOderFalscheAngaben() throws Exception {
        Konto k = neuerBenutzer(UserRole.fallmanager);
        fehler(anfrage("POST", "/api/auth/login", null, Map.of("username", k.name())), 400,
                "Benutzername und Passwort sind erforderlich.");
        fehler(anfrage("POST", "/api/auth/login", null, Map.of("username", k.name(), "password", false)), 400,
                "Benutzername und Passwort sind erforderlich.");
        fehler(login(k.name(), "falsch"), 401, "Ungültige Anmeldedaten.");
        fehler(anfrage("POST", "/api/auth/login", null, Map.of("username", 42, "password", "x")), 401,
                "Ungültige Anmeldedaten.");
    }

    @Test
    void nachFuenfFehlversuchenIstAuchDasRichtigePasswortGesperrt() throws Exception {
        Konto gesperrt = neuerBenutzer(UserRole.fallmanager);
        Konto anderer = neuerBenutzer(UserRole.fallmanager);
        for (int i = 0; i < 5; i++) {
            fehler(login(gesperrt.name(), "falsch-" + i), 401, "Ungültige Anmeldedaten.");
        }
        fehler(login(gesperrt), 401, "Ungültige Anmeldedaten.");
        assertThat(login(anderer).status()).as("andere Konten nicht betroffen").isEqualTo(200);
    }

    @Test
    void erfolgreicheAnmeldungSetztFehlversucheZurueck() throws Exception {
        Konto k = neuerBenutzer(UserRole.fallmanager);
        for (int i = 0; i < 4; i++) {
            login(k.name(), "falsch-" + i);
        }
        assertThat(login(k).status()).isEqualTo(200);
        for (int i = 0; i < 4; i++) {
            login(k.name(), "falsch-" + i);
        }
        assertThat(login(k).status()).isEqualTo(200);
    }

    @Test
    void rollenWerdenVorDemPfadGeprueft() throws Exception {
        String adminToken = token(neuerBenutzer(UserRole.admin));
        String fmToken = token(neuerBenutzer(UserRole.fallmanager));

        fehler(anfrage("GET", "/api/cases", adminToken, null), 403, "Keine Berechtigung.");
        fehler(anfrage("GET", "/api/cases/1/documents", adminToken, null), 403, "Keine Berechtigung.");
        fehler(anfrage("GET", "/api/users", fmToken, null), 403, "Keine Berechtigung.");
        fehler(anfrage("GET", "/api/Users", fmToken, null), 403, "Keine Berechtigung.");
        assertThat(anfrage("GET", "/api/auth/me", adminToken, null).status()).isEqualTo(200);
    }

    @Test
    void ohneOderMitKaputtemToken() throws Exception {
        fehler(anfrage("GET", "/api/auth/me", null, null), 401, "Nicht authentifiziert.");
        fehler(anfrage("GET", "/api/cases", null, null), 401, "Nicht authentifiziert.");
        fehler(anfrage("GET", "/api/cases", "kein.gueltiges.token", null), 401, "Ungültiges oder abgelaufenes Token.");
    }

    @Test
    void unbekannterPfadUndFalscheMethodeLiefern404() throws Exception {
        fehler(anfrage("GET", "/api/gibt-es-nicht", null, null), 404, "Endpunkt nicht gefunden.");
        fehler(anfrage("DELETE", "/api/auth/login", null, null), 404, "Endpunkt nicht gefunden.");
    }

    @Test
    void kaputtesJsonLiefert400() throws Exception {
        fehler(anfrage("POST", "/api/auth/login", null, "{kaputt"), 400, "Ungültige Anfrage.");
    }
}
