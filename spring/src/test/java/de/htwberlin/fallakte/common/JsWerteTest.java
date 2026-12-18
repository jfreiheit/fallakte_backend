package de.htwberlin.fallakte.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Erwartete Werte mit Node.js {@code encodeURIComponent} abgeglichen. */
class JsWerteTest {

    @Test
    void encodeURIComponentWieJavaScript() {
        assertThat(JsWerte.encodeURIComponent("Bericht Test (1).pdf")).isEqualTo("Bericht%20Test%20(1).pdf");
        assertThat(JsWerte.encodeURIComponent("Ärztlicher Bericht Groß.pdf"))
                .isEqualTo("%C3%84rztlicher%20Bericht%20Gro%C3%9F.pdf");
        assertThat(JsWerte.encodeURIComponent("a-_.!~*'()z")).isEqualTo("a-_.!~*'()z");
        assertThat(JsWerte.encodeURIComponent("a+b;c\"d/e%f")).isEqualTo("a%2Bb%3Bc%22d%2Fe%25f");
        assertThat(JsWerte.encodeURIComponent("€😀")).isEqualTo("%E2%82%AC%F0%9F%98%80");
    }
}
