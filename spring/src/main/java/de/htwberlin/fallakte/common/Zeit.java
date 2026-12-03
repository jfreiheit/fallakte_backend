package de.htwberlin.fallakte.common;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Zeitstempel in der Genauigkeit der Datenbank ({@code TIMESTAMP(3)}, Millisekunden). */
public final class Zeit {

    private Zeit() {
    }

    /**
     * Aktueller Zeitpunkt, auf Millisekunden gekürzt – damit Antwort und gespeicherter Wert übereinstimmen.
     *
     * @return jetzt, in Millisekunden-Genauigkeit
     */
    public static Instant jetzt() {
        return Instant.now().truncatedTo(ChronoUnit.MILLIS);
    }
}
