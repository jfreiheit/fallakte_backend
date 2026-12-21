package de.htwberlin.fallakte.common;

/**
 * Einheitlicher Fehler-Body aller API-Antworten: {@code {"error": "<deutscher Text>"}} – keine weiteren Felder.
 *
 * @param error Fehlertext für den Benutzer
 */
public record Fehler(String error) {

    /** Texte, die an mehreren Stellen gebraucht werden. */
    public static final String NICHT_AUTHENTIFIZIERT = "Nicht authentifiziert.";
    /** Token ist kaputt, falsch signiert oder abgelaufen. */
    public static final String TOKEN_UNGUELTIG = "Ungültiges oder abgelaufenes Token.";
    /** Angemeldet, aber falsche Rolle. */
    public static final String KEINE_BERECHTIGUNG = "Keine Berechtigung.";
    /** 403: Konto hat noch das Startpasswort (ADR 0009). */
    public static final String PASSWORT_AENDERN = "Bitte zuerst ein eigenes Passwort vergeben.";
    /** Pfad oder Methode gibt es nicht. */
    public static final String ENDPUNKT_NICHT_GEFUNDEN = "Endpunkt nicht gefunden.";
    /** Unerwarteter Fehler; Einzelheiten nur im Log. */
    public static final String INTERNER_FEHLER = "Interner Serverfehler.";
    /** Anfrage ist nicht lesbar (kein/ungültiges JSON, falscher Typ in der URL). */
    public static final String UNGUELTIGE_ANFRAGE = "Ungültige Anfrage.";
    /** Hochgeladene Datei über der Grenze (unter 20 MiB). */
    public static final String DATEI_ZU_GROSS = "Datei ist zu groß (max. 20 MB).";
    /** Multipart-Inhalt nicht lesbar. */
    public static final String UPLOAD_FEHLGESCHLAGEN = "Datei-Upload fehlgeschlagen.";

    /**
     * JSON-Text für Stellen außerhalb von Spring MVC (z.&nbsp;B. Filter).
     *
     * @return {@code {"error":"…"}}; die festen Meldungen enthalten keine zu maskierenden Zeichen
     */
    public String alsJson() {
        return "{\"error\":\"" + error.replace("\\", "\\\\").replace("\"", "\\\"") + "\"}";
    }
}
