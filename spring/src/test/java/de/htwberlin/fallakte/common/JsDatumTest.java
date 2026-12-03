package de.htwberlin.fallakte.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Datum lesen wie JavaScript {@code new Date(wert)}. Erwartete Werte mit Node.js geprüft
 * ({@code new Date(x).toISOString()}, Server-Zeitzone Europe/Berlin).
 */
class JsDatumTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private static Instant lesen(String json) {
        return JsDatum.lesen(JSON.readTree(json)).orElse(null);
    }

    private static Instant utc(String iso) {
        return Instant.parse(iso);
    }

    @Test
    void isoZeitstempelMitZone() {
        assertThat(lesen("\"2026-12-10T09:30:00.000Z\"")).isEqualTo(utc("2026-12-10T09:30:00Z"));
        assertThat(lesen("\"2026-12-10T10:00:00+01:00\"")).isEqualTo(utc("2026-12-10T09:00:00Z"));
        assertThat(lesen("\"2026-12-10T10:00Z\"")).isEqualTo(utc("2026-12-10T10:00:00Z"));
    }

    @Test
    void nachkommastellenBisMillisekunden() {
        assertThat(lesen("\"2026-12-10T10:00:00.5Z\"")).isEqualTo(utc("2026-12-10T10:00:00.500Z"));
        assertThat(lesen("\"2026-12-10T10:00:00.123456Z\"")).isEqualTo(utc("2026-12-10T10:00:00.123Z"));
    }

    @Test
    void reinesDatumIstMitternachtUtc() {
        assertThat(lesen("\"2026-12-10\"")).isEqualTo(utc("2026-12-10T00:00:00Z"));
        assertThat(lesen("\"2026-12\"")).isEqualTo(utc("2026-12-01T00:00:00Z"));
        assertThat(lesen("\"2026\"")).isEqualTo(utc("2026-01-01T00:00:00Z"));
    }

    @Test
    void uhrzeitOhneZoneIstDeutscheZeit() {
        assertThat(lesen("\"2026-12-10T10:00\"")).as("Winterzeit").isEqualTo(utc("2026-12-10T09:00:00Z"));
        assertThat(lesen("\"2026-07-10T10:00:00\"")).as("Sommerzeit").isEqualTo(utc("2026-07-10T08:00:00Z"));
    }

    @Test
    void zahlSindMillisekunden() {
        assertThat(lesen("1765359000000")).isEqualTo(Instant.ofEpochMilli(1765359000000L));
        assertThat(lesen("1.9")).isEqualTo(Instant.ofEpochMilli(1));
    }

    @Test
    void leerzeichenStattT() {
        assertThat(lesen("\"2026-12-10 10:00\"")).isEqualTo(utc("2026-12-10T09:00:00Z"));
    }

    @Test
    void ungueltigWieInJavaScript() {
        for (String s : new String[] {"\"\"", "\"kein Datum\"", "\"2026-13-01\"", "\"2026-12-10T25:00\"", "{}",
                "[]", "1e300"}) {
            JsonNode n = JSON.readTree(s);
            assertThat(JsDatum.lesen(n)).as(s).isEmpty();
        }
        assertThat(JsDatum.lesen(null)).isEmpty();
    }

    /**
     * Bewusst strenger als JavaScript: {@code new Date("2026-02-30")} ergibt still den 2. März,
     * {@code new Date(null)} und {@code new Date(true)} den 1.1.1970 – hier jeweils ungültig (400).
     */
    @Test
    void strengerAlsJavaScript() {
        for (String s : new String[] {"\"2026-02-30\"", "null", "true"}) {
            assertThat(JsDatum.lesen(JSON.readTree(s))).as(s).isEmpty();
        }
    }
}
