package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** POST /api/auth/login und GET /api/auth/me. */
@Vertragstest
class AuthVertragTest {

    @Test
    void anmeldungLiefertTokenUndBenutzer() {
        var n = anmelden("maria.koch", passwort("maria.koch"));
        assertThat(schluessel(n)).isEqualTo(felder("token", "user"));
        assertThat(schluessel(n.get("user"))).isEqualTo(felder("id", "username", "role", PFLICHTWECHSEL));
        assertThat(n.get("user").get(PFLICHTWECHSEL).asBoolean()).as("Demo-Konten: schon geändert").isFalse();
        assertThat(n.get("user").get("id").isIntegralNumber()).isTrue();
        assertThat(n.get("user").get("username").asString()).isEqualTo("maria.koch");
        assertThat(n.get("user").get("role").asString()).isEqualTo("fallmanager");

        String[] teile = n.get("token").asString().split("\\.");
        assertThat(teile).hasSize(3);
        var kopf = JSON.readTree(new String(Base64.getUrlDecoder().decode(teile[0]), StandardCharsets.UTF_8));
        assertThat(kopf.get("alg").asString()).isEqualTo("HS256");
        var inhalt = JSON.readTree(new String(Base64.getUrlDecoder().decode(teile[1]), StandardCharsets.UTF_8));
        assertThat(schluessel(inhalt)).isEqualTo(felder("sub", "username", "role", PFLICHTWECHSEL, "iat", "exp"));
        assertThat(inhalt.get("sub").asLong()).isEqualTo(n.get("user").get("id").asLong());
        assertThat(inhalt.get("exp").asLong() - inhalt.get("iat").asLong()).as("Gültigkeit 8 h").isEqualTo(8 * 3600);
    }

    @Test
    void adminKannSichAnmelden() {
        assertThat(anmelden("admin", passwort("admin")).get("user").get("role").asString()).isEqualTo("admin");
    }

    @Test
    void fehlendeAngabenLiefern400() {
        String m = "Benutzername und Passwort sind erforderlich.";
        post("/api/auth/login", null, Map.of()).fehler(400, m);
        post("/api/auth/login", null, Map.of("username", "maria.koch")).fehler(400, m);
        post("/api/auth/login", null, Map.of("password", zufallsPasswort(12))).fehler(400, m);
        post("/api/auth/login", null, Map.of("username", "", "password", "")).fehler(400, m);
    }

    @Test
    void unbekannterBenutzerUndFalschesPasswortSindNichtUnterscheidbar() {
        // Je Konto höchstens ein Fehlversuch – das Spring-Backend sperrt nach 5 Fehlversuchen (AK6).
        post("/api/auth/login", null, Map.of("username", "gibt.es.nicht", "password", zufallsPasswort(16)))
                .fehler(401, "Ungültige Anmeldedaten.");
        post("/api/auth/login", null, Map.of("username", "stefan.berger", "password", zufallsPasswort(16)))
                .fehler(401, "Ungültige Anmeldedaten.");
    }

    @Test
    void meLiefertTokenInhalt() {
        String token = token("stefan.berger");
        var n = get("/api/auth/me", token).ok(200);
        assertThat(schluessel(n)).isEqualTo(felder("sub", "username", "role", "iat", "exp", PFLICHTWECHSEL));
        assertThat(n.get("sub").isIntegralNumber()).isTrue();
        assertThat(n.get("username").asString()).isEqualTo("stefan.berger");
        assertThat(n.get("role").asString()).isEqualTo("fallmanager");
    }
}
