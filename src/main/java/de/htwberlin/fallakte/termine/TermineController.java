package de.htwberlin.fallakte.termine;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.cases.FallZugriff;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.JsDatum;
import de.htwberlin.fallakte.common.JsWerte;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * Termine je BEM-Schritt eines eigenen Falls ({@code /api/cases/:caseId/termine}).
 *
 * <p>Anders als bei Formularen und KFZA wird hier die Fallzugehörigkeit <b>vor</b> den Eingaben geprüft (wie im
 * Express-Backend). Das Datum wird wie JavaScript {@code new Date()} gelesen, siehe {@link JsDatum}.
 */
@RestController
@RequestMapping("/api/cases/{caseId}/termine")
public class TermineController {

    /** BEM-Schritte, für die Termine erfasst werden können. */
    static final Set<String> SCHRITTE =
            Set.of("anschreiben", "info", "analyse", "massnahmen", "kfza", "vereinbarung", "beendigung");
    /** Erlaubte Status eines Termins. */
    static final Set<String> STATUS = Set.of("geplant", "durchgefuehrt");
    static final String DATUM_FEHLT = "Feld \"datum\" ist erforderlich und muss ein gültiges Datum sein.";
    static final String DATUM_UNGUELTIG = "Feld \"datum\" muss ein gültiges Datum sein.";
    static final String NICHT_GEFUNDEN = "Termin nicht gefunden.";

    private final TerminRepository termine;
    private final FallZugriff zugriff;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param termine Termine
     * @param zugriff Prüfung der Fallzugehörigkeit
     */
    public TermineController(TerminRepository termine, FallZugriff zugriff) {
        this.termine = termine;
        this.zugriff = zugriff;
    }

    /**
     * Listet die Termine eines Falls, wahlweise nur für einen BEM-Schritt ({@code docType}).
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param docType optional: nur Termine dieses Schritts (leer = alle)
     * @return Termine, nach Datum aufsteigend
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<TerminAntwort> liste(TokenInhalt angemeldet, @PathVariable int caseId,
            @RequestParam(required = false) String docType) {
        zugriff.eigenerFall(caseId, angemeldet);
        List<Termin> liste = docType == null || docType.isEmpty()
                ? termine.findByCaseIdOrderByDatumAsc(caseId)
                : termine.findByCaseIdAndDocTypeOrderByDatumAsc(caseId, docType);
        return liste.stream().map(TerminAntwort::von).toList();
    }

    /**
     * Legt einen Termin an. Standardwerte: Status {@code geplant}, Notiz leer.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param body {@code {"docType", "datum", "status"?, "notiz"?}}
     * @return der neue Termin (201)
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall (zuerst), 400 bei ungültigem Schritt, Datum oder Status
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Termin.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public TerminAntwort anlegen(TokenInhalt angemeldet, @PathVariable int caseId,
            @RequestBody(required = false) JsonNode body) {
        zugriff.bearbeitbarerFall(caseId, angemeldet);
        JsonNode schritt = JsWerte.feld(body, "docType");
        if (schritt == null || !schritt.isString() || !SCHRITTE.contains(schritt.asString())) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, "Ungültiger Schritt: " + jsText(schritt));
        }
        JsonNode datumFeld = JsWerte.feld(body, "datum");
        Instant datum = JsWerte.falsy(datumFeld) ? null : JsDatum.lesen(datumFeld).orElse(null);
        if (datum == null) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, DATUM_FEHLT);
        }
        String status = status(JsWerte.feld(body, "status"), "geplant");
        var t = new Termin(caseId, schritt.asString(), datum, status, JsWerte.textOder(body, "notiz", ""));
        return TerminAntwort.von(termine.saveAndFlush(t));
    }

    /**
     * Ändert Datum, Status und/oder Notiz eines Termins. Der Schritt ({@code docType}) ist nicht änderbar.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param id Termin-ID
     * @param body zu ändernde Felder
     * @return der geänderte Termin
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall oder Termin eines anderen Falls, 400 bei ungültigen Werten
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Termin.class)))
    @PatchMapping("/{id}")
    @Transactional
    public TerminAntwort aendern(TokenInhalt angemeldet, @PathVariable int caseId, @PathVariable int id,
            @RequestBody(required = false) JsonNode body) {
        Termin t = eigenerTermin(angemeldet, caseId, id);
        JsonNode datumFeld = JsWerte.feld(body, "datum");
        Instant datum = null;
        if (JsWerte.vorhanden(datumFeld)) {
            datum = JsDatum.lesen(datumFeld)
                    .orElseThrow(() -> new ApiFehler(HttpStatus.BAD_REQUEST, DATUM_UNGUELTIG));
        }
        JsonNode statusFeld = JsWerte.feld(body, "status");
        String status = JsWerte.vorhanden(statusFeld) ? status(statusFeld, null) : null;
        String notiz = JsWerte.vorhanden(JsWerte.feld(body, "notiz")) ? JsWerte.text(body, "notiz") : null;

        if (datum != null) {
            t.setDatum(datum);
        }
        if (status != null) {
            t.setStatus(status);
        }
        if (notiz != null) {
            t.setNotiz(notiz);
        }
        return TerminAntwort.von(termine.saveAndFlush(t));
    }

    /**
     * Löscht einen Termin.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param id Termin-ID
     * @return 204 ohne Inhalt
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall oder Termin eines anderen Falls
     */
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> loeschen(TokenInhalt angemeldet, @PathVariable int caseId, @PathVariable int id) {
        termine.delete(eigenerTermin(angemeldet, caseId, id));
        return ResponseEntity.noContent().build();
    }

    private Termin eigenerTermin(TokenInhalt angemeldet, int caseId, int id) {
        zugriff.bearbeitbarerFall(caseId, angemeldet);
        return termine.findById(id).filter(t -> t.getCaseId() == caseId)
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
    }

    /** Status lesen; fehlt er, gilt {@code standard}. {@code null} ist ungültig (wie bei Express). */
    private static String status(JsonNode n, String standard) {
        if (n == null || n.isMissingNode()) {
            return standard;
        }
        if (n.isString() && STATUS.contains(n.asString())) {
            return n.asString();
        }
        throw new ApiFehler(HttpStatus.BAD_REQUEST, "Ungültiger Status: " + jsText(n));
    }

    /** Wie ein JavaScript-Template: fehlendes Feld ergibt {@code undefined}. */
    private static String jsText(JsonNode n) {
        return n == null || n.isMissingNode() ? "undefined" : JsWerte.text(n);
    }
}
