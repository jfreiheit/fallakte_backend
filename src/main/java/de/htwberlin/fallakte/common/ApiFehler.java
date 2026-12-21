package de.htwberlin.fallakte.common;

import org.springframework.http.HttpStatus;

/**
 * Fachlicher Fehler, der als {@code {"error": "<meldung>"}} mit dem angegebenen Status beantwortet wird.
 *
 * <p>Die Meldungen sind Teil des API-Vertrags (das Frontend zeigt sie an) und entsprechen wörtlich denen des
 * Express-Backends.
 */
public class ApiFehler extends RuntimeException {

    /** HTTP-Status der Antwort. */
    private final HttpStatus status;

    /**
     * Erzeugt einen fachlichen Fehler.
     *
     * @param status HTTP-Status der Antwort
     * @param meldung deutscher Fehlertext für den Benutzer
     */
    public ApiFehler(HttpStatus status, String meldung) {
        super(meldung);
        this.status = status;
    }

    /** {@return HTTP-Status der Antwort} */
    public HttpStatus getStatus() {
        return status;
    }
}
