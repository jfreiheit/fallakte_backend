package de.htwberlin.fallakte;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.auth.Passwoerter;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Basis für Integrationstests über echtes HTTP gegen PostgreSQL im Container.
 *
 * <p>Alle Unterklassen teilen sich einen Spring-Kontext und eine Datenbank. Jeder Test legt deshalb eigene
 * Benutzer mit eindeutigen Namen an ({@link #neuerBenutzer}).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
public abstract class HttpTestBasis {

    protected static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    @Autowired
    private Environment env;
    @Autowired
    protected UserRepository users;
    @Autowired
    protected Passwoerter passwoerter;

    /** Antwort mit Status und Body. */
    protected record Antwort(int status, String body) {

        public JsonNode json() {
            return JSON.readTree(body);
        }
    }

    /** Testkonto: Anmeldename und zufälliges Passwort. */
    protected record Konto(String name, String passwort) {
    }

    /** Konto, dessen Passwort bereits geändert wurde – für alle Tests, die nicht den Passwortwechsel prüfen. */
    protected Konto neuerBenutzer(UserRole rolle) {
        return neuerBenutzer(rolle, false);
    }

    /** Konto mit Startpasswort: darf erst nach {@code change-password} mehr als {@code /api/auth/…} (ADR 0009). */
    protected Konto neuerBenutzerMitStartpasswort(UserRole rolle) {
        return neuerBenutzer(rolle, true);
    }

    private Konto neuerBenutzer(UserRole rolle, boolean startpasswort) {
        String name = "test." + UUID.randomUUID().toString().substring(0, 8);
        String geheim = UUID.randomUUID().toString();
        User u = new User(name, passwoerter.hashen(geheim), rolle);
        u.setMustChangePassword(startpasswort);
        users.save(u);
        return new Konto(name, geheim);
    }

    /** @return {@code http://localhost:<port>} des laufenden Testservers */
    protected String basisUrl() {
        return "http://localhost:" + env.getRequiredProperty("local.server.port");
    }

    protected Antwort anfrage(String methode, String pfad, String token, Object body) throws Exception {
        var b = HttpRequest.newBuilder(URI.create(basisUrl() + pfad));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (body instanceof String roh) {
            b.header("Content-Type", "application/json").method(methode, HttpRequest.BodyPublishers.ofString(roh));
        } else if (body != null) {
            b.header("Content-Type", "application/json")
                    .method(methode, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } else {
            b.method(methode, HttpRequest.BodyPublishers.noBody());
        }
        HttpResponse<String> r = CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString());
        if (!r.body().isEmpty()) {
            assertThat(r.headers().firstValue("Content-Type")).as("JSON-Antwort").hasValueSatisfying(
                    ct -> assertThat(ct).startsWith("application/json"));
        }
        return new Antwort(r.statusCode(), r.body());
    }

    protected Antwort login(Konto k) throws Exception {
        return login(k.name(), k.passwort());
    }

    protected Antwort login(String name, String geheim) throws Exception {
        return anfrage("POST", "/api/auth/login", null, Map.of("username", name, "password", geheim));
    }

    protected String token(Konto k) throws Exception {
        Antwort a = login(k);
        assertThat(a.status()).as(a.body()).isEqualTo(200);
        return a.json().get("token").asString();
    }

    protected static void fehler(Antwort a, int status, String meldung) {
        assertThat(a.status()).as(a.body()).isEqualTo(status);
        assertThat(a.json()).isEqualTo(JSON.createObjectNode().put("error", meldung));
    }
}
