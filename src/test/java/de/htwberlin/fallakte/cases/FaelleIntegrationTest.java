package de.htwberlin.fallakte.cases;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.documents.FormDocument;
import de.htwberlin.fallakte.documents.FormDocumentRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Fälle über HTTP – ergänzt {@code CasesVertragTest} um Details, die nur Spring betreffen. */
class FaelleIntegrationTest extends HttpTestBasis {

    @Autowired
    private FormDocumentRepository dokumente;
    @Autowired
    private JdbcTemplate jdbc;

    private String fm;

    @BeforeEach
    void anmelden() throws Exception {
        fm = token(neuerBenutzer(UserRole.fallmanager));
    }

    private long neuerFall() throws Exception {
        Antwort a = anfrage("POST", "/api/cases", fm, Map.of("vorname", "Test", "nachname", "Fall"));
        assertThat(a.status()).as(a.body()).isEqualTo(201);
        return a.json().get("id").asLong();
    }

    @Test
    void detailEnthaeltFormularInhaltAlsEchtesJson() throws Exception {
        long id = neuerFall();
        dokumente.save(new FormDocument((int) id, "anschreiben", "{\"betreff\": \"Einladung\", \"zahl\": 3}"));
        Antwort a = anfrage("GET", "/api/cases/" + id, fm, null);
        assertThat(a.status()).isEqualTo(200);
        var doc = a.json().get("documents").get(0);
        assertThat(doc.get("payload").get("betreff").asString()).isEqualTo("Einladung");
        assertThat(doc.get("payload").get("zahl").asInt()).isEqualTo(3);
        assertThat(a.json().get("vorname").asString()).as("Fallfelder auf oberster Ebene").isEqualTo("Test");
        assertThat(a.json().has("fall")).isFalse();
    }

    @Test
    void loeschenEntferntAuchFormulare() throws Exception {
        long id = neuerFall();
        dokumente.save(new FormDocument((int) id, "anschreiben", "{}"));
        assertThat(anfrage("DELETE", "/api/cases/" + id, fm, null).status()).isEqualTo(204);
        assertThat(jdbc.queryForObject("select count(*) from form_documents where \"caseId\" = ?", Long.class, id))
                .isZero();
    }

    @Test
    void falscheTypenLiefern400StattAbsturz() throws Exception {
        fehler(anfrage("POST", "/api/cases", fm, Map.of("vorname", 5, "nachname", "B")), 400, "Ungültige Anfrage.");
        long id = neuerFall();
        fehler(anfrage("PATCH", "/api/cases/" + id, fm, Map.of("firma", List.of("x"))), 400, "Ungültige Anfrage.");
        fehler(anfrage("GET", "/api/cases/abc", fm, null), 400, "Ungültige Anfrage.");
        fehler(anfrage("PATCH", "/api/cases/" + id, fm, Map.of("status", "")), 400, "Ungültiger Status: ");
        assertThat(anfrage("GET", "/api/cases/" + id, fm, null).json().get("firma").asString())
                .as("fehlgeschlagene Änderung hinterlässt nichts").isEmpty();
    }

    @Test
    void fehlertexteWieInJavaScript() throws Exception {
        fehler(anfrage("POST", "/api/cases", fm, Map.of("vorname", "A", "nachname", "B", "status", 5)), 400,
                "Ungültiger Status: 5");
        fehler(anfrage("POST", "/api/cases", fm, Map.of("vorname", "A", "nachname", "B",
                "interessenvertretung", Map.of("a", 1))), 400, "Ungültige Interessenvertretung: [object Object]");
        long id = neuerFall();
        fehler(anfrage("PATCH", "/api/cases/" + id, fm, "{\"interessenvertretung\": null}"), 400,
                "Ungültige Interessenvertretung: null");
    }

    @Test
    void altdatenOhneInteressenvertretung() throws Exception {
        long id = neuerFall();
        jdbc.update("update cases set interessenvertretung = null where id = ?", id);
        Antwort a = anfrage("GET", "/api/cases/" + id, fm, null);
        assertThat(a.status()).isEqualTo(200);
        assertThat(a.json().get("interessenvertretung").isNull()).isTrue();
    }

    @Test
    void faelleOhneFallmanagerSiehtNiemand() throws Exception {
        long id = neuerFall();
        jdbc.update("update cases set \"userId\" = null where id = ?", id);
        fehler(anfrage("GET", "/api/cases/" + id, fm, null), 404, "Fall nicht gefunden.");
    }
}
