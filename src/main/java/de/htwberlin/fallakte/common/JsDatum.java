package de.htwberlin.fallakte.common;

import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.databind.JsonNode;

/**
 * Liest ein Datum so wie JavaScript {@code new Date(wert)} im Express-Backend – für das Feld {@code datum} der
 * Termine.
 *
 * <ul>
 * <li>Reines Datum {@code 2026-12-10} → Mitternacht <b>UTC</b> (so legt es ECMAScript fest).</li>
 * <li>Datum mit Uhrzeit und Zone ({@code …T09:30:00.000Z}, {@code …T10:00+01:00}) → genau dieser Zeitpunkt.</li>
 * <li>Datum mit Uhrzeit <b>ohne</b> Zone ({@code 2026-12-10T10:00}) → Ortszeit des Servers, also deutsche Zeit.</li>
 * <li>Zahl → Millisekunden seit 1970 (UTC).</li>
 * </ul>
 * Nachkommastellen der Sekunde zählen bis auf Millisekunden. Andere Schreibweisen, die der Browser-Parser von V8
 * zusätzlich errät ({@code "Dec 10 2026"}), gelten bewusst als ungültig – das Frontend sendet ISO-Zeitstempel.
 */
public final class JsDatum {

    /** Ortszeit des bisherigen Servers für Zeitangaben ohne Zone. */
    public static final ZoneId ORTSZEIT = ZoneId.of("Europe/Berlin");

    /** Größter Betrag eines JavaScript-Datums in Millisekunden (±100 Mio. Tage). */
    private static final long MAX_MILLIS = 8_640_000_000_000_000L;

    private static final Pattern NUR_DATUM = Pattern.compile("^(\\d{4})(?:-(\\d{2})(?:-(\\d{2}))?)?$");
    private static final Pattern MIT_ZEIT = Pattern.compile(
            "^(\\d{4})-(\\d{2})-(\\d{2})[T ](\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.(\\d+))?)?(Z|[+-]\\d{2}:\\d{2})?$",
            Pattern.CASE_INSENSITIVE);

    private JsDatum() {
    }

    /**
     * Liest ein Datum so, wie JavaScript {@code new Date(wert)} es täte.
     *
     * @param n Feld aus dem Body, darf {@code null} sein
     * @return Zeitpunkt (auf Millisekunden genau) oder leer, wenn JavaScript „Invalid Date“ ergäbe bzw. die
     *         Schreibweise nicht unterstützt wird
     */
    public static Optional<Instant> lesen(JsonNode n) {
        if (n == null || n.isNull() || n.isMissingNode()) {
            return Optional.empty();
        }
        if (n.isNumber()) {
            double ms = n.asDouble();
            if (Double.isNaN(ms) || Math.abs(ms) > MAX_MILLIS) {
                return Optional.empty();
            }
            return Optional.of(Instant.ofEpochMilli((long) ms));
        }
        if (!n.isString()) {
            return Optional.empty();
        }
        String s = n.asString().trim();
        try {
            Matcher d = NUR_DATUM.matcher(s);
            if (d.matches()) {
                int monat = d.group(2) == null ? 1 : Integer.parseInt(d.group(2));
                int tag = d.group(3) == null ? 1 : Integer.parseInt(d.group(3));
                return Optional.of(LocalDate.of(Integer.parseInt(d.group(1)), monat, tag)
                        .atStartOfDay(ZoneOffset.UTC).toInstant());
            }
            Matcher z = MIT_ZEIT.matcher(s);
            if (z.matches()) {
                String bruch = z.group(7) == null ? "0" : (z.group(7) + "00").substring(0, 3);
                var lokal = LocalDateTime.of(Integer.parseInt(z.group(1)), Integer.parseInt(z.group(2)),
                        Integer.parseInt(z.group(3)), Integer.parseInt(z.group(4)), Integer.parseInt(z.group(5)),
                        z.group(6) == null ? 0 : Integer.parseInt(z.group(6)),
                        Integer.parseInt(bruch) * 1_000_000);
                String zone = z.group(8);
                Instant t = zone == null ? lokal.atZone(ORTSZEIT).toInstant()
                        : lokal.atOffset(ZoneOffset.of(zone.equalsIgnoreCase("z") ? "Z" : zone)).toInstant();
                return Optional.of(t);
            }
        } catch (DateTimeException | NumberFormatException e) {
            return Optional.empty();
        }
        return Optional.empty();
    }
}
