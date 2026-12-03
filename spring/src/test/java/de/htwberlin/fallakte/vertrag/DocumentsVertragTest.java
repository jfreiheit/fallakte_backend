package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Formulare /api/cases/:caseId/documents. */
@Vertragstest
class DocumentsVertragTest {

    static String maria;
    static String stefan;
    static long stefanFall;

    @BeforeAll
    static void vorbereiten() {
        maria = token("maria.koch");
        stefan = token("stefan.berger");
        stefanFall = neuerFall(stefan, "Fremd");
    }

    @Test
    void speichernUndAuflisten() throws InterruptedException {
        long fall = post("/api/cases", maria, Map.of("vorname", "D", "nachname", "Doku", "letzteAktivitaet", "gestern"))
                .ok(201).get("id").asLong();
        assertThat(get("/api/cases/" + fall + "/documents", maria).ok(200).size()).isZero();

        var payload = JSON.readTree("{\"text\":\"Grüße\",\"zahl\":3,\"liste\":[1,{\"a\":null}],\"ja\":true}");
        var d1 = post("/api/cases/" + fall + "/documents", maria, Map.of("type", "info", "payload", payload)).ok(201);
        assertThat(schluessel(d1)).isEqualTo(felder("id", "caseId", "type", "payload", "createdAt", "updatedAt"));
        assertThat(d1.get("caseId").asLong()).isEqualTo(fall);
        assertThat(d1.get("type").asString()).isEqualTo("info");
        assertThat(d1.get("payload")).isEqualTo(payload);
        istZeitstempel(d1, "createdAt");
        istZeitstempel(d1, "updatedAt");

        Thread.sleep(5);
        var d2 = post("/api/cases/" + fall + "/documents", maria, Map.of("type", "analyse")).ok(201);
        assertThat(d2.get("payload")).as("Standard-Payload").isEqualTo(JSON.readTree("{}"));

        var liste = get("/api/cases/" + fall + "/documents", maria).ok(200);
        assertThat(liste.size()).isEqualTo(2);
        assertThat(liste.get(0).get("id").asLong()).as("neuestes zuerst (updatedAt absteigend)").isEqualTo(d2.get("id").asLong());

        var f = get("/api/cases/" + fall, maria).ok(200);
        assertThat(f.get("letzteAktivitaet").asString()).isEqualTo("gerade eben");
        assertThat(f.get("documents").size()).isEqualTo(2);
    }

    @Test
    void typIstPflichtUndWirdVorDemFallGeprueft() {
        long fall = neuerFall(maria, "Typ");
        String m = "Feld \"type\" ist erforderlich.";
        post("/api/cases/" + fall + "/documents", maria, Map.of()).fehler(400, m);
        post("/api/cases/" + fall + "/documents", maria, Map.of("type", "")).fehler(400, m);
        post("/api/cases/" + stefanFall + "/documents", maria, Map.of()).fehler(400, m);
    }

    @Test
    void fremderFallLiefert404() {
        get("/api/cases/" + stefanFall + "/documents", maria).fehler(404, "Fall nicht gefunden.");
        post("/api/cases/" + stefanFall + "/documents", maria, Map.of("type", "info")).fehler(404, "Fall nicht gefunden.");
        post("/api/cases/999999/documents", maria, Map.of("type", "info")).fehler(404, "Fall nicht gefunden.");
    }
}
