package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Abgeschlossene Fälle sind nur lesbar (#88, ADR 0008): Schreiben unter /api/cases/:id/… ergibt 409, Lesen, Löschen
 * und Wiedereröffnen per Status bleiben möglich.
 */
@Vertragstest
class AbgeschlossenVertragTest {

    static final String NUR_LESEN = "Der Fall ist abgeschlossen und kann nur gelesen werden.";

    static String maria;

    @BeforeAll
    static void vorbereiten() {
        maria = token("maria.koch");
    }

    /** Fall mit Termin, Dokument, Formular, KFZA-Auswertung und -Entwurf; danach abgeschlossen. */
    record Befuellt(long fall, long termin, long anhang, long kfza) {}

    static Befuellt befuellterFall(String nachname) {
        long fall = neuerFall(maria, nachname);
        String c = "/api/cases/" + fall;
        long termin = post(c + "/termine", maria, Map.of("docType", "info", "datum", "2026-12-10T09:30:00.000Z"))
                .ok(201).get("id").asLong();
        long anhang = upload(c + "/attachments", maria, Map.of("docType", "info"), "a.pdf", "application/pdf",
                AttachmentsVertragTest.PDF).ok(201).get("id").asLong();
        post(c + "/documents", maria, Map.of("type", "info", "payload", Map.of("notiz", "vorher"))).ok(201);
        long kfza = post(c + "/kfza", maria, Map.of("answers", Map.of("F1", 5))).ok(201).get("id").asLong();
        send("PUT", c + "/kfza/entwurf", maria, Map.of("answers", Map.of("F1", 2))).ok(200);
        assertThat(patch(c, maria, Map.of("status", "abgeschlossen")).ok(200).get("status").asString())
                .isEqualTo("abgeschlossen");
        return new Befuellt(fall, termin, anhang, kfza);
    }

    @Test
    void schreibenErgibt409UndAendertNichts() {
        var b = befuellterFall("NurLesen");
        String c = "/api/cases/" + b.fall();

        post(c + "/documents", maria, Map.of("type", "info", "payload", Map.of("notiz", "nachher"))).fehler(409, NUR_LESEN);
        post(c + "/kfza", maria, Map.of("answers", Map.of("F1", 1))).fehler(409, NUR_LESEN);
        send("PUT", c + "/kfza/entwurf", maria, Map.of("answers", Map.of("F1", 3))).fehler(409, NUR_LESEN);
        delete(c + "/kfza/entwurf", maria).fehler(409, NUR_LESEN);
        patch(c + "/kfza/" + b.kfza() + "/massnahmen", maria, Map.of("massnahmen", Map.of())).fehler(409, NUR_LESEN);
        upload(c + "/attachments", maria, Map.of("docType", "info"), "b.pdf", "application/pdf",
                AttachmentsVertragTest.PDF).fehler(409, NUR_LESEN);
        delete(c + "/attachments/" + b.anhang(), maria).fehler(409, NUR_LESEN);
        post(c + "/termine", maria, Map.of("docType", "info", "datum", "2026-12-11T09:30:00.000Z")).fehler(409, NUR_LESEN);
        patch(c + "/termine/" + b.termin(), maria, Map.of("notiz", "x")).fehler(409, NUR_LESEN);
        delete(c + "/termine/" + b.termin(), maria).fehler(409, NUR_LESEN);
        patch(c, maria, Map.of("vorname", "Anders")).fehler(409, NUR_LESEN);
        patch(c, maria, Map.of("status", "aktiv", "vorname", "Anders")).fehler(409, NUR_LESEN);

        // Lesen geht weiter, und nichts hat sich geändert
        var f = get(c, maria).ok(200);
        assertThat(f.get("status").asString()).isEqualTo("abgeschlossen");
        assertThat(f.get("vorname").asString()).isEqualTo("Vertrag");
        assertThat(get(c + "/documents", maria).ok(200).get(0).get("payload").get("notiz").asString()).isEqualTo("vorher");
        assertThat(get(c + "/kfza", maria).ok(200).size()).isEqualTo(1);
        assertThat(get(c + "/kfza/entwurf", maria).ok(200).get("answers").get("F1").asInt()).isEqualTo(2);
        assertThat(get(c + "/termine", maria).ok(200).size()).isEqualTo(1);
        assertThat(get(c + "/attachments", maria).ok(200).size()).isEqualTo(1);
        assertThat(get(c + "/attachments/" + b.anhang() + "/download", maria).status()).isEqualTo(200);

        // Ohne Profilfelder bleibt PATCH erlaubt (leer oder nur Status)
        assertThat(patch(c, maria, Map.of()).ok(200).get("status").asString()).isEqualTo("abgeschlossen");
        assertThat(patch(c, maria, Map.of("status", "abgeschlossen")).ok(200).get("status").asString())
                .isEqualTo("abgeschlossen");
        patch(c, maria, Map.of("status", "xyz")).fehler(400, "Ungültiger Status: xyz");
    }

    @Test
    void wiederEroeffnenMachtDenFallBearbeitbar() {
        var b = befuellterFall("Wieder");
        String c = "/api/cases/" + b.fall();
        assertThat(patch(c, maria, Map.of("status", "aktiv")).ok(200).get("status").asString()).isEqualTo("aktiv");
        post(c + "/termine", maria, Map.of("docType", "info", "datum", "2026-12-11T09:30:00.000Z")).ok(201);
        send("PUT", c + "/kfza/entwurf", maria, Map.of("answers", Map.of("F1", 3))).ok(200);
        assertThat(patch(c, maria, Map.of("vorname", "Anders")).ok(200).get("vorname").asString()).isEqualTo("Anders");
        // Abschließen zusammen mit Profiländerungen ist erlaubt (der Fall ist bis dahin offen)
        var f = patch(c, maria, Map.of("status", "abgeschlossen", "interessenvertretung", List.of("gleichstellung")))
                .ok(200);
        assertThat(f.get("status").asString()).isEqualTo("abgeschlossen");
        assertThat(f.get("interessenvertretung").size()).isEqualTo(1);
    }

    @Test
    void loeschenBleibtErlaubtUndFremdeFaelleBleiben404() {
        var b = befuellterFall("LoeschenAbgeschlossen");
        String stefan = token("stefan.berger");
        long fremd = neuerFall(stefan, "FremdAbgeschlossen");
        patch("/api/cases/" + fremd, stefan, Map.of("status", "abgeschlossen")).ok(200);
        post("/api/cases/" + fremd + "/termine", maria, Map.of("docType", "info", "datum", "2026-12-11T09:30:00.000Z"))
                .fehler(404, "Fall nicht gefunden.");
        patch("/api/cases/" + fremd, maria, Map.of("vorname", "X")).fehler(404, "Fall nicht gefunden.");

        assertThat(delete("/api/cases/" + b.fall(), maria).status()).isEqualTo(204);
        assertThat(get("/api/cases/" + b.fall(), maria).status()).isEqualTo(404);
        assertThat(delete("/api/cases/" + fremd, stefan).status()).isEqualTo(204);
    }
}
