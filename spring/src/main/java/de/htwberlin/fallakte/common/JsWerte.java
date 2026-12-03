package de.htwberlin.fallakte.common;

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
     * @param body Request-Body, darf {@code null} sein
     * @param feld Feldname
     * @return Feld oder {@code null}
     */
    public static JsonNode feld(JsonNode body, String feld) {
        return body == null ? null : body.get(feld);
    }
}
