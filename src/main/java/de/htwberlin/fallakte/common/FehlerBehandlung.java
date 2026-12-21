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
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Wandelt alle Fehler in den einheitlichen Body {@code {"error": "…"}} um (siehe {@link Fehler}).
 *
 * <p>Abweichung vom Express-Backend, bewusst: Unlesbares JSON und falsche Typen in der URL ergeben 400 statt 500.
 */
@RestControllerAdvice
public class FehlerBehandlung {

    /** Wird von Spring erzeugt. */
    public FehlerBehandlung() {
        // keine Initialisierung nötig
    }

    private static final Logger LOG = LoggerFactory.getLogger(FehlerBehandlung.class);

    /**
     * Wandelt einen fachlichen Fehler in die Antwort {@code {"error": …}} um.
     *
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
     * Beantwortet unlesbare oder falsch typisierte Bodies mit 400.
     *
     * @param e Body nicht lesbar, falscher Content-Type oder falscher Typ eines URL-Parameters
     * @return 400 „Ungültige Anfrage.“
     */
    @ExceptionHandler({HttpMessageNotReadableException.class, HttpMediaTypeNotSupportedException.class,
            MethodArgumentTypeMismatchException.class})
    public ResponseEntity<Fehler> ungueltig(Exception e) {
        return antwort(HttpStatus.BAD_REQUEST, Fehler.UNGUELTIGE_ANFRAGE);
    }

    /**
     * Datei-Upload über der Grenze (unter 20 MiB, siehe {@code spring.servlet.multipart.max-file-size}).
     *
     * @param e Ausnahme beim Lesen des Uploads
     * @return 400 „Datei ist zu groß (max. 20 MB).“
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Fehler> zuGross(MaxUploadSizeExceededException e) {
        return antwort(HttpStatus.BAD_REQUEST, Fehler.DATEI_ZU_GROSS);
    }

    /**
     * Upload nicht lesbar (z. B. kaputter Multipart-Inhalt) – wie multer bei Express.
     *
     * @param e Ausnahme beim Lesen des Uploads
     * @return 400 „Datei-Upload fehlgeschlagen.“
     */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<Fehler> uploadFehler(MultipartException e) {
        return antwort(HttpStatus.BAD_REQUEST, Fehler.UPLOAD_FEHLGESCHLAGEN);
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
