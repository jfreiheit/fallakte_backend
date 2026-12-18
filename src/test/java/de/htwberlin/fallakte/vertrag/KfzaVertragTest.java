package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** KFZA-Auswertungen /api/cases/:caseId/kfza. */
@Vertragstest
class KfzaVertragTest {

    /** Felder einer Auswertung; {@code massnahmen} und {@code updatedAt} seit #83 */
    static final java.util.Set<String> FELDER = felder("id", "caseId", "sektor", "answers", "customBelastungen",
            "criticalCount", "totalQuestions", "createdAt", "massnahmen", "updatedAt");

    static String maria;
    static long stefanFall;

    @BeforeAll
    static void vorbereiten() {
        maria = token("maria.koch");
        stefanFall = neuerFall(token("stefan.berger"), "FremdKfza");
    }

    @Test
    void speichernMitStandardwertenUndAuflisten() throws InterruptedException {
        long fall = post("/api/cases", maria, Map.of("vorname", "K", "nachname", "Kfza", "letzteAktivitaet", "gestern"))
                .ok(201).get("id").asLong();
        var k1 = post("/api/cases/" + fall + "/kfza", maria, Map.of("answers", Map.of("F1", 4))).ok(201);
        assertThat(schluessel(k1)).isEqualTo(FELDER);
        assertThat(k1.get("caseId").asLong()).isEqualTo(fall);
        assertThat(k1.get("sektor").asString()).isEmpty();
        assertThat(k1.get("answers")).isEqualTo(JSON.readTree("{\"F1\":4}"));
        assertThat(k1.get("customBelastungen")).isEqualTo(JSON.readTree("[]"));
        assertThat(k1.get("criticalCount").asInt()).isZero();
        assertThat(k1.get("totalQuestions").asInt()).isZero();
        istZeitstempel(k1, "createdAt");
        istZeitstempel(k1, "updatedAt");
        assertThat(k1.get("massnahmen")).isEqualTo(JSON.readTree("{}"));

        Thread.sleep(5);
        var belastungen = JSON.readTree("[{\"text\":\"Lärm\",\"stufe\":2}]");
        var k2 = post("/api/cases/" + fall + "/kfza", maria, map(
                Map.entry("sektor", "energie"), Map.entry("answers", Map.of("F1", 1, "F2", 5)),
                Map.entry("customBelastungen", belastungen), Map.entry("criticalCount", 3),
                Map.entry("totalQuestions", 26))).ok(201);
        assertThat(k2.get("sektor").asString()).isEqualTo("energie");
        assertThat(k2.get("customBelastungen")).isEqualTo(belastungen);
        assertThat(k2.get("criticalCount").asInt()).isEqualTo(3);
        assertThat(k2.get("totalQuestions").asInt()).isEqualTo(26);

        var liste = get("/api/cases/" + fall + "/kfza", maria).ok(200);
        assertThat(liste.size()).isEqualTo(2);
        assertThat(liste.get(0).get("id").asLong()).as("neueste zuerst").isEqualTo(k2.get("id").asLong());
        var f = get("/api/cases/" + fall, maria).ok(200);
        assertThat(f.get("letzteAktivitaet").asString()).isEqualTo("gerade eben");
        assertThat(f.get("kfzaAssessments").size()).isEqualTo(2);
    }

    @Test
    void antwortenSindPflichtUndWerdenVorDemFallGeprueft() {
        long fall = neuerFall(maria, "KfzaPflicht");
        String m = "Feld \"answers\" ist erforderlich.";
        post("/api/cases/" + fall + "/kfza", maria, Map.of()).fehler(400, m);
        post("/api/cases/" + fall + "/kfza", maria, Map.of("answers", "text")).fehler(400, m);
        post("/api/cases/" + fall + "/kfza", maria, Map.of("answers", 5)).fehler(400, m);
        post("/api/cases/" + stefanFall + "/kfza", maria, Map.of()).fehler(400, m);
    }

    @Test
    void fremderFallLiefert404() {
        get("/api/cases/" + stefanFall + "/kfza", maria).fehler(404, "Fall nicht gefunden.");
        post("/api/cases/" + stefanFall + "/kfza", maria, Map.of("answers", Map.of())).fehler(404, "Fall nicht gefunden.");
    }

    // ----- Entwurf und Maßnahmen (#83) -------------------------------------------------------------------

    @Test
    void entwurfAnlegenErsetzenAbschliessen() {
        long fall = post("/api/cases", maria, Map.of("vorname", "E", "nachname", "Entwurf", "letzteAktivitaet", "gestern"))
                .ok(201).get("id").asLong();
        String pfad = "/api/cases/" + fall + "/kfza/entwurf";
        assertThat(get(pfad, maria).status()).as("ohne Entwurf").isEqualTo(204);

        var e1 = send("PUT", pfad, maria, Map.of("answers", Map.of("F1", 2))).ok(200);
        assertThat(schluessel(e1)).isEqualTo(FELDER);
        assertThat(e1.get("answers")).isEqualTo(JSON.readTree("{\"F1\":2}"));
        var e2 = send("PUT", pfad, maria, map(Map.entry("answers", Map.of("F1", 3, "F2", 5)),
                Map.entry("sektor", "gala"), Map.entry("massnahmen", Map.of("F2", Map.of("vereinbart", true, "titel", "Pausen")))))
                .ok(200);
        assertThat(e2.get("id").asLong()).as("derselbe Entwurf").isEqualTo(e1.get("id").asLong());
        assertThat(e2.get("massnahmen")).isEqualTo(JSON.readTree("{\"F2\":{\"vereinbart\":true,\"titel\":\"Pausen\"}}"));
        assertThat(get(pfad, maria).ok(200).get("sektor").asString()).isEqualTo("gala");

        assertThat(get("/api/cases/" + fall + "/kfza", maria).ok(200).size()).as("Entwurf nicht in der Liste").isZero();
        var f = get("/api/cases/" + fall, maria).ok(200);
        assertThat(f.get("kfzaAssessments").size()).as("Entwurf nicht in der Fallakte").isZero();
        assertThat(f.get("letzteAktivitaet").asString()).as("Entwurf ändert die Aktivität nicht").isEqualTo("gestern");

        var k = post("/api/cases/" + fall + "/kfza", maria, map(Map.entry("answers", Map.of("F1", 3)),
                Map.entry("massnahmen", Map.of("F1", Map.of("vereinbart", false))))).ok(201);
        assertThat(k.get("massnahmen")).isEqualTo(JSON.readTree("{\"F1\":{\"vereinbart\":false}}"));
        assertThat(get(pfad, maria).status()).as("Abschließen löscht den Entwurf").isEqualTo(204);
        assertThat(get("/api/cases/" + fall + "/kfza", maria).ok(200).size()).isEqualTo(1);
    }

    @Test
    void entwurfVerwerfen() {
        long fall = neuerFall(maria, "Verwerfen");
        String pfad = "/api/cases/" + fall + "/kfza/entwurf";
        assertThat(delete(pfad, maria).status()).as("ohne Entwurf").isEqualTo(204);
        send("PUT", pfad, maria, Map.of()).ok(200);
        assertThat(delete(pfad, maria).status()).isEqualTo(204);
        assertThat(get(pfad, maria).status()).isEqualTo(204);
    }

    @Test
    void massnahmenNachtragen() {
        long fall = post("/api/cases", maria, Map.of("vorname", "M", "nachname", "Massnahmen", "letzteAktivitaet", "gestern"))
                .ok(201).get("id").asLong();
        var k = post("/api/cases/" + fall + "/kfza", maria, Map.of("answers", Map.of("F1", 5))).ok(201);
        String pfad = "/api/cases/" + fall + "/kfza/" + k.get("id").asLong() + "/massnahmen";
        var m = JSON.readTree("{\"F1\":{\"vereinbart\":true,\"titel\":\"Neue Aufgaben\"}}");
        var g = patch(pfad, maria, Map.of("massnahmen", m)).ok(200);
        assertThat(g.get("massnahmen")).isEqualTo(m);
        assertThat(g.get("answers")).as("Antworten unverändert").isEqualTo(JSON.readTree("{\"F1\":5}"));
        assertThat(g.get("createdAt").asString()).isEqualTo(k.get("createdAt").asString());
        assertThat(get("/api/cases/" + fall + "/kfza", maria).ok(200).get(0).get("massnahmen")).isEqualTo(m);

        patch("/api/cases/" + fall + "/kfza/999999/massnahmen", maria, Map.of("massnahmen", Map.of()))
                .fehler(404, "KFZA-Auswertung nicht gefunden.");
        var e = send("PUT", "/api/cases/" + fall + "/kfza/entwurf", maria, Map.of()).ok(200);
        patch("/api/cases/" + fall + "/kfza/" + e.get("id").asLong() + "/massnahmen", maria, Map.of("massnahmen", Map.of()))
                .fehler(404, "KFZA-Auswertung nicht gefunden.");
    }

    @Test
    void ungueltigeMassnahmenLiefern400() {
        long fall = neuerFall(maria, "Ungueltig");
        long id = post("/api/cases/" + fall + "/kfza", maria, Map.of("answers", Map.of())).ok(201).get("id").asLong();
        String pfad = "/api/cases/" + fall + "/kfza/" + id + "/massnahmen";
        String m = "Ungültige Maßnahmen.";
        patch(pfad, maria, Map.of()).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", "text")).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", Map.of("X1", Map.of()))).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", Map.of("F1", "ja"))).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", Map.of("F1", Map.of("vereinbart", "ja")))).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", Map.of("F1", Map.of("titel", "x".repeat(501))))).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", Map.of("F1", Map.of("andere", 1)))).fehler(400, m);
        send("PUT", "/api/cases/" + fall + "/kfza/entwurf", maria, Map.of("massnahmen", 5)).fehler(400, m);
        post("/api/cases/" + fall + "/kfza", maria, Map.of("answers", Map.of(), "massnahmen", List.of())).fehler(400, m);
        patch(pfad, maria, Map.of("massnahmen", Map.of("F1", Map.of("titel", "x".repeat(500))))).ok(200);
    }

    @Test
    void entwurfFremderFallLiefert404() {
        get("/api/cases/" + stefanFall + "/kfza/entwurf", maria).fehler(404, "Fall nicht gefunden.");
        send("PUT", "/api/cases/" + stefanFall + "/kfza/entwurf", maria, Map.of()).fehler(404, "Fall nicht gefunden.");
        delete("/api/cases/" + stefanFall + "/kfza/entwurf", maria).fehler(404, "Fall nicht gefunden.");
    }
}
