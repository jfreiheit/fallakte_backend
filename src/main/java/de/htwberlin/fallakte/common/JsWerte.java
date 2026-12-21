package de.htwberlin.fallakte.common;

import org.springframework.http.HttpStatus;
import tools.jackson.databind.JsonNode;

/**
 * Hilfen, um Request-Bodys so zu lesen, wie das Express-Backend es tat (JavaScript-Semantik).
 *
 * <p>Express prüft Pflichtfelder mit {@code !wert} und wandelt Werte mit {@code String(wert)} in Text um. Damit
 * Frontend und Fehlermeldungen unverändert bleiben, bildet diese Klasse genau das nach.
 */
public final class JsWerte {

    private JsWerte() {
    }

    /**
     * „Falsy“ wie in JavaScript: fehlt, {@code null}, {@code ""}, {@code 0}, {@code false}.
     *
     * @param n Feld aus dem Body, darf {@code null} sein
     * @return {@code true}, wenn Express das Feld als fehlend behandelt hätte
     */
    public static boolean falsy(JsonNode n) {
        return n == null || n.isNull() || n.isMissingNode()
                || (n.isString() && n.asString().isEmpty())
                || (n.isNumber() && n.asDouble() == 0)
                || (n.isBoolean() && !n.asBoolean());
    }

    /**
     * Text wie JavaScript {@code String(wert)}: Texte unverändert, Zahlen ohne überflüssige Nachkommastellen,
     * {@code null} als {@code "null"}, Arrays kommagetrennt (wie {@code Array.prototype.join}), Objekte als
     * {@code "[object Object]"}. Wird u.&nbsp;a. für Fehlermeldungen wie {@code Ungültiger Status: …} gebraucht.
     *
     * @param n Feld aus dem Body, nicht {@code null}
     * @return Textform
     */
    public static String text(JsonNode n) {
        if (n.isString()) {
            return n.asString();
        }
        if (n.isNull() || n.isMissingNode()) {
            return "null";
        }
        if (n.isNumber()) {
            return n.isIntegralNumber() ? n.bigIntegerValue().toString()
                    : n.decimalValue().stripTrailingZeros().toPlainString();
        }
        if (n.isArray()) {
            var teile = new java.util.ArrayList<String>();
            for (JsonNode e : n) {
                teile.add(e.isNull() ? "" : text(e));
            }
            return String.join(",", teile);
        }
        if (n.isObject()) {
            return "[object Object]";
        }
        return n.asString();
    }

    /**
     * Liest ein Feld aus dem Body.
     *
     * @param body Request-Body, darf {@code null} sein
     * @param feld Feldname
     * @return Feld oder {@code null}
     */
    public static JsonNode feld(JsonNode body, String feld) {
        return body == null ? null : body.get(feld);
    }

    /**
     * Prüft, ob ein Feld einen Wert hat (nicht fehlend und nicht {@code null}).
     *
     * @param n Feld aus dem Body, darf {@code null} sein
     * @return {@code true}, wenn das Feld vorhanden und nicht {@code null} ist (JavaScript: {@code wert ?? …}
     *         nimmt den Wert)
     */
    public static boolean gesetzt(JsonNode n) {
        return n != null && !n.isNull() && !n.isMissingNode();
    }

    /**
     * Prüft, ob ein Feld im Body steht, auch mit dem Wert {@code null}.
     *
     * @param n Feld aus dem Body, darf {@code null} sein
     * @return {@code true}, wenn das Feld vorhanden ist, auch als {@code null} (JavaScript: {@code wert !== undefined})
     */
    public static boolean vorhanden(JsonNode n) {
        return n != null && !n.isMissingNode();
    }

    /**
     * Textfeld lesen. Andere JSON-Typen (Zahl, Objekt, {@code null}) sind ungültig – Express stürzte dabei mit 500 ab.
     *
     * @param body Request-Body
     * @param feld Feldname
     * @return Text
     * @throws ApiFehler 400 „Ungültige Anfrage.“, wenn das Feld kein Text ist
     */
    public static String text(JsonNode body, String feld) {
        JsonNode n = feld(body, feld);
        if (n == null || !n.isString()) {
            throw ungueltig();
        }
        return n.asString();
    }

    /**
     * Liest einen Text oder nimmt den Standardwert.
     *
     * @param body Request-Body
     * @param feld Feldname
     * @param standard Wert, wenn das Feld fehlt oder {@code null} ist
     * @return Text oder Standardwert
     * @throws ApiFehler 400, wenn das Feld gesetzt, aber kein Text ist
     */
    public static String textOder(JsonNode body, String feld, String standard) {
        return gesetzt(feld(body, feld)) ? text(body, feld) : standard;
    }

    /**
     * Liest eine Ganzzahl oder nimmt den Standardwert.
     *
     * @param body Request-Body
     * @param feld Feldname
     * @param standard Wert, wenn das Feld fehlt oder {@code null} ist
     * @return ganze Zahl oder Standardwert
     * @throws ApiFehler 400, wenn das Feld gesetzt, aber keine ganze Zahl im {@code int}-Bereich ist
     */
    public static int ganzzahlOder(JsonNode body, String feld, int standard) {
        JsonNode n = feld(body, feld);
        if (!gesetzt(n)) {
            return standard;
        }
        if (!n.isNumber() || !n.canConvertToExactIntegral() || !n.canConvertToInt()) {
            throw ungueltig();
        }
        return n.asInt();
    }

    /**
     * Liest ein Feld als JSON-Text oder nimmt den Standardwert.
     *
     * @param body Request-Body
     * @param feld Feldname
     * @param standard JSON-Text, wenn das Feld fehlt oder {@code null} ist
     * @return beliebiges JSON des Feldes als Text (für JSONB-Spalten) oder Standardwert
     */
    public static String jsonOder(JsonNode body, String feld, String standard) {
        JsonNode n = feld(body, feld);
        return gesetzt(n) ? n.toString() : standard;
    }

    /**
     * Kodiert Text wie JavaScript {@code encodeURIComponent}: UTF-8, nicht kodiert bleiben nur
     * {@code A–Z a–z 0–9 - _ . ! ~ * ' ( )}. Anders als {@link java.net.URLEncoder} (Leerzeichen als {@code +},
     * Klammern kodiert) – gebraucht für {@code Content-Disposition: attachment; filename*=UTF-8''…}.
     *
     * @param text beliebiger Text
     * @return kodierter Text
     */
    public static String encodeURIComponent(String text) {
        var sb = new StringBuilder();
        for (byte b : text.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            char c = (char) (b & 0xFF);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || "-_.!~*'()".indexOf(c) >= 0) {
                sb.append(c);
            } else {
                sb.append('%').append(Character.toUpperCase(Character.forDigit(c >> 4, 16)))
                        .append(Character.toUpperCase(Character.forDigit(c & 0xF, 16)));
            }
        }
        return sb.toString();
    }

    private static ApiFehler ungueltig() {
        return new ApiFehler(HttpStatus.BAD_REQUEST, Fehler.UNGUELTIGE_ANFRAGE);
    }
}
