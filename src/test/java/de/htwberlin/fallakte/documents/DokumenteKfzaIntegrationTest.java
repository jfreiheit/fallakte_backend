package de.htwberlin.fallakte.documents;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Formulare und KFZA über HTTP – ergänzt die Vertragstests um Details, die nur Spring betreffen. */
class DokumenteKfzaIntegrationTest extends HttpTestBasis {

    private String fm;
    private long fall;

    @BeforeEach
    void vorbereiten() throws Exception {
        fm = token(neuerBenutzer(UserRole.fallmanager));
        fall = anfrage("POST", "/api/cases", fm, Map.of("vorname", "D", "nachname", "K")).json().get("id").asLong();
    }

    @Test
    void formularinhaltBleibtNachDemLesenAusDerDatenbankGleich() throws Exception {
        var payload = JSON.readTree("{\"text\":\"Grüße \\\"zitiert\\\" \\\\ €\",\"leer\":{},\"liste\":[1.5,null,false]}");
        anfrage("POST", "/api/cases/" + fall + "/documents", fm, Map.of("type", "info", "payload", payload));
        var gelesen = anfrage("GET", "/api/cases/" + fall + "/documents", fm, null).json().get(0).get("payload");
        assertThat(gelesen).isEqualTo(payload);
        var imFall = anfrage("GET", "/api/cases/" + fall, fm, null).json().get("documents").get(0).get("payload");
        assertThat(imFall).isEqualTo(payload);
    }

    @Test
    void payloadDarfAuchKeinObjektSein() throws Exception {
        Antwort a = anfrage("POST", "/api/cases/" + fall + "/documents", fm, Map.of("type", "info", "payload", "nur Text"));
        assertThat(a.status()).isEqualTo(201);
        assertThat(a.json().get("payload").asString()).isEqualTo("nur Text");
    }

    @Test
    void speichernAktualisiertDenFallAuchWennSchonGeradeEben() throws Exception {
        String vorher = anfrage("GET", "/api/cases/" + fall, fm, null).json().get("updatedAt").asString();
        Thread.sleep(5);
        anfrage("POST", "/api/cases/" + fall + "/kfza", fm, Map.of("answers", Map.of()));
        var f = anfrage("GET", "/api/cases/" + fall, fm, null).json();
        assertThat(f.get("letzteAktivitaet").asString()).isEqualTo("gerade eben");
        assertThat(f.get("updatedAt").asString()).isNotEqualTo(vorher);
    }

    @Test
    void kfzaAntwortenDuerfenAuchEinArraySein() throws Exception {
        Antwort a = anfrage("POST", "/api/cases/" + fall + "/kfza", fm, Map.of("answers", List.of(1, 2)));
        assertThat(a.status()).isEqualTo(201);
        assertThat(a.json().get("answers")).isEqualTo(JSON.readTree("[1,2]"));
    }

    @Test
    void falscheTypenLiefern400StattAbsturz() throws Exception {
        fehler(anfrage("POST", "/api/cases/" + fall + "/documents", fm, Map.of("type", 5)), 400, "Ungültige Anfrage.");
        fehler(anfrage("POST", "/api/cases/" + fall + "/kfza", fm, Map.of("answers", Map.of(), "criticalCount", 1.5)),
                400, "Ungültige Anfrage.");
        fehler(anfrage("POST", "/api/cases/" + fall + "/kfza", fm, Map.of("answers", Map.of(), "sektor", 3)),
                400, "Ungültige Anfrage.");
        assertThat(anfrage("GET", "/api/cases/" + fall + "/kfza", fm, null).json().size())
                .as("nichts gespeichert").isZero();
    }
}
