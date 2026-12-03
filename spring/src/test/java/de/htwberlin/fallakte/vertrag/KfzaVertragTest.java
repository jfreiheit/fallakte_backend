package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** KFZA-Auswertungen /api/cases/:caseId/kfza. */
@Vertragstest
class KfzaVertragTest {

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
        assertThat(schluessel(k1)).isEqualTo(felder("id", "caseId", "sektor", "answers", "customBelastungen",
                "criticalCount", "totalQuestions", "createdAt"));
        assertThat(k1.get("caseId").asLong()).isEqualTo(fall);
        assertThat(k1.get("sektor").asString()).isEmpty();
        assertThat(k1.get("answers")).isEqualTo(JSON.readTree("{\"F1\":4}"));
        assertThat(k1.get("customBelastungen")).isEqualTo(JSON.readTree("[]"));
        assertThat(k1.get("criticalCount").asInt()).isZero();
        assertThat(k1.get("totalQuestions").asInt()).isZero();
        istZeitstempel(k1, "createdAt");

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
}
