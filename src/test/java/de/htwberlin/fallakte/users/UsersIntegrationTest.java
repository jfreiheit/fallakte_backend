package de.htwberlin.fallakte.users;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.cases.BemCase;
import de.htwberlin.fallakte.cases.BemCaseRepository;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Benutzerverwaltung über HTTP – ergänzt {@code UsersVertragTest} um das, was nur Spring betrifft. */
class UsersIntegrationTest extends HttpTestBasis {

    @Autowired
    private BemCaseRepository cases;
    @Autowired
    private JdbcTemplate jdbc;

    private String admin;

    @BeforeEach
    void anmelden() throws Exception {
        admin = token(neuerBenutzer(UserRole.admin));
    }

    private static String name() {
        return "neu." + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void anlegenAnmeldenUndInDerListeSehen() throws Exception {
        String name = name();
        String geheim = UUID.randomUUID().toString();
        Antwort neu = anfrage("POST", "/api/users", admin, Map.of("username", name, "password", geheim, "role", "admin"));
        assertThat(neu.status()).isEqualTo(201);
        assertThat(neu.json().propertyNames()).containsExactlyInAnyOrder("id", "username", "role", "createdAt",
                "mustChangePassword");
        assertThat(neu.json().get("role").asString()).isEqualTo("fallmanager");
        assertThat(neu.body()).doesNotContain("passwordHash");
        assertThat(users.findByUsername(name).orElseThrow().getPasswordHash()).startsWith("$2b$12$");
        assertThat(login(name, geheim).status()).isEqualTo(200);

        Antwort liste = anfrage("GET", "/api/users", admin, null);
        assertThat(liste.body()).contains("\"username\":\"" + name + "\"").doesNotContain("passwordHash");
    }

    @Test
    void fallzahlUndFaelleBleibenNachDemLoeschen() throws Exception {
        Konto fm = neuerBenutzer(UserRole.fallmanager);
        Integer id = users.findByUsername(fm.name()).orElseThrow().getId();
        BemCase fall = new BemCase();
        fall.setVorname("Test");
        fall.setNachname("Verwaist");
        fall.setBerechtigtSeit("3.12.2026");
        fall.setUserId(id);
        fall = cases.save(fall);

        for (var u : anfrage("GET", "/api/users", admin, null).json()) {
            if (u.get("username").asString().equals(fm.name())) {
                assertThat(u.get("_count").get("cases").asLong()).isEqualTo(1);
            }
        }
        assertThat(anfrage("DELETE", "/api/users/" + id, admin, null).status()).isEqualTo(204);
        assertThat(jdbc.queryForObject("select \"userId\" from cases where id = ?", Integer.class, fall.getId()))
                .as("Fall bleibt, ohne Fallmanager").isNull();
    }

    @Test
    void adminKontenLassenSichNichtLoeschen() throws Exception {
        Konto anderer = neuerBenutzer(UserRole.admin);
        Integer id = users.findByUsername(anderer.name()).orElseThrow().getId();
        fehler(anfrage("DELETE", "/api/users/" + id, admin, null), 404, "Benutzer nicht gefunden.");
        assertThat(users.findById(id)).isPresent();
    }

    @Test
    void ungueltigeIdLiefert400StattAbsturz() throws Exception {
        fehler(anfrage("DELETE", "/api/users/abc", admin, null), 400, "Ungültige Anfrage.");
        fehler(anfrage("DELETE", "/api/users/99999999999", admin, null), 400, "Ungültige Anfrage.");
    }

    @Test
    void zeitstempelHatImmerDreiNachkommastellen() throws Exception {
        Konto fm = neuerBenutzer(UserRole.fallmanager);
        // Spalte ist TIMESTAMP ohne Zeitzone, Inhalt UTC – Wert als Text, damit keine lokale Zeitzone hineinspielt
        jdbc.update("update users set \"createdAt\" = '2026-01-02 03:04:05' where username = ?", fm.name());
        assertThat(anfrage("GET", "/api/users", admin, null).body())
                .contains("\"createdAt\":\"2026-01-02T03:04:05.000Z\"");
    }

    @Test
    void passwortlaengeZaehltZeichen() throws Exception {
        fehler(anfrage("POST", "/api/users", admin, Map.of("username", name(), "password", "ä".repeat(5))), 400,
                "Passwort muss mindestens 6 Zeichen haben.");
        assertThat(anfrage("POST", "/api/users", admin, Map.of("username", name(), "password", "ä".repeat(6))).status())
                .isEqualTo(201);
    }
}
