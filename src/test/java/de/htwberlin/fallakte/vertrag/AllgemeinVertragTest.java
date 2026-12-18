package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Health-Check, unbekannte Pfade und Token-Prüfung. */
@Vertragstest
class AllgemeinVertragTest {

    @Test
    void healthLiefertOk() {
        var r = get("/api/health", null);
        assertThat(r.status()).isEqualTo(200);
        assertThat(r.json()).isEqualTo(JSON.readTree("{\"status\":\"ok\",\"service\":\"fallakte-server\"}"));
    }

    @Test
    void unbekannterApiPfadLiefert404() {
        get("/api/gibt-es-nicht", null).fehler(404, "Endpunkt nicht gefunden.");
    }

    @Test
    void ohneTokenLiefert401() {
        get("/api/cases", null).fehler(401, "Nicht authentifiziert.");
        get("/api/users", null).fehler(401, "Nicht authentifiziert.");
        get("/api/auth/me", null).fehler(401, "Nicht authentifiziert.");
        get("/api/cases/1/documents", null).fehler(401, "Nicht authentifiziert.");
    }

    @Test
    void falschesSchemaImHeaderLiefert401() {
        var r = send("GET", "/api/cases", null, null);
        assertThat(r.status()).isEqualTo(401);
        get("/api/cases", "").fehler(401, "Nicht authentifiziert.");
    }

    @Test
    void kaputtesTokenLiefert401() {
        get("/api/cases", "kein.gueltiges.token").fehler(401, "Ungültiges oder abgelaufenes Token.");
    }

    @Test
    void abgelaufenesTokenLiefert401() {
        long jetzt = Instant.now().getEpochSecond();
        String abgelaufen = signiere(Map.of("sub", 2, "username", "maria.koch", "role", "fallmanager",
                "iat", jetzt - 7200, "exp", jetzt - 3600));
        get("/api/cases", abgelaufen).fehler(401, "Ungültiges oder abgelaufenes Token.");
    }

    @Test
    void tokenMitFalscherSignaturLiefert401() {
        String token = token("maria.koch");
        String manipuliert = token.substring(0, token.lastIndexOf('.') + 1) + "AAAA" + token.substring(token.lastIndexOf('.') + 5);
        get("/api/cases", manipuliert).fehler(401, "Ungültiges oder abgelaufenes Token.");
    }
}
