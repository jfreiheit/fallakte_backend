package de.htwberlin.fallakte.kfza;

import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.cases.BemCase;
import de.htwberlin.fallakte.cases.FallZugriff;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.JsWerte;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** KFZA-Auswertungen eines eigenen Falls ({@code /api/cases/:caseId/kfza}). */
@RestController
@RequestMapping("/api/cases/{caseId}/kfza")
public class KfzaController {

    static final String ANTWORTEN_FEHLEN = "Feld \"answers\" ist erforderlich.";

    private final KfzaAssessmentRepository kfza;
    private final FallZugriff zugriff;

    /**
     * @param kfza KFZA-Auswertungen
     * @param zugriff Prüfung der Fallzugehörigkeit
     */
    public KfzaController(KfzaAssessmentRepository kfza, FallZugriff zugriff) {
        this.kfza = kfza;
        this.zugriff = zugriff;
    }

    /**
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @return Auswertungen des Falls, neueste zuerst
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Kfza> liste(TokenInhalt angemeldet, @PathVariable int caseId) {
        zugriff.eigenerFall(caseId, angemeldet);
        return kfza.findByCaseIdOrderByCreatedAtDesc(caseId).stream().map(Kfza::von).toList();
    }

    /**
     * Speichert eine Auswertung und vermerkt am Fall „gerade eben“ als letzte Aktivität. Standardwerte: Sektor leer,
     * {@code customBelastungen = []}, Zähler 0.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param body {@code {"answers": {…}, "sektor", "customBelastungen", "criticalCount", "totalQuestions"}}
     * @return die gespeicherte Auswertung (201)
     * @throws ApiFehler 400, wenn {@code answers} kein Objekt/Array ist (wird <b>vor</b> dem Fall geprüft),
     *         404 bei fremdem Fall
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Kfza speichern(TokenInhalt angemeldet, @PathVariable int caseId,
            @RequestBody(required = false) JsonNode body) {
        JsonNode antworten = JsWerte.feld(body, "answers");
        // Express: !answers || typeof answers !== 'object' – Objekte und Arrays sind erlaubt
        if (antworten == null || !(antworten.isObject() || antworten.isArray())) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, ANTWORTEN_FEHLEN);
        }
        BemCase fall = zugriff.eigenerFall(caseId, angemeldet);
        var k = kfza.saveAndFlush(new KfzaAssessment(caseId,
                JsWerte.textOder(body, "sektor", ""),
                antworten.toString(),
                JsWerte.jsonOder(body, "customBelastungen", "[]"),
                JsWerte.ganzzahlOder(body, "criticalCount", 0),
                JsWerte.ganzzahlOder(body, "totalQuestions", 0)));
        fall.aktivitaetVermerken();
        return Kfza.von(k);
    }
}
