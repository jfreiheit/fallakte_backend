package de.htwberlin.fallakte.cases;

import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.common.ApiFehler;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Prüft, ob ein Fall dem angemeldeten Fallmanager gehört – für alle Routen unter {@code /api/cases/:id…}.
 *
 * <p>Fremde und nicht vorhandene Fälle sind nicht unterscheidbar: beide ergeben 404 „Fall nicht gefunden.“.
 */
@Component
public class FallZugriff {

    /** Meldung für fremde und unbekannte Fälle. */
    public static final String NICHT_GEFUNDEN = "Fall nicht gefunden.";

    /** Meldung beim Schreiben in einen abgeschlossenen Fall (#88, ADR 0008). */
    public static final String NUR_LESEN = "Der Fall ist abgeschlossen und kann nur gelesen werden.";

    private final BemCaseRepository cases;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param cases Fälle
     */
    public FallZugriff(BemCaseRepository cases) {
        this.cases = cases;
    }

    /**
     * Liest einen eigenen Fall; fremde und fehlende Fälle sind nicht unterscheidbar.
     *
     * @param id Fall-ID
     * @param angemeldet angemeldeter Fallmanager
     * @return der Fall
     * @throws ApiFehler 404, wenn es den Fall nicht gibt oder er einem anderen gehört
     */
    public BemCase eigenerFall(int id, TokenInhalt angemeldet) {
        return cases.findById(id)
                .filter(f -> f.getUserId() != null && f.getUserId() == angemeldet.sub())
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
    }

    /**
     * Wie {@link #eigenerFall}, aber nur für Fälle, in die geschrieben werden darf: Ein abgeschlossener Fall ist nur
     * lesbar (#88, ADR 0008). Für alle schreibenden Routen unter {@code /api/cases/:id/…}.
     *
     * @param id Fall-ID
     * @param angemeldet angemeldeter Fallmanager
     * @return der Fall
     * @throws ApiFehler 404 wie {@link #eigenerFall}, 409 bei abgeschlossenem Fall
     */
    public BemCase bearbeitbarerFall(int id, TokenInhalt angemeldet) {
        BemCase f = eigenerFall(id, angemeldet);
        nichtAbgeschlossen(f);
        return f;
    }

    /**
     * Verhindert Änderungen an einem abgeschlossenen Fall (#88).
     *
     * @param f Fall
     * @throws ApiFehler 409, wenn der Fall abgeschlossen ist
     */
    public static void nichtAbgeschlossen(BemCase f) {
        if (f.getStatus() == BemStatus.abgeschlossen) {
            throw new ApiFehler(HttpStatus.CONFLICT, NUR_LESEN);
        }
    }
}
