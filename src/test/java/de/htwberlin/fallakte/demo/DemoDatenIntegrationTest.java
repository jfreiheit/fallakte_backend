package de.htwberlin.fallakte.demo;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;

/**
 * Profil {@code dev} mit eigener, leerer Datenbank (eigener Spring-Kontext → eigener Container). Die Passwörter sind
 * Zufallswerte je Testlauf und kommen wie im Betrieb über {@code SEED_*} herein.
 */
@ActiveProfiles("dev")
class DemoDatenIntegrationTest extends HttpTestBasis {

    // Einmal je Testlauf erzeugt (${random.uuid} ergäbe bei jedem Auflösen einen neuen Wert)
    private static final String adminPasswort = UUID.randomUUID().toString();
    private static final String fallmanagerPasswort = UUID.randomUUID().toString();

    @DynamicPropertySource
    static void passwoerter(DynamicPropertyRegistry r) {
        r.add("SEED_ADMIN_PASSWORD", () -> adminPasswort);
        r.add("SEED_FALLMANAGER_PASSWORD", () -> fallmanagerPasswort);
    }

    @Autowired
    private DemoDaten demo;

    @Test
    void leereDatenbankWirdWieSeedTsBefuellt() throws Exception {
        assertThat(adminPasswort).isNotEqualTo(fallmanagerPasswort);
        String maria = anmelden("maria.koch", fallmanagerPasswort);
        String stefan = anmelden("stefan.berger", fallmanagerPasswort);
        String admin = anmelden("admin", adminPasswort);

        assertThat(namen(anfrage("GET", "/api/cases", maria, null).json()))
                .containsExactly("Anna Becker", "Thomas Weber", "Sarah Müller", "Klaus Hoffmann");
        assertThat(namen(anfrage("GET", "/api/cases", stefan, null).json()))
                .containsExactly("Petra Schmidt", "Marco Fischer", "Julia Wagner", "Rainer Braun");

        JsonNode anna = anfrage("GET", "/api/cases", maria, null).json().get(0);
        assertThat(anna.get("status").asString()).isEqualTo("aktiv");
        assertThat(anna.get("berechtigtSeit").asString()).isEqualTo("12.03.2024");
        assertThat(anna.get("letzteAktivitaet").asString()).isEqualTo("gestern");
        assertThat(anna.get("abteilung").asString()).isEqualTo("Vertrieb");
        assertThat(anna.get("firma").asString()).isEqualTo("Musterbetrieb GmbH");
        assertThat(anna.get("sektor").asString()).isEqualTo("energie");
        assertThat(anna.get("email").asString()).isEmpty();
        assertThat(anna.get("interessenvertretung").size()).isZero();

        JsonNode fm = anfrage("GET", "/api/users", admin, null).json();
        assertThat(fm.size()).isEqualTo(2);
        for (JsonNode u : fm) {
            assertThat(u.get("_count").get("cases").asInt()).isEqualTo(4);
        }
    }

    @Test
    void zweiterLaufLegtNichtsDoppeltAn() {
        long benutzer = users.count();
        assertThat(demo.befuellen()).isFalse();
        assertThat(users.count()).isEqualTo(benutzer);
    }

    private String anmelden(String name, String passwort) throws Exception {
        Antwort a = login(name, passwort);
        assertThat(a.status()).as(name + ": " + a.body()).isEqualTo(200);
        return a.json().get("token").asString();
    }

    private static List<String> namen(JsonNode faelle) {
        var n = new ArrayList<String>();
        faelle.forEach(f -> n.add(f.get("vorname").asString() + " " + f.get("nachname").asString()));
        return n;
    }
}
