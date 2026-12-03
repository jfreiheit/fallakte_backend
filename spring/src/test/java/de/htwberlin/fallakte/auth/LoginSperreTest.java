package de.htwberlin.fallakte.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

/** Sperre nach 5 Fehlversuchen in 15 Minuten, für 15 Minuten. */
class LoginSperreTest {

    /** Uhr, die der Test vorstellen kann. */
    private static final class TestUhr extends Clock {
        private Instant jetzt = Instant.parse("2026-12-03T10:00:00Z");

        void vor(Duration d) {
            jetzt = jetzt.plus(d);
        }

        @Override
        public Instant instant() {
            return jetzt;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }

    private final TestUhr uhr = new TestUhr();
    private final LoginSperre sperre = new LoginSperre(uhr);

    private void fehlversuche(String name, int anzahl) {
        for (int i = 0; i < anzahl; i++) {
            sperre.fehlversuch(name);
        }
    }

    @Test
    void vierFehlversucheSperrenNicht() {
        fehlversuche("maria.koch", 4);
        assertThat(sperre.istGesperrt("maria.koch")).isFalse();
    }

    @Test
    void derFuenfteFehlversuchSperrtFuer15Minuten() {
        fehlversuche("maria.koch", 5);
        assertThat(sperre.istGesperrt("maria.koch")).isTrue();
        assertThat(sperre.istGesperrt("stefan.berger")).as("andere Konten nicht betroffen").isFalse();
        uhr.vor(Duration.ofMinutes(15).minusSeconds(1));
        assertThat(sperre.istGesperrt("maria.koch")).isTrue();
        uhr.vor(Duration.ofSeconds(1));
        assertThat(sperre.istGesperrt("maria.koch")).as("nach 15 Minuten frei").isFalse();
    }

    @Test
    void nachAblaufDerSperreBeginntDieZaehlungNeu() {
        fehlversuche("maria.koch", 5);
        uhr.vor(Duration.ofMinutes(15));
        fehlversuche("maria.koch", 4);
        assertThat(sperre.istGesperrt("maria.koch")).isFalse();
        sperre.fehlversuch("maria.koch");
        assertThat(sperre.istGesperrt("maria.koch")).isTrue();
    }

    @Test
    void fehlversucheVerfallenNach15Minuten() {
        fehlversuche("maria.koch", 4);
        uhr.vor(Duration.ofMinutes(15));
        sperre.fehlversuch("maria.koch");
        assertThat(sperre.istGesperrt("maria.koch")).isFalse();
    }

    @Test
    void erfolgreicheAnmeldungSetztDieZaehlungZurueck() {
        fehlversuche("maria.koch", 4);
        sperre.erfolg("maria.koch");
        fehlversuche("maria.koch", 4);
        assertThat(sperre.istGesperrt("maria.koch")).isFalse();
    }

    @Test
    void auchUnbekannteNamenWerdenGesperrt() {
        fehlversuche("gibt.es.nicht", 5);
        assertThat(sperre.istGesperrt("gibt.es.nicht")).isTrue();
    }

    @Test
    void abgelaufeneEintraegeWerdenAufgeraeumt() {
        for (int i = 0; i < LoginSperre.AUFRAEUMEN_AB; i++) {
            sperre.fehlversuch("name" + i);
        }
        fehlversuche("maria.koch", 5);
        uhr.vor(Duration.ofMinutes(15));
        sperre.fehlversuch("neu");
        assertThat(sperre.istGesperrt("maria.koch")).isFalse();
    }
}
