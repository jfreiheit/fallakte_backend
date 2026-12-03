package de.htwberlin.fallakte.auth;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.TestcontainersConfiguration;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Anmeldung, Token-Prüfung, Rollen und Sperre über echtes HTTP gegen PostgreSQL.
 *
 * <p>Das Verhalten, das auch Express hat, prüfen zusätzlich die Vertragstests ({@code vertrag/}); hier geht es um
 * das Zusammenspiel der Teile und um die Sperre, die es nur im Spring-Backend gibt.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class AuthIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Autowired
    private Environment env;
    @Autowired
    private UserRepository users;
    @Autowired
    private Passwoerter passwoerter;

    private record Antwort(int status, JsonNode json) {
    }

    /** Legt einen Benutzer mit eindeutigem Namen und zufälligem Passwort an; gibt {name, passwort} zurück. */
    private String[] neuerBenutzer(UserRole rolle) {
        String name = "test." + UUID.randomUUID().toString().substring(0, 8);
        String geheim = UUID.randomUUID().toString();
        users.save(new User(name, passwoerter.hashen(geheim), rolle));
        return new String[] {name, geheim};
    }

    private Antwort anfrage(String methode, String pfad, String token, Object body) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://localhost:" + env.getRequiredProperty("local.server.port") + pfad));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            b.header("Content-Type", "application/json")
                    .method(methode, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } else {
            b.method(methode, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString());
        assertThat(r.headers().firstValue("Content-Type")).as("JSON-Antwort").hasValueSatisfying(
                ct -> assertThat(ct).startsWith("application/json"));
        return new Antwort(r.statusCode(), JSON.readTree(r.body()));
    }

    private Antwort login(String name, String geheim) throws Exception {
        return anfrage("POST", "/api/auth/login", null, Map.of("username", name, "password", geheim));
    }

    private static void fehler(Antwort a, int status, String meldung) {
        assertThat(a.status()).isEqualTo(status);
        assertThat(a.json()).isEqualTo(JSON.createObjectNode().put("error", meldung));
    }

    @Test
    void anmeldenUndMeAbrufen() throws Exception {
        String[] b = neuerBenutzer(UserRole.fallmanager);
        Antwort a = login(b[0], b[1]);
        assertThat(a.status()).isEqualTo(200);
        assertThat(a.json().get("user").get("username").asString()).isEqualTo(b[0]);
        assertThat(a.json().get("user").get("role").asString()).isEqualTo("fallmanager");

        Antwort me = anfrage("GET", "/api/auth/me", a.json().get("token").asString(), null);
        assertThat(me.status()).isEqualTo(200);
        assertThat(me.json().propertyNames()).containsExactly("sub", "username", "role", "iat", "exp");
        assertThat(me.json().get("sub").asLong()).isEqualTo(a.json().get("user").get("id").asLong());
    }

    @Test
    void fehlendeOderFalscheAngaben() throws Exception {
        String[] b = neuerBenutzer(UserRole.fallmanager);
        fehler(anfrage("POST", "/api/auth/login", null, Map.of("username", b[0])), 400,
                "Benutzername und Passwort sind erforderlich.");
        fehler(anfrage("POST", "/api/auth/login", null, Map.of("username", b[0], "password", false)), 400,
                "Benutzername und Passwort sind erforderlich.");
        fehler(login(b[0], "falsch"), 401, "Ungültige Anmeldedaten.");
        fehler(anfrage("POST", "/api/auth/login", null, Map.of("username", 42, "password", "x")), 401,
                "Ungültige Anmeldedaten.");
    }

    @Test
    void nachFuenfFehlversuchenIstAuchDasRichtigePasswortGesperrt() throws Exception {
        String[] gesperrt = neuerBenutzer(UserRole.fallmanager);
        String[] anderer = neuerBenutzer(UserRole.fallmanager);
        for (int i = 0; i < 5; i++) {
            fehler(login(gesperrt[0], "falsch-" + i), 401, "Ungültige Anmeldedaten.");
        }
        fehler(login(gesperrt[0], gesperrt[1]), 401, "Ungültige Anmeldedaten.");
        assertThat(login(anderer[0], anderer[1]).status()).as("andere Konten nicht betroffen").isEqualTo(200);
    }

    @Test
    void erfolgreicheAnmeldungSetztFehlversucheZurueck() throws Exception {
        String[] b = neuerBenutzer(UserRole.fallmanager);
        for (int i = 0; i < 4; i++) {
            login(b[0], "falsch-" + i);
        }
        assertThat(login(b[0], b[1]).status()).isEqualTo(200);
        for (int i = 0; i < 4; i++) {
            login(b[0], "falsch-" + i);
        }
        assertThat(login(b[0], b[1]).status()).isEqualTo(200);
    }

    @Test
    void rollenWerdenVorDemPfadGeprueft() throws Exception {
        String[] admin = neuerBenutzer(UserRole.admin);
        String[] fm = neuerBenutzer(UserRole.fallmanager);
        String adminToken = login(admin[0], admin[1]).json().get("token").asString();
        String fmToken = login(fm[0], fm[1]).json().get("token").asString();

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
        var req = HttpRequest.newBuilder(URI.create("http://localhost:" + env.getRequiredProperty("local.server.port")
                        + "/api/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{kaputt"))
                .build();
        HttpResponse<String> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(r.body()).isEqualTo("{\"error\":\"Ungültige Anfrage.\"}");
    }
}
