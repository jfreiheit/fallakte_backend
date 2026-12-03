package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Termine /api/cases/:caseId/termine. */
@Vertragstest
class TermineVertragTest {

    static String maria;
    static long stefanFall;

    @BeforeAll
    static void vorbereiten() {
        maria = token("maria.koch");
        stefanFall = neuerFall(token("stefan.berger"), "FremdTermin");
    }

    static String termine(long fall) {
        return "/api/cases/" + fall + "/termine";
    }

    @Test
    void anlegenMitStandardwerten() {
        long fall = neuerFall(maria, "Termin");
        var t = post(termine(fall), maria, Map.of("docType", "info", "datum", "2026-12-10T09:30:00.000Z")).ok(201);
        assertThat(schluessel(t)).isEqualTo(felder("id", "caseId", "docType", "datum", "status", "notiz", "createdAt", "updatedAt"));
        assertThat(t.get("caseId").asLong()).isEqualTo(fall);
        assertThat(t.get("docType").asString()).isEqualTo("info");
        assertThat(t.get("datum").asString()).isEqualTo("2026-12-10T09:30:00.000Z");
        assertThat(t.get("status").asString()).isEqualTo("geplant");
        assertThat(t.get("notiz").asString()).isEmpty();
        istZeitstempel(t, "createdAt");
        istZeitstempel(t, "updatedAt");
    }

    @Test
    void datumWirdWieJavaScriptNachUtcUmgerechnet() {
        long fall = neuerFall(maria, "TerminDatum");
        assertThat(post(termine(fall), maria, Map.of("docType", "analyse", "datum", "2026-12-10")).ok(201)
                .get("datum").asString()).as("reines Datum = Mitternacht UTC").isEqualTo("2026-12-10T00:00:00.000Z");
        assertThat(post(termine(fall), maria, Map.of("docType", "analyse", "datum", "2026-12-10T10:00:00+01:00")).ok(201)
                .get("datum").asString()).isEqualTo("2026-12-10T09:00:00.000Z");
        assertThat(post(termine(fall), maria, Map.of("docType", "analyse", "datum", "2026-12-10T10:00:00.5Z")).ok(201)
                .get("datum").asString()).isEqualTo("2026-12-10T10:00:00.500Z");
    }

    @Test
    void anlegenMitAllenFeldernUndFilter() {
        long fall = neuerFall(maria, "TerminFilter");
        post(termine(fall), maria, Map.of("docType", "kfza", "datum", "2026-12-20T08:00:00.000Z")).ok(201);
        var t = post(termine(fall), maria, Map.of("docType", "info", "datum", "2026-12-01T08:00:00.000Z",
                "status", "durchgefuehrt", "notiz", "Erstgespräch")).ok(201);
        assertThat(t.get("status").asString()).isEqualTo("durchgefuehrt");
        assertThat(t.get("notiz").asString()).isEqualTo("Erstgespräch");
        post(termine(fall), maria, Map.of("docType", "info", "datum", "2026-12-15T08:00:00.000Z")).ok(201);

        var alle = get(termine(fall), maria).ok(200);
        var daten = new ArrayList<String>();
        alle.forEach(x -> daten.add(x.get("datum").asString()));
        assertThat(daten).as("nach Datum aufsteigend").hasSize(3).isSorted();

        var info = get(termine(fall) + "?docType=info", maria).ok(200);
        assertThat(info.size()).isEqualTo(2);
        info.forEach(x -> assertThat(x.get("docType").asString()).isEqualTo("info"));
        assertThat(get(termine(fall) + "?docType=beendigung", maria).ok(200).size()).isZero();
    }

    @Test
    void anlegenPrueftEingaben() {
        long fall = neuerFall(maria, "TerminPruef");
        post(termine(fall), maria, Map.of("docType", "xyz", "datum", "2026-12-10")).fehler(400, "Ungültiger Schritt: xyz");
        post(termine(fall), maria, Map.of("datum", "2026-12-10")).fehler(400, "Ungültiger Schritt: undefined");
        String m = "Feld \"datum\" ist erforderlich und muss ein gültiges Datum sein.";
        post(termine(fall), maria, Map.of("docType", "info")).fehler(400, m);
        post(termine(fall), maria, Map.of("docType", "info", "datum", "")).fehler(400, m);
        post(termine(fall), maria, Map.of("docType", "info", "datum", "kein Datum")).fehler(400, m);
        post(termine(fall), maria, Map.of("docType", "info", "datum", "2026-12-10", "status", "xyz"))
                .fehler(400, "Ungültiger Status: xyz");
    }

    @Test
    void fremderFallWirdVorDenEingabenGeprueft() {
        String m = "Fall nicht gefunden.";
        get(termine(stefanFall), maria).fehler(404, m);
        post(termine(stefanFall), maria, Map.of()).fehler(404, m);
        patch(termine(stefanFall) + "/1", maria, Map.of()).fehler(404, m);
        delete(termine(stefanFall) + "/1", maria).fehler(404, m);
    }

    @Test
    void aendernUndLoeschen() throws InterruptedException {
        long fall = neuerFall(maria, "TerminAendern");
        long anderer = neuerFall(maria, "TerminAnderer");
        var t = post(termine(fall), maria, Map.of("docType", "info", "datum", "2026-12-10T09:30:00.000Z")).ok(201);
        long id = t.get("id").asLong();

        Thread.sleep(5);
        var n = patch(termine(fall) + "/" + id, maria, Map.of("status", "durchgefuehrt", "notiz", "erledigt",
                "datum", "2026-12-11T10:00:00.000Z", "docType", "kfza")).ok(200);
        assertThat(n.get("status").asString()).isEqualTo("durchgefuehrt");
        assertThat(n.get("notiz").asString()).isEqualTo("erledigt");
        assertThat(n.get("datum").asString()).isEqualTo("2026-12-11T10:00:00.000Z");
        assertThat(n.get("docType").asString()).as("Schritt nicht änderbar").isEqualTo("info");
        assertThat(n.get("updatedAt").asString()).isNotEqualTo(t.get("updatedAt").asString());

        patch(termine(fall) + "/" + id, maria, Map.of("datum", "kein Datum"))
                .fehler(400, "Feld \"datum\" muss ein gültiges Datum sein.");
        patch(termine(fall) + "/" + id, maria, Map.of("status", "xyz")).fehler(400, "Ungültiger Status: xyz");
        patch(termine(anderer) + "/" + id, maria, Map.of("notiz", "x")).fehler(404, "Termin nicht gefunden.");
        patch(termine(fall) + "/999999", maria, Map.of("notiz", "x")).fehler(404, "Termin nicht gefunden.");
        delete(termine(anderer) + "/" + id, maria).fehler(404, "Termin nicht gefunden.");

        var r = delete(termine(fall) + "/" + id, maria);
        assertThat(r.status()).isEqualTo(204);
        assertThat(r.bytes()).isEmpty();
        delete(termine(fall) + "/" + id, maria).fehler(404, "Termin nicht gefunden.");
    }
}
