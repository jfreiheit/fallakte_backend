package de.htwberlin.fallakte.cases;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import de.htwberlin.fallakte.attachments.UploadAblage;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.JsWerte;
import de.htwberlin.fallakte.documents.Dokument;
import de.htwberlin.fallakte.documents.FormDocumentRepository;
import de.htwberlin.fallakte.kfza.Kfza;
import de.htwberlin.fallakte.kfza.KfzaAssessment;
import de.htwberlin.fallakte.kfza.KfzaAssessmentRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * BEM-Fälle des angemeldeten Fallmanagers ({@code /api/cases}).
 *
 * <p>Die Rolle Fallmanager prüft bereits der {@link de.htwberlin.fallakte.auth.AuthFilter}; jeder sieht und ändert
 * nur eigene Fälle. {@code userId} kommt immer aus dem Token, nie aus dem Body.
 */
@RestController
@RequestMapping("/api/cases")
public class FaelleController {

    static final String NAMEN_FEHLEN = "Vorname und Nachname sind erforderlich.";
    /** Erlaubte Interessenvertretungen (wie {@code INTERESSENVERTRETUNG_OPTIONS} im Frontend). */
    static final Set<String> INTERESSENVERTRETUNGEN = Set.of("betriebsrat", "gleichstellung", "schwerbehinderung");
    /** Zeitzone für das Standarddatum „berechtigt seit“ (der Server lief bisher in deutscher Zeit). */
    static final ZoneId ZEITZONE = ZoneId.of("Europe/Berlin");
    /** Wie {@code toLocaleDateString('de-DE')}: ohne führende Nullen. */
    static final DateTimeFormatter DATUM = DateTimeFormatter.ofPattern("d.M.yyyy");

    private final BemCaseRepository cases;
    private final FormDocumentRepository dokumente;
    private final KfzaAssessmentRepository kfza;
    private final FallZugriff zugriff;
    private final Clock clock;
    private final UploadAblage ablage;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param cases Fälle
     * @param dokumente Formulare
     * @param kfza KFZA-Auswertungen
     * @param zugriff Prüfung der Fallzugehörigkeit
     * @param clock Uhr (für das Standarddatum)
     * @param ablage Upload-Verzeichnis (Dateien des Falls beim Löschen)
     */
    public FaelleController(BemCaseRepository cases, FormDocumentRepository dokumente, KfzaAssessmentRepository kfza,
            FallZugriff zugriff, Clock clock, UploadAblage ablage) {
        this.cases = cases;
        this.dokumente = dokumente;
        this.kfza = kfza;
        this.zugriff = zugriff;
        this.clock = clock;
        this.ablage = ablage;
    }

    /**
     * Fall mit Formularen und KFZA-Auswertungen (Antwort von {@code GET /api/cases/:id}).
     *
     * @param fall alle Felder des Falls (auf oberster Ebene)
     * @param documents Formulare, nach ID
     * @param kfzaAssessments abgeschlossene KFZA-Auswertungen, nach ID (ohne Entwurf)
     */
    public record FallDetail(@JsonUnwrapped Fall fall, List<Dokument> documents, List<Kfza> kfzaAssessments) {
    }

    /**
     * Listet die eigenen Fälle der angemeldeten Fallmanagerin bzw. des Fallmanagers.
     *
     * @param angemeldet Fallmanager
     * @return eigene Fälle, nach ID aufsteigend
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Fall> liste(TokenInhalt angemeldet) {
        return cases.findByUserIdOrderByIdAsc((int) angemeldet.sub()).stream().map(Fall::von).toList();
    }

    /**
     * Liest einen eigenen Fall mit seinen Formularen und abgeschlossenen KFZA-Auswertungen.
     *
     * @param angemeldet Fallmanager
     * @param id Fall-ID
     * @return Fall mit Formularen und KFZA-Auswertungen
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public FallDetail einzeln(TokenInhalt angemeldet, @PathVariable int id) {
        BemCase f = zugriff.eigenerFall(id, angemeldet);
        return new FallDetail(Fall.von(f),
                dokumente.findByCaseIdOrderByIdAsc(id).stream().map(Dokument::von).toList(),
                kfza.findByCaseIdAndStatusOrderByIdAsc(id, KfzaAssessment.ABGESCHLOSSEN).stream().map(Kfza::von).toList());
    }

    /**
     * Legt einen Fall an. Fehlende Felder erhalten Standardwerte: Status {@code offen}, berechtigt seit heute,
     * letzte Aktivität {@code gerade eben}, sonst leer.
     *
     * @param angemeldet Fallmanager (wird Besitzer)
     * @param body Felder des Falls
     * @return der neue Fall (201)
     * @throws ApiFehler 400 bei fehlenden Namen oder ungültigen Werten
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Fall.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Fall anlegen(TokenInhalt angemeldet, @RequestBody(required = false) JsonNode body) {
        if (JsWerte.falsy(JsWerte.feld(body, "vorname")) || JsWerte.falsy(JsWerte.feld(body, "nachname"))) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, NAMEN_FEHLEN);
        }
        JsonNode status = JsWerte.feld(body, "status");
        BemStatus s = JsWerte.gesetzt(status) ? status(status) : BemStatus.offen;
        List<String> iv = JsWerte.vorhanden(JsWerte.feld(body, "interessenvertretung"))
                ? interessenvertretung(JsWerte.feld(body, "interessenvertretung")) : new ArrayList<>();

        var f = new BemCase();
        f.setVorname(JsWerte.text(body, "vorname"));
        f.setNachname(JsWerte.text(body, "nachname"));
        f.setStatus(s);
        f.setBerechtigtSeit(JsWerte.textOder(body, "berechtigtSeit", LocalDate.now(clock.withZone(ZEITZONE)).format(DATUM)));
        f.setLetzteAktivitaet(JsWerte.textOder(body, "letzteAktivitaet", "gerade eben"));
        f.setAbteilung(JsWerte.textOder(body, "abteilung", ""));
        f.setFirma(JsWerte.textOder(body, "firma", ""));
        f.setSektor(JsWerte.textOder(body, "sektor", ""));
        f.setEmail(JsWerte.textOder(body, "email", ""));
        f.setInteressenvertretung(iv);
        f.setUserId((int) angemeldet.sub());
        return Fall.von(cases.saveAndFlush(f));
    }

    /** Per PATCH änderbare Felder außer {@code status}; bei abgeschlossenem Fall gesperrt (#88). */
    private static final List<String> PROFILFELDER = List.of("vorname", "nachname", "berechtigtSeit", "abteilung",
            "firma", "sektor", "email", "interessenvertretung");

    /**
     * Ändert einen eigenen Fall. Nur diese Felder sind änderbar: {@code vorname, nachname, status, berechtigtSeit,
     * abteilung, firma, sektor, email, interessenvertretung}; alles andere im Body wird ignoriert.
     *
     * @param angemeldet Fallmanager
     * @param id Fall-ID
     * @param body zu ändernde Felder
     * @return der geänderte Fall
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall (vor jeder Prüfung des Bodys), 409 bei abgeschlossenem
     *     Fall, wenn außer {@code status} weitere Felder geändert werden sollen, 400 bei ungültigen Werten
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = false, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Fall.class)))
    @PatchMapping("/{id}")
    @Transactional
    public Fall aendern(TokenInhalt angemeldet, @PathVariable int id, @RequestBody(required = false) JsonNode body) {
        BemCase f = zugriff.eigenerFall(id, angemeldet);
        if (PROFILFELDER.stream().anyMatch(feld -> JsWerte.vorhanden(JsWerte.feld(body, feld)))) {
            // Abgeschlossen: nur noch der Status ist änderbar, also Wiedereröffnen (#88, ADR 0008)
            FallZugriff.nichtAbgeschlossen(f);
        }
        JsonNode status = JsWerte.feld(body, "status");
        BemStatus s = JsWerte.vorhanden(status) ? status(status) : null;
        JsonNode ivFeld = JsWerte.feld(body, "interessenvertretung");
        List<String> iv = JsWerte.vorhanden(ivFeld) ? interessenvertretung(ivFeld) : null;

        wennGesetzt(body, "vorname", f::setVorname);
        wennGesetzt(body, "nachname", f::setNachname);
        if (s != null) {
            f.setStatus(s);
        }
        wennGesetzt(body, "berechtigtSeit", f::setBerechtigtSeit);
        wennGesetzt(body, "abteilung", f::setAbteilung);
        wennGesetzt(body, "firma", f::setFirma);
        wennGesetzt(body, "sektor", f::setSektor);
        wennGesetzt(body, "email", f::setEmail);
        if (iv != null) {
            f.setInteressenvertretung(iv);
        }
        return Fall.von(cases.saveAndFlush(f));
    }

    /**
     * Löscht einen eigenen Fall samt Formularen, KFZA-Auswertungen, Anhängen und Terminen (Kaskade in der
     * Datenbank) und danach den Ordner mit seinen hochgeladenen Dateien (#79) – erst, wenn das Löschen in der
     * Datenbank feststeht. Scheitert das Dateisystem, ist der Fall trotzdem gelöscht (Warnung im Log).
     *
     * @param angemeldet Fallmanager
     * @param id Fall-ID
     * @return 204 ohne Inhalt
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> loeschen(TokenInhalt angemeldet, @PathVariable int id) {
        cases.delete(zugriff.eigenerFall(id, angemeldet));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                ablage.ordnerLoeschen(id);
            }
        });
        return ResponseEntity.noContent().build();
    }

    // ---- Lesen des Bodys (Semantik wie im Express-Backend) ----------------------------------------------

    private static BemStatus status(JsonNode n) {
        if (n.isString()) {
            String wert = n.asString();
            if (Arrays.stream(BemStatus.values()).anyMatch(b -> b.name().equals(wert))) {
                return BemStatus.valueOf(wert);
            }
        }
        throw new ApiFehler(HttpStatus.BAD_REQUEST, "Ungültiger Status: " + JsWerte.text(n));
    }

    private static List<String> interessenvertretung(JsonNode n) {
        var liste = new ArrayList<String>();
        boolean gueltig = n.isArray();
        if (gueltig) {
            for (JsonNode e : n) {
                if (!e.isString() || !INTERESSENVERTRETUNGEN.contains(e.asString())) {
                    gueltig = false;
                    break;
                }
                liste.add(e.asString());
            }
        }
        if (!gueltig) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, "Ungültige Interessenvertretung: " + JsWerte.text(n));
        }
        return liste;
    }

    private static void wennGesetzt(JsonNode body, String feld, Consumer<String> setter) {
        if (JsWerte.vorhanden(JsWerte.feld(body, feld))) {
            setter.accept(JsWerte.text(body, feld));
        }
    }
}
