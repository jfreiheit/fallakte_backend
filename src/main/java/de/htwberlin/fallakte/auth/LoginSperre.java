package de.htwberlin.fallakte.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Sperrt einen Anmeldenamen nach {@value #MAX_FEHLVERSUCHE} Fehlversuchen innerhalb von 15 Minuten für 15 Minuten
 * (ADR 0005).
 *
 * <p>Der Zustand liegt nur im Arbeitsspeicher; ein Neustart hebt alle Sperren auf. Gezählt wird je eingegebenem
 * Anmeldenamen – auch für unbekannte Namen, damit sich vorhandene und nicht vorhandene Konten nicht unterscheiden
 * lassen. Während der Sperre wird das Passwort nicht geprüft; die Antwort ist dieselbe wie bei falschen
 * Anmeldedaten. Anmeldenamen werden <b>nicht</b> geloggt: Wer versehentlich sein Passwort ins Namensfeld tippt,
 * soll es nicht im Log wiederfinden.
 */
@Component
public class LoginSperre {

    /** Ab so vielen Fehlversuchen im {@link #ZEITRAUM} wird gesperrt. */
    public static final int MAX_FEHLVERSUCHE = 5;
    /** Beobachtungszeitraum und Dauer der Sperre. */
    public static final Duration ZEITRAUM = Duration.ofMinutes(15);
    /** Ab dieser Größe werden abgelaufene Einträge entfernt (Schutz vor Speicherwachstum). */
    static final int AUFRAEUMEN_AB = 10_000;

    private static final Logger LOG = LoggerFactory.getLogger(LoginSperre.class);

    private record Zustand(int fehlversuche, Instant ersterFehlversuch, Instant gesperrtBis) {

        boolean gesperrt(Instant jetzt) {
            return gesperrtBis != null && jetzt.isBefore(gesperrtBis);
        }

        boolean abgelaufen(Instant jetzt) {
            return gesperrtBis != null ? !jetzt.isBefore(gesperrtBis)
                    : !jetzt.isBefore(ersterFehlversuch.plus(ZEITRAUM));
        }
    }

    private final ConcurrentHashMap<String, Zustand> zustaende = new ConcurrentHashMap<>();
    private final Clock clock;

    /**
     * Erzeugt die Sperre mit der Uhr der Anwendung (in Tests austauschbar).
     *
     * @param clock Uhr
     */
    public LoginSperre(Clock clock) {
        this.clock = clock;
    }

    /**
     * Prüft, ob ein Anmeldename gerade gesperrt ist.
     *
     * @param anmeldename eingegebener Anmeldename
     * @return {@code true}, solange der Name gesperrt ist
     */
    public boolean istGesperrt(String anmeldename) {
        Zustand z = zustaende.get(anmeldename);
        return z != null && z.gesperrt(clock.instant());
    }

    /**
     * Zählt einen Fehlversuch; beim {@value #MAX_FEHLVERSUCHE}. beginnt die Sperre.
     *
     * @param anmeldename eingegebener Anmeldename
     */
    public void fehlversuch(String anmeldename) {
        Instant jetzt = clock.instant();
        if (zustaende.size() >= AUFRAEUMEN_AB) {
            zustaende.values().removeIf(z -> z.abgelaufen(jetzt));
        }
        zustaende.compute(anmeldename, (name, z) -> {
            if (z == null || z.abgelaufen(jetzt)) {
                z = new Zustand(0, jetzt, null);
            }
            int anzahl = z.fehlversuche() + 1;
            if (anzahl >= MAX_FEHLVERSUCHE) {
                LOG.warn("Anmeldung nach {} Fehlversuchen für {} Minuten gesperrt", anzahl, ZEITRAUM.toMinutes());
                return new Zustand(anzahl, z.ersterFehlversuch(), jetzt.plus(ZEITRAUM));
            }
            return new Zustand(anzahl, z.ersterFehlversuch(), null);
        });
    }

    /**
     * Erfolgreiche Anmeldung: bisherige Fehlversuche verfallen.
     *
     * @param anmeldename Anmeldename
     */
    public void erfolg(String anmeldename) {
        zustaende.remove(anmeldename);
    }
}
