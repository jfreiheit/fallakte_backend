package de.htwberlin.fallakte.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRole;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.json.JsonMapper;

/** Ausstellen und Prüfen von Tokens – Format wie bei jsonwebtoken (Express). */
class TokenDienstTest {

    private static final String SECRET = UUID.randomUUID() + "" + UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-12-03T10:00:00Z");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static TokenDienst dienst(Instant jetzt) {
        return new TokenDienst(SECRET, Clock.fixed(jetzt, ZoneOffset.UTC));
    }

    private static User benutzer(int id, UserRole rolle) {
        User u = new User("maria.koch", "-", rolle);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    /** Signiert beliebigen Inhalt so, wie es jsonwebtoken tun würde. */
    private static String signiere(String alg, String macAlg, Map<String, Object> inhalt, String secret) throws Exception {
        var enc = Base64.getUrlEncoder().withoutPadding();
        String kopf = enc.encodeToString(("{\"alg\":\"" + alg + "\",\"typ\":\"JWT\"}").getBytes(StandardCharsets.UTF_8));
        String rumpf = enc.encodeToString(JSON.writeValueAsBytes(inhalt));
        Mac mac = Mac.getInstance(macAlg);
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), macAlg));
        return kopf + "." + rumpf + "." + enc.encodeToString(mac.doFinal((kopf + "." + rumpf).getBytes(StandardCharsets.US_ASCII)));
    }

    private static Map<String, Object> inhalt(long iat, long exp) {
        return Map.of("sub", 7, "username", "maria.koch", "role", "fallmanager", "iat", iat, "exp", exp);
    }

    @Test
    void ohneOderMitZuKurzemSecretStartetDieAnwendungNicht() {
        assertThatThrownBy(() -> new TokenDienst("", Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_SECRET");
        assertThatThrownBy(() -> new TokenDienst("x".repeat(31), Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("32");
        new TokenDienst("x".repeat(32), Clock.systemUTC());
    }

    @Test
    void tokenHatDasFormatVonJsonwebtoken() {
        String token = dienst(T0).ausstellen(benutzer(7, UserRole.fallmanager));
        String[] teile = token.split("\\.");
        var kopf = JSON.readTree(Base64.getUrlDecoder().decode(teile[0]));
        var rumpf = JSON.readTree(Base64.getUrlDecoder().decode(teile[1]));
        assertThat(kopf.get("alg").asString()).isEqualTo("HS256");
        assertThat(kopf.get("typ").asString()).isEqualTo("JWT");
        assertThat(rumpf.get("sub").isIntegralNumber()).as("sub ist eine Zahl").isTrue();
        assertThat(rumpf.get("sub").asLong()).isEqualTo(7);
        assertThat(rumpf.get("username").asString()).isEqualTo("maria.koch");
        assertThat(rumpf.get("role").asString()).isEqualTo("fallmanager");
        assertThat(rumpf.get("iat").asLong()).isEqualTo(T0.getEpochSecond());
        assertThat(rumpf.get("exp").asLong()).isEqualTo(T0.getEpochSecond() + 8 * 3600);
    }

    @Test
    void eigenesTokenIstGueltigBisKurzVorAblauf() {
        String token = dienst(T0).ausstellen(benutzer(7, UserRole.admin));
        assertThat(dienst(T0.plusSeconds(8 * 3600 - 1)).pruefen(token)).hasValueSatisfying(t -> {
            assertThat(t.sub()).isEqualTo(7);
            assertThat(t.role()).isEqualTo(UserRole.admin);
            assertThat(t.exp() - t.iat()).isEqualTo(8 * 3600);
        });
        assertThat(dienst(T0.plusSeconds(8 * 3600)).pruefen(token)).as("genau beim Ablauf ungültig").isEmpty();
    }

    @Test
    void tokenVomExpressBackendWirdAkzeptiert() throws Exception {
        long iat = T0.getEpochSecond();
        assertThat(dienst(T0).pruefen(signiere("HS256", "HmacSHA256", inhalt(iat, iat + 28800), SECRET)))
                .hasValue(new TokenInhalt(7, "maria.koch", UserRole.fallmanager, iat, iat + 28800, false));
    }

    @Test
    void ungueltigeTokensWerdenAbgelehnt() throws Exception {
        long iat = T0.getEpochSecond();
        TokenDienst d = dienst(T0);
        String ok = d.ausstellen(benutzer(7, UserRole.fallmanager));

        assertThat(d.pruefen("kein.gueltiges.token")).as("kein JWT").isEmpty();
        assertThat(d.pruefen("")).isEmpty();
        assertThat(d.pruefen(ok.substring(0, ok.length() - 2) + "AA")).as("Signatur verändert").isEmpty();
        assertThat(d.pruefen(signiere("HS256", "HmacSHA256", inhalt(iat, iat + 60), "y".repeat(40))))
                .as("anderer Schlüssel").isEmpty();
        assertThat(d.pruefen(signiere("HS512", "HmacSHA512", inhalt(iat, iat + 60), SECRET)))
                .as("nur HS256").isEmpty();
        String ohneSignatur = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\"}".getBytes())
                + "." + ok.split("\\.")[1] + ".";
        assertThat(d.pruefen(ohneSignatur)).as("alg none").isEmpty();
        assertThat(d.pruefen(signiere("HS256", "HmacSHA256",
                Map.of("sub", 7, "username", "maria.koch", "role", "fallmanager", "iat", iat), SECRET)))
                .as("ohne exp").isEmpty();
        assertThat(d.pruefen(signiere("HS256", "HmacSHA256",
                Map.of("sub", 7, "username", "maria.koch", "role", "chef", "iat", iat, "exp", iat + 60), SECRET)))
                .as("unbekannte Rolle").isEmpty();
        assertThat(d.pruefen(signiere("HS256", "HmacSHA256",
                Map.of("sub", "7", "username", "maria.koch", "role", "admin", "iat", iat, "exp", iat + 60), SECRET)))
                .as("sub als Text").isEmpty();
        assertThat(d.pruefen(signiere("HS256", "HmacSHA256",
                Map.of("sub", 7, "username", "maria.koch", "role", "admin", "iat", iat, "exp", iat + 60,
                        "nbf", iat + 30), SECRET)))
                .as("noch nicht gültig (nbf)").isEmpty();
    }
}
