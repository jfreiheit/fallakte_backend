package de.htwberlin.fallakte.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Wandelt alle Fehler in den einheitlichen Body {@code {"error": "…"}} um (siehe {@link Fehler}).
 *
 * <p>Abweichung vom Express-Backend, bewusst: Unlesbares JSON und falsche Typen in der URL ergeben 400 statt 500.
 */
@RestControllerAdvice
public class FehlerBehandlung {

    private static final Logger LOG = LoggerFactory.getLogger(FehlerBehandlung.class);

    /**
     * @param e fachlicher Fehler
     * @return Status und Meldung aus dem Fehler
     */
    @ExceptionHandler(ApiFehler.class)
    public ResponseEntity<Fehler> apiFehler(ApiFehler e) {
        return antwort(e.getStatus(), e.getMessage());
    }

    /**
     * Unbekannter Pfad oder nicht unterstützte Methode – Express antwortet in beiden Fällen mit 404.
     *
     * @param e Ausnahme von Spring MVC
     * @return 404 „Endpunkt nicht gefunden.“
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class,
            HttpRequestMethodNotSupportedException.class})
    public ResponseEntity<Fehler> nichtGefunden(Exception e) {
        return antwort(HttpStatus.NOT_FOUND, Fehler.ENDPUNKT_NICHT_GEFUNDEN);
    }

    /**
     * @param e Body nicht lesbar, falscher Content-Type oder falscher Typ eines URL-Parameters
     * @return 400 „Ungültige Anfrage.“
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Fehler> ungueltig(Exception e) {
        return antwort(HttpStatus.BAD_REQUEST, Fehler.UNGUELTIGE_ANFRAGE);
    }

    /**
     * Alles Unerwartete: Einzelheiten nur ins Log, nie an den Aufrufer.
     *
     * @param e Ausnahme
     * @return 500 „Interner Serverfehler.“
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Fehler> unerwartet(Exception e) {
        LOG.error("Unerwarteter Fehler", e);
        return antwort(HttpStatus.INTERNAL_SERVER_ERROR, Fehler.INTERNER_FEHLER);
    }

    private static ResponseEntity<Fehler> antwort(HttpStatus status, String meldung) {
        return ResponseEntity.status(status).body(new Fehler(meldung));
    }
}
