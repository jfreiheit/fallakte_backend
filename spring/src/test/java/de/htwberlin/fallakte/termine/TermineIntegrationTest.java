package de.htwberlin.fallakte.termine;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Termine über HTTP – ergänzt {@code TermineVertragTest} um Details, die nur Spring betreffen. */
class TermineIntegrationTest extends HttpTestBasis {

    private String fm;
    private String pfad;

    @BeforeEach
    void vorbereiten() throws Exception {
        fm = token(neuerBenutzer(UserRole.fallmanager));
        long fall = anfrage("POST", "/api/cases", fm, Map.of("vorname", "T", "nachname", "T")).json().get("id").asLong();
        pfad = "/api/cases/" + fall + "/termine";
    }

    @Test
    void uhrzeitOhneZoneIstDeutscheZeit() throws Exception {
        Antwort a = anfrage("POST", pfad, fm, Map.of("docType", "info", "datum", "2026-12-10T10:00"));
        assertThat(a.status()).isEqualTo(201);
        assertThat(a.json().get("datum").asString()).isEqualTo("2026-12-10T09:00:00.000Z");
    }

    @Test
    void nullAlsStatusOderDatumIstUngueltig() throws Exception {
        fehler(anfrage("POST", pfad, fm, "{\"docType\":\"info\",\"datum\":\"2026-12-10\",\"status\":null}"), 400,
                "Ungültiger Status: null");
        long id = anfrage("POST", pfad, fm, Map.of("docType", "info", "datum", "2026-12-10")).json().get("id").asLong();
        fehler(anfrage("PATCH", pfad + "/" + id, fm, "{\"datum\":null}"), 400,
                "Feld \"datum\" muss ein gültiges Datum sein.");
        fehler(anfrage("PATCH", pfad + "/" + id, fm, Map.of("notiz", 5)), 400, "Ungültige Anfrage.");
        assertThat(anfrage("GET", pfad, fm, null).json().get(0).get("datum").asString())
                .as("unverändert").isEqualTo("2026-12-10T00:00:00.000Z");
    }

    @Test
    void schrittMussTextSein() throws Exception {
        fehler(anfrage("POST", pfad, fm, Map.of("docType", 5, "datum", "2026-12-10")), 400, "Ungültiger Schritt: 5");
        fehler(anfrage("POST", pfad, fm, "{\"docType\":null,\"datum\":\"2026-12-10\"}"), 400, "Ungültiger Schritt: null");
    }

    @Test
    void leererFilterZeigtAlle() throws Exception {
        anfrage("POST", pfad, fm, Map.of("docType", "info", "datum", "2026-12-10"));
        anfrage("POST", pfad, fm, Map.of("docType", "kfza", "datum", "2026-12-11"));
        assertThat(anfrage("GET", pfad + "?docType=", fm, null).json().size()).isEqualTo(2);
    }
}
