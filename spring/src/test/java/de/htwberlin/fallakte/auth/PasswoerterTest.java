package de.htwberlin.fallakte.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** bcrypt-Kompatibilität zu bcryptjs (Express-Backend). */
class PasswoerterTest {

    private final Passwoerter passwoerter = new Passwoerter();

    /** Mit bcryptjs 3 erzeugt: {@code hashSync('Grüße aus dem BEM', 4)} – reiner Testwert. */
    private static final String BCRYPTJS_UMLAUTE = "$2b$04$mbINLjV9YcJDXgTtTNuAcuoqffFJpvacc2Yqa.gQ0i.ilfOefAh9.";
    /** Mit bcryptjs 3 erzeugt: {@code hashSync('x'.repeat(80), 4)} – reiner Testwert. */
    private static final String BCRYPTJS_80_ZEICHEN = "$2b$04$k24mbi8M/Td/06/BER63re7sRcvE/nJv7EwrcowSgcuyoNXxZcuk.";

    @Test
    void hashVonBcryptjsWirdErkannt() {
        assertThat(passwoerter.pruefen("Grüße aus dem BEM", BCRYPTJS_UMLAUTE)).isTrue();
        assertThat(passwoerter.pruefen("Grüsse aus dem BEM", BCRYPTJS_UMLAUTE)).isFalse();
        assertThat(passwoerter.pruefen("", BCRYPTJS_UMLAUTE)).isFalse();
    }

    @Test
    void wieBcryptjsZaehlenNurDieErsten72Bytes() {
        assertThat(passwoerter.pruefen("x".repeat(80), BCRYPTJS_80_ZEICHEN)).isTrue();
        assertThat(passwoerter.pruefen("x".repeat(72), BCRYPTJS_80_ZEICHEN)).isTrue();
        assertThat(passwoerter.pruefen("x".repeat(71), BCRYPTJS_80_ZEICHEN)).isFalse();
    }

    @Test
    void alteVersionskennung2aWirdErkannt() {
        // $2a$ und $2b$ unterscheiden sich nur bei Passwörtern über 255 Byte; ältere bcryptjs-Versionen schrieben $2a$
        assertThat(passwoerter.pruefen("Grüße aus dem BEM", "$2a$" + BCRYPTJS_UMLAUTE.substring(4))).isTrue();
    }

    @Test
    void neuerHashIst2bMitKosten12UndPasst() {
        String hash = passwoerter.hashen("ein neues Testpasswort");
        assertThat(hash).startsWith("$2b$12$").hasSize(60);
        assertThat(passwoerter.pruefen("ein neues Testpasswort", hash)).isTrue();
        assertThat(passwoerter.hashen("ein neues Testpasswort")).as("Salz ist zufällig").isNotEqualTo(hash);
    }

    @Test
    void unbekanntesKontoUndKaputterHashSindNieGueltig() {
        assertThat(passwoerter.pruefen("egal", null)).isFalse();
        assertThat(passwoerter.pruefen("egal", "kein-bcrypt-hash")).isFalse();
    }
}
