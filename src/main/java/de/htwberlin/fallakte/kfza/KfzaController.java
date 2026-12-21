package de.htwberlin.fallakte.kfza;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.cases.BemCase;
import de.htwberlin.fallakte.cases.FallZugriff;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.JsWerte;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * KFZA eines eigenen Falls ({@code /api/cases/:caseId/kfza}): abgeschlossene Auswertungen, der automatisch
 * gespeicherte Entwurf und nachträglich vereinbarte Maßnahmen (#83, ADR 0007).
 */
@RestController
@RequestMapping("/api/cases/{caseId}/kfza")
public class KfzaController {

    static final String ANTWORTEN_FEHLEN = "Feld \"answers\" ist erforderlich.";
    static final String MASSNAHMEN_UNGUELTIG = "Ungültige Maßnahmen.";
    static final String AUSWERTUNG_NICHT_GEFUNDEN = "KFZA-Auswertung nicht gefunden.";

    /** Frage-IDs des KFZA: F1, F2, … */
    private static final Pattern FRAGE_ID = Pattern.compile("F[1-9][0-9]?");
    private static final int MAX_MASSNAHMEN = 50;
    private static final int MAX_TITEL = 500;

    private final KfzaAssessmentRepository kfza;
    private final FallZugriff zugriff;
    private final EntityManager em;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param kfza KFZA-Auswertungen
     * @param zugriff Prüfung der Fallzugehörigkeit
     * @param em für die Sperre des Falls beim Speichern des Entwurfs
     */
    public KfzaController(KfzaAssessmentRepository kfza, FallZugriff zugriff, EntityManager em) {
        this.kfza = kfza;
        this.zugriff = zugriff;
        this.em = em;
    }

    /**
     * Listet die abgeschlossenen KFZA-Auswertungen eines Falls (ohne Entwurf).
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @return abgeschlossene Auswertungen des Falls, neueste zuerst (ohne Entwurf)
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Kfza> liste(TokenInhalt angemeldet, @PathVariable int caseId) {
        zugriff.eigenerFall(caseId, angemeldet);
        return kfza.findByCaseIdAndStatusOrderByCreatedAtDesc(caseId, KfzaAssessment.ABGESCHLOSSEN).stream()
                .map(Kfza::von).toList();
    }

    /**
     * Speichert eine abgeschlossene Auswertung, löscht einen vorhandenen Entwurf des Falls und vermerkt am Fall
     * „gerade eben“ als letzte Aktivität. Standardwerte: Sektor leer, {@code customBelastungen = []},
     * {@code massnahmen = {}}, Zähler 0.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param body {@code {"answers": {…}, "sektor", "customBelastungen", "massnahmen", "criticalCount", "totalQuestions"}}
     * @return die gespeicherte Auswertung (201)
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 400, wenn {@code answers} kein Objekt/Array ist (wird <b>vor</b> dem Fall geprüft) oder die
     *         Maßnahmen ungültig sind, 404 bei fremdem Fall
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Kfza.class)))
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
        String massnahmen = massnahmen(body, false);
        BemCase fall = zugriff.bearbeitbarerFall(caseId, angemeldet);
        em.lock(fall, LockModeType.PESSIMISTIC_WRITE);
        var k = new KfzaAssessment(caseId,
                JsWerte.textOder(body, "sektor", ""),
                antworten.toString(),
                JsWerte.jsonOder(body, "customBelastungen", "[]"),
                JsWerte.ganzzahlOder(body, "criticalCount", 0),
                JsWerte.ganzzahlOder(body, "totalQuestions", 0));
        k.massnahmenSetzen(massnahmen);
        kfza.findFirstByCaseIdAndStatus(caseId, KfzaAssessment.ENTWURF).ifPresent(kfza::delete);
        k = kfza.saveAndFlush(k);
        fall.aktivitaetVermerken();
        return Kfza.von(k);
    }

    /**
     * Liest den KFZA-Entwurf eines Falls; ohne Entwurf 204 ohne Inhalt.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @return 200 mit dem Entwurf oder 204, wenn es keinen gibt
     * @throws ApiFehler 404 bei fremdem Fall
     */
    @GetMapping("/entwurf")
    @Transactional(readOnly = true)
    public ResponseEntity<Kfza> entwurf(TokenInhalt angemeldet, @PathVariable int caseId) {
        zugriff.eigenerFall(caseId, angemeldet);
        return kfza.findFirstByCaseIdAndStatus(caseId, KfzaAssessment.ENTWURF)
                .map(k -> ResponseEntity.ok(Kfza.von(k)))
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    /**
     * Legt den Entwurf an oder ersetzt ihn vollständig (automatisches Speichern). Ein unvollständiger Bogen ist
     * erlaubt; fehlende Felder erhalten die Standardwerte wie beim Speichern. Ändert die letzte Aktivität des Falls
     * nicht.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param body wie bei {@link #speichern}, {@code answers} ist optional
     * @return der Entwurf
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall, 400 bei falschen Typen oder ungültigen Maßnahmen
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Kfza.class)))
    @PutMapping("/entwurf")
    @Transactional
    public Kfza entwurfSpeichern(TokenInhalt angemeldet, @PathVariable int caseId,
            @RequestBody(required = false) JsonNode body) {
        BemCase fall = zugriff.bearbeitbarerFall(caseId, angemeldet);
        JsonNode antworten = JsWerte.feld(body, "answers");
        if (JsWerte.gesetzt(antworten) && !(antworten.isObject() || antworten.isArray())) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, "Ungültige Anfrage.");
        }
        String sektor = JsWerte.textOder(body, "sektor", "");
        String belastungen = JsWerte.jsonOder(body, "customBelastungen", "[]");
        String massnahmen = massnahmen(body, false);
        int kritisch = JsWerte.ganzzahlOder(body, "criticalCount", 0);
        int fragen = JsWerte.ganzzahlOder(body, "totalQuestions", 0);
        // Sperre auf den Fall: zwei gleichzeitige Speicherungen legen nicht zwei Entwürfe an
        em.lock(fall, LockModeType.PESSIMISTIC_WRITE);
        var k = kfza.findFirstByCaseIdAndStatus(caseId, KfzaAssessment.ENTWURF)
                .orElseGet(() -> KfzaAssessment.entwurf(caseId));
        k.inhaltSetzen(sektor, JsWerte.gesetzt(antworten) ? antworten.toString() : "{}", belastungen, massnahmen,
                kritisch, fragen);
        return Kfza.von(kfza.saveAndFlush(k));
    }

    /**
     * Verwirft den Entwurf; ohne Entwurf ebenfalls 204.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall
     */
    @DeleteMapping("/entwurf")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void entwurfVerwerfen(TokenInhalt angemeldet, @PathVariable int caseId) {
        zugriff.bearbeitbarerFall(caseId, angemeldet);
        kfza.findFirstByCaseIdAndStatus(caseId, KfzaAssessment.ENTWURF).ifPresent(kfza::delete);
    }

    /**
     * Ersetzt die vereinbarten Maßnahmen einer abgeschlossenen Auswertung; alles andere bleibt unverändert.
     * Vermerkt „gerade eben“ als letzte Aktivität.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param id ID der Auswertung
     * @param body {@code {"massnahmen": {"F3": {"vereinbart": true, "titel": "…"}}}}
     * @return die geänderte Auswertung
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall oder unbekannter Auswertung (auch Entwurf), 400 bei ungültigen Maßnahmen
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Massnahmen.class)))
    @PatchMapping("/{id}/massnahmen")
    @Transactional
    public Kfza massnahmenAendern(TokenInhalt angemeldet, @PathVariable int caseId, @PathVariable int id,
            @RequestBody(required = false) JsonNode body) {
        BemCase fall = zugriff.bearbeitbarerFall(caseId, angemeldet);
        String massnahmen = massnahmen(body, true);
        var k = kfza.findByIdAndCaseIdAndStatus(id, caseId, KfzaAssessment.ABGESCHLOSSEN)
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, AUSWERTUNG_NICHT_GEFUNDEN));
        k.massnahmenSetzen(massnahmen);
        fall.aktivitaetVermerken();
        return Kfza.von(kfza.saveAndFlush(k));
    }

    /**
     * Prüft {@code massnahmen}: Objekt mit Frage-IDs als Schlüssel, Werte {@code {"vereinbart": true|false|null,
     * "titel": Text|null}} (beide optional, keine weiteren Felder), Titel höchstens 500 Zeichen, höchstens 50 Einträge.
     *
     * @param body Request-Body
     * @param pflicht {@code true}: Feld muss vorhanden sein
     * @return JSON-Text (Standard {@code {}})
     * @throws ApiFehler 400 „Ungültige Maßnahmen.“
     */
    static String massnahmen(JsonNode body, boolean pflicht) {
        JsonNode m = JsWerte.feld(body, "massnahmen");
        if (!JsWerte.gesetzt(m)) {
            if (pflicht) {
                throw new ApiFehler(HttpStatus.BAD_REQUEST, MASSNAHMEN_UNGUELTIG);
            }
            return "{}";
        }
        if (!m.isObject() || m.size() > MAX_MASSNAHMEN) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, MASSNAHMEN_UNGUELTIG);
        }
        for (Map.Entry<String, JsonNode> e : m.properties()) {
            JsonNode v = e.getValue();
            if (!FRAGE_ID.matcher(e.getKey()).matches() || !v.isObject()) {
                throw new ApiFehler(HttpStatus.BAD_REQUEST, MASSNAHMEN_UNGUELTIG);
            }
            for (Map.Entry<String, JsonNode> f : v.properties()) {
                JsonNode w = f.getValue();
                boolean ok = switch (f.getKey()) {
                    case "vereinbart" -> w.isNull() || w.isBoolean();
                    case "titel" -> w.isNull() || (w.isString() && w.asString().length() <= MAX_TITEL);
                    default -> false;
                };
                if (!ok) {
                    throw new ApiFehler(HttpStatus.BAD_REQUEST, MASSNAHMEN_UNGUELTIG);
                }
            }
        }
        return m.toString();
    }
}
