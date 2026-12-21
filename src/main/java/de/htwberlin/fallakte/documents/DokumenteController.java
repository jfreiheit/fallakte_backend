package de.htwberlin.fallakte.documents;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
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

/**
 * Gespeicherte Formulare eines eigenen Falls ({@code /api/cases/:caseId/documents}).
 *
 * <p>Jedes Speichern legt einen neuen Eintrag an (keine Änderung bestehender). Der Inhalt ({@code payload}) ist
 * beliebiges JSON und wird unverändert gespeichert.
 */
@RestController
@RequestMapping("/api/cases/{caseId}/documents")
public class DokumenteController {

    static final String TYP_FEHLT = "Feld \"type\" ist erforderlich.";

    private final FormDocumentRepository dokumente;
    private final FallZugriff zugriff;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param dokumente Formulare
     * @param zugriff Prüfung der Fallzugehörigkeit
     */
    public DokumenteController(FormDocumentRepository dokumente, FallZugriff zugriff) {
        this.dokumente = dokumente;
        this.zugriff = zugriff;
    }

    /**
     * Listet die gespeicherten Formulare eines Falls.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @return Formulare des Falls, zuletzt geänderte zuerst
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Dokument> liste(TokenInhalt angemeldet, @PathVariable int caseId) {
        zugriff.eigenerFall(caseId, angemeldet);
        return dokumente.findByCaseIdOrderByUpdatedAtDesc(caseId).stream().map(Dokument::von).toList();
    }

    /**
     * Speichert ein Formular und vermerkt am Fall „gerade eben“ als letzte Aktivität.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param body {@code {"type": "…", "payload": {…}}}; ohne {@code payload} wird {@code {}} gespeichert
     * @return das gespeicherte Formular (201)
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 400 ohne {@code type} (wird <b>vor</b> dem Fall geprüft), 404 bei fremdem Fall
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Formular.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Dokument speichern(TokenInhalt angemeldet, @PathVariable int caseId,
            @RequestBody(required = false) JsonNode body) {
        if (JsWerte.falsy(JsWerte.feld(body, "type"))) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, TYP_FEHLT);
        }
        BemCase fall = zugriff.bearbeitbarerFall(caseId, angemeldet);
        var d = dokumente.saveAndFlush(new FormDocument(caseId, JsWerte.text(body, "type"),
                JsWerte.jsonOder(body, "payload", "{}")));
        fall.aktivitaetVermerken();
        return Dokument.von(d);
    }
}
