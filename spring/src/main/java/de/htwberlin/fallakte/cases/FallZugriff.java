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

    private final BemCaseRepository cases;

    /** @param cases Fälle */
    public FallZugriff(BemCaseRepository cases) {
        this.cases = cases;
    }

    /**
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
}
