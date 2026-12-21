package de.htwberlin.fallakte;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Einstiegspunkt des Backends der BEM-Fallakte.
 *
 * <p>Stellt die REST-API unter {@code /api} bereit. Die API ist vertraglich identisch mit dem
 * bisherigen Express-Backend (siehe ADR 0003), damit das Frontend unverändert weiterläuft.
 */
@SpringBootApplication
public class FallakteApplication {

    /** Wird von Spring Boot erzeugt; Einstieg ist {@link #main(String[])}. */
    public FallakteApplication() {
        // keine Initialisierung nötig
    }

    /**
     * Startet die Anwendung.
     *
     * @param args Kommandozeilenargumente, werden an Spring Boot weitergereicht
     */
    public static void main(String[] args) {
        SpringApplication.run(FallakteApplication.class, args);
    }
}
