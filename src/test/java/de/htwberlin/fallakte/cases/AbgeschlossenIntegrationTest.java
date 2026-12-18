package de.htwberlin.fallakte.cases;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Abgeschlossene Fälle sind nur lesbar (#88, ADR 0008); ausführlich in AbgeschlossenVertragTest. */
class AbgeschlossenIntegrationTest extends HttpTestBasis {

    private static final String NUR_LESEN = "Der Fall ist abgeschlossen und kann nur gelesen werden.";

    private String fm;
    private String c;
    private long termin;
    private long kfza;

    @BeforeEach
    void vorbereiten() throws Exception {
        fm = token(neuerBenutzer(UserRole.fallmanager));
        long fall = anfrage("POST", "/api/cases", fm, Map.of("vorname", "A", "nachname", "B")).json().get("id").asLong();
        c = "/api/cases/" + fall;
        termin = anfrage("POST", c + "/termine", fm, Map.of("docType", "info", "datum", "2026-12-10T09:30:00.000Z"))
                .json().get("id").asLong();
        kfza = anfrage("POST", c + "/kfza", fm, Map.of("answers", Map.of("F1", 5))).json().get("id").asLong();
        anfrage("PUT", c + "/kfza/entwurf", fm, Map.of("answers", Map.of("F1", 2)));
        assertThat(anfrage("PATCH", c, fm, Map.of("status", "abgeschlossen")).status()).isEqualTo(200);
    }

    @Test
    void schreibendeRoutenErgeben409() throws Exception {
        fehler(anfrage("POST", c + "/documents", fm, Map.of("type", "info", "payload", Map.of())), 409, NUR_LESEN);
        fehler(anfrage("POST", c + "/kfza", fm, Map.of("answers", Map.of("F1", 1))), 409, NUR_LESEN);
        fehler(anfrage("PUT", c + "/kfza/entwurf", fm, Map.of("answers", Map.of("F1", 3))), 409, NUR_LESEN);
        fehler(anfrage("DELETE", c + "/kfza/entwurf", fm, null), 409, NUR_LESEN);
        fehler(anfrage("PATCH", c + "/kfza/" + kfza + "/massnahmen", fm, Map.of("massnahmen", Map.of())), 409, NUR_LESEN);
        fehler(anfrage("POST", c + "/termine", fm, Map.of("docType", "info", "datum", "2026-12-11T09:30:00.000Z")), 409,
                NUR_LESEN);
        fehler(anfrage("PATCH", c + "/termine/" + termin, fm, Map.of("notiz", "x")), 409, NUR_LESEN);
        fehler(anfrage("DELETE", c + "/termine/" + termin, fm, null), 409, NUR_LESEN);
        fehler(anfrage("PATCH", c, fm, Map.of("email", "x@example.org")), 409, NUR_LESEN);

        assertThat(anfrage("GET", c + "/kfza/entwurf", fm, null).json().get("answers").get("F1").asInt()).isEqualTo(2);
        assertThat(anfrage("GET", c + "/termine", fm, null).json().get(0).get("notiz").asString()).isEmpty();
    }

    @Test
    void wiederEroeffnenUndLoeschen() throws Exception {
        assertThat(anfrage("PATCH", c, fm, Map.of("status", "aktiv")).json().get("status").asString()).isEqualTo("aktiv");
        assertThat(anfrage("PATCH", c + "/termine/" + termin, fm, Map.of("notiz", "x")).status()).isEqualTo(200);
        anfrage("PATCH", c, fm, Map.of("status", "abgeschlossen"));
        assertThat(anfrage("DELETE", c, fm, null).status()).isEqualTo(204);
    }
}
