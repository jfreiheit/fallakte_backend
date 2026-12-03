package de.htwberlin.fallakte.cases;

import com.fasterxml.jackson.annotation.JsonUnwrapped;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.Fehler;
import de.htwberlin.fallakte.common.JsWerte;
import de.htwberlin.fallakte.documents.Dokument;
import de.htwberlin.fallakte.documents.FormDocumentRepository;
import de.htwberlin.fallakte.kfza.Kfza;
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

    /**
     * @param cases Fälle
     * @param dokumente Formulare
     * @param kfza KFZA-Auswertungen
     * @param zugriff Prüfung der Fallzugehörigkeit
     * @param clock Uhr (für das Standarddatum)
     */
    public FaelleController(BemCaseRepository cases, FormDocumentRepository dokumente, KfzaAssessmentRepository kfza,
            FallZugriff zugriff, Clock clock) {
        this.cases = cases;
        this.dokumente = dokumente;
        this.kfza = kfza;
        this.zugriff = zugriff;
        this.clock = clock;
    }

    /**
     * Fall mit Formularen und KFZA-Auswertungen (Antwort von {@code GET /api/cases/:id}).
     *
     * @param fall alle Felder des Falls (auf oberster Ebene)
     * @param documents Formulare, nach ID
     * @param kfzaAssessments KFZA-Auswertungen, nach ID
     */
    public record FallDetail(@JsonUnwrapped Fall fall, List<Dokument> documents, List<Kfza> kfzaAssessments) {
    }

    /**
     * @param angemeldet Fallmanager
     * @return eigene Fälle, nach ID aufsteigend
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Fall> liste(TokenInhalt angemeldet) {
        return cases.findByUserIdOrderByIdAsc((int) angemeldet.sub()).stream().map(Fall::von).toList();
    }

    /**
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
                kfza.findByCaseIdOrderByIdAsc(id).stream().map(Kfza::von).toList());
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
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public Fall anlegen(TokenInhalt angemeldet, @RequestBody(required = false) JsonNode body) {
        if (JsWerte.falsy(JsWerte.feld(body, "vorname")) || JsWerte.falsy(JsWerte.feld(body, "nachname"))) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, NAMEN_FEHLEN);
        }
        JsonNode status = JsWerte.feld(body, "status");
        BemStatus s = gesetzt(status) ? status(status) : BemStatus.offen;
        List<String> iv = gesetztOderNull(JsWerte.feld(body, "interessenvertretung"))
                ? interessenvertretung(JsWerte.feld(body, "interessenvertretung")) : new ArrayList<>();

        var f = new BemCase();
        f.setVorname(text(body, "vorname"));
        f.setNachname(text(body, "nachname"));
        f.setStatus(s);
        f.setBerechtigtSeit(textOder(body, "berechtigtSeit", LocalDate.now(clock.withZone(ZEITZONE)).format(DATUM)));
        f.setLetzteAktivitaet(textOder(body, "letzteAktivitaet", "gerade eben"));
        f.setAbteilung(textOder(body, "abteilung", ""));
        f.setFirma(textOder(body, "firma", ""));
        f.setSektor(textOder(body, "sektor", ""));
        f.setEmail(textOder(body, "email", ""));
        f.setInteressenvertretung(iv);
        f.setUserId((int) angemeldet.sub());
        return Fall.von(cases.saveAndFlush(f));
    }

    /**
     * Ändert einen eigenen Fall. Nur diese Felder sind änderbar: {@code vorname, nachname, status, berechtigtSeit,
     * abteilung, firma, sektor, email, interessenvertretung}; alles andere im Body wird ignoriert.
     *
     * @param angemeldet Fallmanager
     * @param id Fall-ID
     * @param body zu ändernde Felder
     * @return der geänderte Fall
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall (vor jeder Prüfung des Bodys), 400 bei ungültigen Werten
     */
    @PatchMapping("/{id}")
    @Transactional
    public Fall aendern(TokenInhalt angemeldet, @PathVariable int id, @RequestBody(required = false) JsonNode body) {
        BemCase f = zugriff.eigenerFall(id, angemeldet);
        JsonNode status = JsWerte.feld(body, "status");
        BemStatus s = gesetztOderNull(status) ? status(status) : null;
        JsonNode ivFeld = JsWerte.feld(body, "interessenvertretung");
        List<String> iv = gesetztOderNull(ivFeld) ? interessenvertretung(ivFeld) : null;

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
     * Datenbank).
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
        return ResponseEntity.noContent().build();
    }

    // ---- Lesen des Bodys (Semantik wie im Express-Backend) ----------------------------------------------

    /** Feld ist vorhanden und nicht {@code null} (JavaScript: {@code wert ?? …} nimmt den Wert). */
    private static boolean gesetzt(JsonNode n) {
        return n != null && !n.isNull() && !n.isMissingNode();
    }

    /** Feld ist vorhanden, auch {@code null} (JavaScript: {@code wert !== undefined}). */
    private static boolean gesetztOderNull(JsonNode n) {
        return n != null && !n.isMissingNode();
    }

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

    /** Textfeld; andere JSON-Typen (Zahl, Objekt, {@code null}) sind ungültig – Express stürzte hier mit 500 ab. */
    private static String text(JsonNode body, String feld) {
        JsonNode n = JsWerte.feld(body, feld);
        if (n == null || !n.isString()) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, Fehler.UNGUELTIGE_ANFRAGE);
        }
        return n.asString();
    }

    private static String textOder(JsonNode body, String feld, String standard) {
        return gesetzt(JsWerte.feld(body, feld)) ? text(body, feld) : standard;
    }

    private static void wennGesetzt(JsonNode body, String feld, Consumer<String> setter) {
        if (gesetztOderNull(JsWerte.feld(body, feld))) {
            setter.accept(text(body, feld));
        }
    }
}
