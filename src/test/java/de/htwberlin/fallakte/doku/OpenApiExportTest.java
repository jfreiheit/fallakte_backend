package de.htwberlin.fallakte.doku;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/**
 * Erzeugt {@code target/openapi/openapi.yaml} und {@code openapi.json} (US-06, ADR 0010) – Grundlage für GitHub Pages.
 *
 * <p>Die Doku-Endpunkte sind nur in diesem Test eingeschaltet, in Produktion nicht.
 */
@TestPropertySource(properties = "springdoc.api-docs.enabled=true")
class OpenApiExportTest extends HttpTestBasis {

    static final Path ZIEL = Path.of("target", "openapi");

    @Test
    void beschreibungWirdErzeugt() throws Exception {
        Antwort json = anfrage("GET", "/v3/api-docs", null, null);
        assertThat(json.status()).as(json.body()).isEqualTo(200);
        Files.createDirectories(ZIEL);
        Files.writeString(ZIEL.resolve("openapi.json"), json.body(), StandardCharsets.UTF_8);
        var yaml = java.net.http.HttpClient.newHttpClient().send(
                java.net.http.HttpRequest.newBuilder(java.net.URI.create(basisUrl() + "/v3/api-docs.yaml")).build(),
                java.net.http.HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        assertThat(yaml.statusCode()).isEqualTo(200);
        Files.writeString(ZIEL.resolve("openapi.yaml"), yaml.body(), StandardCharsets.UTF_8);
    }

    /** AK1 in #29: Jeder Endpunkt hat Zweck, Fehler, ggf. Beispiel-Body und Sicherheitsanforderung. */
    @Test
    void jederEndpunktIstVollstaendigBeschrieben() throws Exception {
        var api = anfrage("GET", "/v3/api-docs", null, null).json();
        int anzahl = 0;
        for (var pfad : api.get("paths").properties()) {
            for (var m : pfad.getValue().properties()) {
                String name = m.getKey().toUpperCase() + " " + pfad.getKey();
                var op = m.getValue();
                anzahl++;
                assertThat(op.path("summary").asString("")).as(name + ": Zweck").isNotBlank();
                assertThat(op.path("tags").size()).as(name + ": Tag").isEqualTo(1);
                var codes = op.get("responses").propertyNames();
                assertThat(codes).as(name + ": Erfolgsantwort").anyMatch(c -> c.startsWith("2"));
                boolean offen = pfad.getKey().equals("/api/health") || pfad.getKey().equals("/api/auth/login");
                if (offen) {
                    assertThat(op.path("security").size()).as(name + ": ohne Anmeldung").isZero();
                } else {
                    assertThat(op.path("security").toString()).as(name + ": JWT").contains("jwt");
                    assertThat(codes).as(name + ": 401").contains("401");
                }
                if (!pfad.getKey().equals("/api/health")) {
                    assertThat(codes).as(name + ": mögliche Fehler").anyMatch(c -> c.startsWith("4"));
                }
                if (Set.of("post", "put", "patch").contains(m.getKey())) {
                    var body = op.path("requestBody").path("content");
                    assertThat(body.isEmpty()).as(name + ": Beispiel-Anfrage").isFalse();
                    String ref = body.properties().iterator().next().getValue().path("schema").path("$ref").asString("");
                    var schema = api.path("components").path("schemas").path(ref.replace("#/components/schemas/", ""));
                    for (var feld : schema.path("properties").properties()) {
                        boolean beispiel = feld.getValue().has("example") || "binary".equals(feld.getValue().path("format").asString(""));
                        assertThat(beispiel).as(name + ": Beispielwert für " + feld.getKey()).isTrue();
                    }
                }
            }
        }
        assertThat(anzahl).as("alle Routen wie im RechteVertragTest").isEqualTo(29);
    }
}
