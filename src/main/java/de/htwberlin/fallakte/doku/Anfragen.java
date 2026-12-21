package de.htwberlin.fallakte.doku;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.Map;

/**
 * Beschreibungen der JSON-Anfragen für die OpenAPI-Doku (US-06, ADR 0010).
 *
 * <p>Die Controller lesen ihre Bodies bewusst als {@code JsonNode}, damit Fehlermeldungen und Sonderfälle genau wie
 * beim früheren Express-Backend bleiben. Damit die Doku trotzdem Felder und Beispiele zeigt, stehen sie hier als
 * Records. Zur Laufzeit werden diese Typen nicht verwendet.
 */
public final class Anfragen {

    private Anfragen() {
    }

    /**
     * Anmeldung.
     *
     * @param username Anmeldename
     * @param password Passwort
     */
    @Schema(description = "Anmeldedaten")
    public record Login(
            @Schema(example = "maria.koch", requiredMode = Schema.RequiredMode.REQUIRED) String username,
            @Schema(example = "Ihr-Passwort", requiredMode = Schema.RequiredMode.REQUIRED) String password) {
    }

    /**
     * Eigenes Passwort ändern.
     *
     * @param currentPassword bisheriges Passwort bzw. Startpasswort
     * @param newPassword neues Passwort: mindestens 12 Zeichen, höchstens 72 Bytes, anders als das bisherige
     */
    @Schema(description = "Passwortwechsel (ADR 0009)")
    public record PasswortAendern(
            @Schema(example = "Startpasswort", requiredMode = Schema.RequiredMode.REQUIRED) String currentPassword,
            @Schema(example = "Ein Satz aus mehreren Wörtern", minLength = 12,
                    requiredMode = Schema.RequiredMode.REQUIRED) String newPassword) {
    }

    /**
     * Neuer Fallmanager.
     *
     * @param username eindeutiger Anmeldename
     * @param password Startpasswort, mindestens 6 Zeichen; muss beim ersten Login geändert werden
     */
    @Schema(description = "Neuer Fallmanager (Rolle ist immer fallmanager)")
    public record BenutzerAnlegen(
            @Schema(example = "vorname.nachname", requiredMode = Schema.RequiredMode.REQUIRED) String username,
            @Schema(example = "Startpasswort", minLength = 6, requiredMode = Schema.RequiredMode.REQUIRED)
            String password) {
    }

    /**
     * Neues Startpasswort.
     *
     * @param password Startpasswort, mindestens 6 Zeichen
     */
    @Schema(description = "Neues Startpasswort (Admin)")
    public record Startpasswort(
            @Schema(example = "Startpasswort", minLength = 6, requiredMode = Schema.RequiredMode.REQUIRED)
            String password) {
    }

    /**
     * Fall anlegen oder ändern. Beim Anlegen sind {@code vorname} und {@code nachname} Pflicht, beim Ändern ist jedes
     * Feld optional.
     *
     * @param vorname Vorname der beschäftigten Person
     * @param nachname Nachname
     * @param status BEM-Status
     * @param berechtigtSeit Datum der BEM-Berechtigung (Anzeige-Text)
     * @param abteilung Funktion oder Tätigkeit
     * @param firma Unternehmen oder Auftraggeber
     * @param sektor Branche (für den KFZA)
     * @param email E-Mail-Adresse für Anschreiben
     * @param interessenvertretung beteiligte Interessenvertretungen
     */
    @Schema(description = "Profil eines BEM-Falls")
    public record Fall(
            @Schema(example = "Anna") String vorname,
            @Schema(example = "Becker") String nachname,
            @Schema(example = "offen", allowableValues = {"aktiv", "offen", "ausstehend", "abgeschlossen"}) String status,
            @Schema(example = "12.03.2024") String berechtigtSeit,
            @Schema(example = "Vertrieb") String abteilung,
            @Schema(example = "Musterbetrieb GmbH") String firma,
            @Schema(example = "gala") String sektor,
            @Schema(example = "anna.becker@example.org") String email,
            @Schema(example = "[\"betriebsrat\"]",
                    allowableValues = {"betriebsrat", "gleichstellung", "schwerbehinderung"})
            List<String> interessenvertretung) {
    }

    /**
     * Formular speichern.
     *
     * @param type Formular, z.&nbsp;B. {@code info} (Informationsgespräch)
     * @param payload Inhalt des Formulars, wird unverändert gespeichert
     */
    @Schema(description = "Formular eines BEM-Schritts")
    public record Formular(
            @Schema(example = "info", requiredMode = Schema.RequiredMode.REQUIRED) String type,
            @Schema(example = "{\"gespraechAm\": \"2026-12-10\", \"notizen\": \"Erstgespräch geführt\"}")
            Map<String, Object> payload) {
    }

    /**
     * KFZA-Auswertung oder -Entwurf.
     *
     * @param answers Antworten je Frage-ID, Werte 1–5
     * @param sektor Branche
     * @param customBelastungen weitere Belastungen mit Wert 1–5
     * @param massnahmen vereinbarte Maßnahmen (frei strukturiert)
     */
    @Schema(description = "KFZA (Kurzfragebogen zur Arbeitsanalyse)")
    public record Kfza(
            @Schema(example = "{\"F1\": 4, \"F2\": 2}", requiredMode = Schema.RequiredMode.REQUIRED)
            Map<String, Integer> answers,
            @Schema(example = "gala") String sektor,
            @Schema(example = "[{\"desc\": \"Lärm\", \"value\": 4}]") List<Map<String, Object>> customBelastungen,
            @Schema(example = "{\"gespraech\": {\"titel\": \"Gespräch\"}}") Map<String, Object> massnahmen) {
    }

    /**
     * Maßnahmen einer Auswertung.
     *
     * @param massnahmen vereinbarte Maßnahmen (frei strukturiert)
     */
    @Schema(description = "Vereinbarte Maßnahmen")
    public record Massnahmen(
            @Schema(example = "{\"gespraech\": {\"titel\": \"Gespräch\"}}", requiredMode = Schema.RequiredMode.REQUIRED)
            Map<String, Object> massnahmen) {
    }

    /**
     * Termin anlegen oder ändern. Beim Anlegen sind {@code docType} und {@code datum} Pflicht.
     *
     * @param docType BEM-Schritt
     * @param datum Datum (ISO oder wie JavaScript {@code new Date()})
     * @param status geplant oder durchgeführt
     * @param notiz freie Notiz
     */
    @Schema(description = "Termin eines BEM-Schritts")
    public record Termin(
            @Schema(example = "info", allowableValues = {"anschreiben", "info", "analyse", "massnahmen", "kfza",
                "vereinbarung", "beendigung"}) String docType,
            @Schema(example = "2027-01-15") String datum,
            @Schema(example = "geplant", allowableValues = {"geplant", "durchgefuehrt"}) String status,
            @Schema(example = "Raum 2.14") String notiz) {
    }

    /**
     * Datei-Upload (multipart/form-data).
     *
     * @param file Word- oder PDF-Datei, kleiner als 20 MB
     * @param docType BEM-Schritt, zu dem die Datei gehört
     */
    @Schema(description = "Datei-Upload")
    public record Upload(
            @Schema(type = "string", format = "binary", requiredMode = Schema.RequiredMode.REQUIRED) String file,
            @Schema(example = "info", requiredMode = Schema.RequiredMode.REQUIRED) String docType) {
    }
}
