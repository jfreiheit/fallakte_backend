package de.htwberlin.fallakte.doku;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import org.junit.jupiter.api.Test;

/** Ohne {@code springdoc.api-docs.enabled=true} (also in Produktion) gibt es keine Doku-Endpunkte (ADR 0010). */
class ApiDocsAbgeschaltetTest extends HttpTestBasis {

    @Test
    void inProduktionKeineDokuEndpunkte() throws Exception {
        for (String pfad : new String[] {"/v3/api-docs", "/v3/api-docs.yaml", "/swagger-ui.html"}) {
            assertThat(anfrage("GET", pfad, null, null).status()).as(pfad).isEqualTo(404);
        }
    }
}
