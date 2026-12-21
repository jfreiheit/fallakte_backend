package de.htwberlin.fallakte.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Health-Check für Deployment und Überwachung.
 *
 * <p>Der Deploy-Job auf gaw ruft {@code GET /api/health} nach jedem Neustart auf und rollt bei
 * Fehlschlag automatisch zurück. Antwort und Pfad entsprechen dem Express-Backend.
 */
@RestController
@RequestMapping("/api/health")
public class HealthController {

    /** Wird von Spring erzeugt. */
    public HealthController() {
        // keine Initialisierung nötig
    }

    /**
     * Antwort des Health-Checks.
     *
     * @param status immer {@code "ok"}, solange die Anwendung Anfragen bedient
     * @param service fester Dienstname {@code "fallakte-server"}
     */
    public record HealthResponse(String status, String service) {
    }

    /**
     * Meldet, dass die Anwendung läuft.
     *
     * @return {@code {"status":"ok","service":"fallakte-server"}}
     */
    @GetMapping
    public HealthResponse health() {
        return new HealthResponse("ok", "fallakte-server");
    }
}
