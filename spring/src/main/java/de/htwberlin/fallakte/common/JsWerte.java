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
     * Text wie {@code String(wert)}: Texte unverändert, Zahlen und Wahrheitswerte als Text, sonst die JSON-Form.
     *
     * @param n Feld aus dem Body, nicht {@code null}
     * @return Textform
     */
    public static String text(JsonNode n) {
        return n.isString() ? n.asString() : n.isValueNode() ? n.asString() : n.toString();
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
