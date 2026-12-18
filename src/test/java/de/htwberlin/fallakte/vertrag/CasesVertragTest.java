package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

/** Fälle /api/cases – nur Fallmanager, nur eigene Fälle. */
@Vertragstest
class CasesVertragTest {

    static final Set<String> FALL = felder("id", "vorname", "nachname", "status", "berechtigtSeit", "letzteAktivitaet",
            "abteilung", "firma", "sektor", "email", "interessenvertretung", "userId", "createdAt", "updatedAt");

    static String maria;
    static String stefan;
    static long mariaId;
    static long stefanFall;

    @BeforeAll
    static void vorbereiten() {
        maria = token("maria.koch");
        stefan = token("stefan.berger");
        mariaId = benutzerId(maria);
        stefanFall = get("/api/cases", stefan).ok(200).get(0).get("id").asLong();
    }

    static void istFall(JsonNode f) {
        assertThat(schluessel(f)).isEqualTo(FALL);
        istZeitstempel(f, "createdAt");
        istZeitstempel(f, "updatedAt");
        assertThat(f.get("interessenvertretung").isArray()).isTrue();
    }

    @Test
    void listeEnthaeltNurEigeneFaelleNachIdSortiert() {
        var liste = get("/api/cases", maria).ok(200);
        assertThat(liste.isArray()).isTrue();
        assertThat(liste.size()).isGreaterThan(0);
        var ids = new ArrayList<Long>();
        for (var f : liste) {
            istFall(f);
            assertThat(f.get("userId").asLong()).isEqualTo(mariaId);
            ids.add(f.get("id").asLong());
        }
        assertThat(ids).isSorted().doesNotContain(stefanFall);
    }

    @Test
    void anlegenMitStandardwerten() {
        var f = post("/api/cases", maria, Map.of("vorname", "Vera", "nachname", "Vertrag")).ok(201);
        istFall(f);
        assertThat(f.get("vorname").asString()).isEqualTo("Vera");
        assertThat(f.get("nachname").asString()).isEqualTo("Vertrag");
        assertThat(f.get("status").asString()).isEqualTo("offen");
        // Datum wie toLocaleDateString('de-DE'): ohne führende Nullen, z. B. 3.12.2026
        assertThat(f.get("berechtigtSeit").asString()).matches("^[1-9]\\d?\\.[1-9]\\d?\\.\\d{4}$");
        assertThat(f.get("letzteAktivitaet").asString()).isEqualTo("gerade eben");
        for (String leer : List.of("abteilung", "firma", "sektor", "email")) {
            assertThat(f.get(leer).asString()).as(leer).isEmpty();
        }
        assertThat(f.get("interessenvertretung").size()).isZero();
        assertThat(f.get("userId").asLong()).isEqualTo(mariaId);
    }

    @Test
    void anlegenMitAllenFeldern() {
        var f = post("/api/cases", maria, map(
                Map.entry("vorname", "Jana"), Map.entry("nachname", "Voll"), Map.entry("status", "aktiv"),
                Map.entry("berechtigtSeit", "01.02.2025"), Map.entry("letzteAktivitaet", "gestern"),
                Map.entry("abteilung", "IT"), Map.entry("firma", "Firma GmbH"), Map.entry("sektor", "energie"),
                Map.entry("email", "jana@example.org"),
                Map.entry("interessenvertretung", List.of("betriebsrat", "schwerbehinderung")),
                Map.entry("userId", 999999))).ok(201);
        istFall(f);
        assertThat(f.get("status").asString()).isEqualTo("aktiv");
        assertThat(f.get("berechtigtSeit").asString()).isEqualTo("01.02.2025");
        assertThat(f.get("letzteAktivitaet").asString()).isEqualTo("gestern");
        assertThat(f.get("firma").asString()).isEqualTo("Firma GmbH");
        assertThat(f.get("email").asString()).isEqualTo("jana@example.org");
        assertThat(f.get("interessenvertretung")).isEqualTo(JSON.readTree("[\"betriebsrat\",\"schwerbehinderung\"]"));
        assertThat(f.get("userId").asLong()).as("userId kommt immer aus dem Token").isEqualTo(mariaId);
    }

    @Test
    void anlegenPrueftEingaben() {
        String m = "Vorname und Nachname sind erforderlich.";
        post("/api/cases", maria, Map.of()).fehler(400, m);
        post("/api/cases", maria, Map.of("vorname", "A")).fehler(400, m);
        post("/api/cases", maria, Map.of("vorname", "", "nachname", "B")).fehler(400, m);
        post("/api/cases", maria, Map.of("vorname", "A", "nachname", "B", "status", "xyz"))
                .fehler(400, "Ungültiger Status: xyz");
        post("/api/cases", maria, Map.of("vorname", "A", "nachname", "B", "interessenvertretung", List.of("foo")))
                .fehler(400, "Ungültige Interessenvertretung: foo");
        post("/api/cases", maria, Map.of("vorname", "A", "nachname", "B",
                "interessenvertretung", List.of("betriebsrat", "foo")))
                .fehler(400, "Ungültige Interessenvertretung: betriebsrat,foo");
        post("/api/cases", maria, Map.of("vorname", "A", "nachname", "B", "interessenvertretung", "betriebsrat"))
                .fehler(400, "Ungültige Interessenvertretung: betriebsrat");
    }

    @Test
    void einzelnerFallMitFormularenUndKfza() {
        long id = neuerFall(maria, "Einzeln");
        var f = get("/api/cases/" + id, maria).ok(200);
        var erwartet = new java.util.TreeSet<>(FALL);
        erwartet.addAll(List.of("documents", "kfzaAssessments"));
        assertThat(schluessel(f)).isEqualTo(erwartet);
        assertThat(f.get("documents").isArray()).isTrue();
        assertThat(f.get("kfzaAssessments").isArray()).isTrue();
    }

    @Test
    void fremdeUndUnbekannteFaelleLiefern404() {
        String m = "Fall nicht gefunden.";
        get("/api/cases/" + stefanFall, maria).fehler(404, m);
        get("/api/cases/999999", maria).fehler(404, m);
        patch("/api/cases/" + stefanFall, maria, Map.of("vorname", "X")).fehler(404, m);
        delete("/api/cases/" + stefanFall, maria).fehler(404, m);
        assertThat(get("/api/cases/" + stefanFall, stefan).status()).as("Fall von Stefan unverändert").isEqualTo(200);
    }

    @Test
    void aendernNurErlaubteFelder() throws InterruptedException {
        var vorher = post("/api/cases", maria, Map.of("vorname", "Alt", "nachname", "Fall", "letzteAktivitaet", "gestern")).ok(201);
        long id = vorher.get("id").asLong();
        Thread.sleep(5);
        var f = patch("/api/cases/" + id, maria, map(
                Map.entry("vorname", "Neu"), Map.entry("status", "abgeschlossen"),
                Map.entry("interessenvertretung", List.of("gleichstellung")),
                Map.entry("userId", 999999), Map.entry("letzteAktivitaet", "nie"), Map.entry("id", 1))).ok(200);
        istFall(f);
        assertThat(f.get("id").asLong()).isEqualTo(id);
        assertThat(f.get("vorname").asString()).isEqualTo("Neu");
        assertThat(f.get("nachname").asString()).isEqualTo("Fall");
        assertThat(f.get("status").asString()).isEqualTo("abgeschlossen");
        assertThat(f.get("interessenvertretung")).isEqualTo(JSON.readTree("[\"gleichstellung\"]"));
        assertThat(f.get("userId").asLong()).isEqualTo(mariaId);
        assertThat(f.get("letzteAktivitaet").asString()).as("nicht per PATCH änderbar").isEqualTo("gestern");
        assertThat(f.get("createdAt").asString()).isEqualTo(vorher.get("createdAt").asString());
        assertThat(f.get("updatedAt").asString()).isNotEqualTo(vorher.get("updatedAt").asString());

        patch("/api/cases/" + id, maria, Map.of("status", "xyz")).fehler(400, "Ungültiger Status: xyz");
        patch("/api/cases/" + id, maria, Map.of("interessenvertretung", List.of("foo")))
                .fehler(400, "Ungültige Interessenvertretung: foo");
        assertThat(patch("/api/cases/" + id, maria, Map.of()).ok(200).get("vorname").asString()).isEqualTo("Neu");
    }

    @Test
    void loeschen() {
        long id = neuerFall(maria, "Loeschen");
        var r = delete("/api/cases/" + id, maria);
        assertThat(r.status()).isEqualTo(204);
        assertThat(r.bytes()).isEmpty();
        get("/api/cases/" + id, maria).fehler(404, "Fall nicht gefunden.");
        delete("/api/cases/" + id, maria).fehler(404, "Fall nicht gefunden.");
    }
}
