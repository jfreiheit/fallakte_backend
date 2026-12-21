package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Benutzerverwaltung /api/users (nur Admin). */
@Vertragstest
class UsersVertragTest {

    static String admin;
    static String maria;

    @BeforeAll
    static void vorbereiten() {
        admin = token("admin");
        maria = token("maria.koch");
    }

    @Test
    void nurAdminDarfBenutzerVerwalten() {
        get("/api/users", maria).fehler(403, "Keine Berechtigung.");
        post("/api/users", maria, Map.of("username", "x", "password", zufallsPasswort(8))).fehler(403, "Keine Berechtigung.");
        delete("/api/users/1", maria).fehler(403, "Keine Berechtigung.");
    }

    @Test
    void adminDarfKeineFaelleSehen() {
        get("/api/cases", admin).fehler(403, "Keine Berechtigung.");
        get("/api/cases/1/documents", admin).fehler(403, "Keine Berechtigung.");
    }

    @Test
    void listeEnthaeltNurFallmanagerSortiertMitFallzahl() {
        var liste = get("/api/users", admin).ok(200);
        assertThat(liste.isArray()).isTrue();
        var namen = new ArrayList<String>();
        for (var u : liste) {
            assertThat(schluessel(u)).isEqualTo(felder("id", "username", "role", "createdAt", PFLICHTWECHSEL, "_count"));
            assertThat(schluessel(u.get("_count"))).isEqualTo(felder("cases"));
            assertThat(u.get("_count").get("cases").isIntegralNumber()).isTrue();
            assertThat(u.get("role").asString()).isEqualTo("fallmanager");
            istZeitstempel(u, "createdAt");
            namen.add(u.get("username").asString());
        }
        assertThat(namen).contains("maria.koch", "stefan.berger").doesNotContain("admin").isSorted();
    }

    @Test
    void anlegenPruefenUndLoeschen() {
        String pw = zufallsPasswort(6);
        String m = "Benutzername und Passwort sind erforderlich.";
        post("/api/users", admin, Map.of()).fehler(400, m);
        post("/api/users", admin, Map.of("username", "vertrag.neu")).fehler(400, m);
        post("/api/users", admin, Map.of("username", "vertrag.neu", "password", zufallsPasswort(5)))
                .fehler(400, "Passwort muss mindestens 6 Zeichen haben.");

        var neu = post("/api/users", admin, Map.of("username", "vertrag.neu", "password", pw, "role", "admin")).ok(201);
        assertThat(schluessel(neu)).isEqualTo(felder("id", "username", "role", "createdAt", PFLICHTWECHSEL));
        assertThat(neu.get(PFLICHTWECHSEL).asBoolean()).as("Startpasswort").isTrue();
        assertThat(neu.get("username").asString()).isEqualTo("vertrag.neu");
        assertThat(neu.get("role").asString()).as("Rolle ist immer fallmanager").isEqualTo("fallmanager");
        istZeitstempel(neu, "createdAt");
        long id = neu.get("id").asLong();

        assertThat(Api.anmelden("vertrag.neu", pw).get("user").get("id").asLong()).isEqualTo(id);
        post("/api/users", admin, Map.of("username", "vertrag.neu", "password", pw))
                .fehler(409, "Benutzername bereits vergeben.");

        var r = delete("/api/users/" + id, admin);
        assertThat(r.status()).isEqualTo(204);
        assertThat(r.bytes()).isEmpty();
        delete("/api/users/" + id, admin).fehler(404, "Benutzer nicht gefunden.");
    }

    @Test
    void loeschenEinesFallmanagersBehaeltSeineFaelle() {
        String pw = zufallsPasswort(10);
        long id = post("/api/users", admin, Map.of("username", "vertrag.weg", "password", pw)).ok(201).get("id").asLong();
        String neuesPw = zufallsPasswort(16);
        post("/api/auth/change-password", token2("vertrag.weg", pw),
                Map.of("currentPassword", pw, "newPassword", neuesPw)).ok(200);
        String weg = token2("vertrag.weg", neuesPw);
        long fall = neuerFall(weg, "Verwaist");
        var u = findeBenutzer("vertrag.weg");
        assertThat(u.get("_count").get("cases").asInt()).isEqualTo(1);
        assertThat(delete("/api/users/" + id, admin).status()).isEqualTo(204);
        // Fall existiert weiter (userId = null) – sichtbar für niemanden, aber nicht gelöscht
        assertThat(fall).isPositive();
    }

    private static String token2(String benutzer, String pw) {
        return Api.anmelden(benutzer, pw).get("token").asString();
    }

    private static tools.jackson.databind.JsonNode findeBenutzer(String name) {
        for (var u : get("/api/users", admin).ok(200)) {
            if (u.get("username").asString().equals(name)) {
                return u;
            }
        }
        throw new AssertionError("Benutzer " + name + " fehlt");
    }
}
