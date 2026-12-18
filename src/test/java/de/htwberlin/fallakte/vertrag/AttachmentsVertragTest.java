package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Datei-Anhänge /api/cases/:caseId/attachments. */
@Vertragstest
class AttachmentsVertragTest {

    static final byte[] PDF = "%PDF-1.4\n% Vertragstest\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    static String maria;
    static long stefanFall;

    @BeforeAll
    static void vorbereiten() {
        maria = token("maria.koch");
        stefanFall = neuerFall(token("stefan.berger"), "FremdAnhang");
    }

    static String anhaenge(long fall) {
        return "/api/cases/" + fall + "/attachments";
    }

    @Test
    void hochladenAuflistenHerunterladenLoeschen() throws InterruptedException {
        long fall = post("/api/cases", maria, Map.of("vorname", "A", "nachname", "Anhang", "letzteAktivitaet", "gestern"))
                .ok(201).get("id").asLong();
        var a = upload(anhaenge(fall), maria, Map.of("docType", "info"), "Bericht Test (1).pdf", "application/pdf", PDF).ok(201);
        assertThat(schluessel(a)).isEqualTo(felder("id", "caseId", "docType", "filename", "mimeType", "size", "uploadedAt"));
        assertThat(a.get("caseId").asLong()).isEqualTo(fall);
        assertThat(a.get("docType").asString()).isEqualTo("info");
        assertThat(a.get("filename").asString()).isEqualTo("Bericht Test (1).pdf");
        assertThat(a.get("mimeType").asString()).isEqualTo("application/pdf");
        assertThat(a.get("size").asLong()).isEqualTo(PDF.length);
        istZeitstempel(a, "uploadedAt");
        long id = a.get("id").asLong();
        assertThat(get("/api/cases/" + fall, maria).ok(200).get("letzteAktivitaet").asString()).isEqualTo("gerade eben");

        Thread.sleep(5);
        var b = upload(anhaenge(fall), maria, Map.of("docType", "analyse"), "plan.docx", DOCX, new byte[] {1, 2, 3}).ok(201);
        var liste = get(anhaenge(fall), maria).ok(200);
        assertThat(liste.size()).isEqualTo(2);
        assertThat(liste.get(0).get("id").asLong()).as("neueste zuerst").isEqualTo(b.get("id").asLong());
        assertThat(schluessel(liste.get(0))).isEqualTo(schluessel(a));
        var info = get(anhaenge(fall) + "?docType=info", maria).ok(200);
        assertThat(info.size()).isEqualTo(1);
        assertThat(info.get(0).get("id").asLong()).isEqualTo(id);

        var d = get(anhaenge(fall) + "/" + id + "/download", maria);
        assertThat(d.status()).isEqualTo(200);
        assertThat(d.header("Content-Type")).startsWith("application/pdf");
        assertThat(d.header("Content-Disposition")).isEqualTo("attachment; filename*=UTF-8''Bericht%20Test%20(1).pdf");
        assertThat(d.bytes()).isEqualTo(PDF);

        var r = delete(anhaenge(fall) + "/" + id, maria);
        assertThat(r.status()).isEqualTo(204);
        assertThat(r.bytes()).isEmpty();
        delete(anhaenge(fall) + "/" + id, maria).fehler(404, "Dokument nicht gefunden.");
        get(anhaenge(fall) + "/" + id + "/download", maria).fehler(404, "Dokument nicht gefunden.");
    }

    /** Umlaute und ß im Dateinamen bleiben erhalten (Bug #64). */
    @Test
    void umlauteImDateinamenBleibenErhalten() {
        long fall = neuerFall(maria, "AnhangUmlaut");
        var a = upload(anhaenge(fall), maria, Map.of("docType", "info"), "Ärztlicher Bericht Groß.pdf", "application/pdf", PDF).ok(201);
        assertThat(a.get("filename").asString()).isEqualTo("Ärztlicher Bericht Groß.pdf");
        assertThat(get(anhaenge(fall), maria).ok(200).get(0).get("filename").asString()).isEqualTo("Ärztlicher Bericht Groß.pdf");
        var d = get(anhaenge(fall) + "/" + a.get("id").asLong() + "/download", maria);
        assertThat(d.header("Content-Disposition"))
                .isEqualTo("attachment; filename*=UTF-8''%C3%84rztlicher%20Bericht%20Gro%C3%9F.pdf");
    }

    @Test
    void wordFormateSindErlaubt() {
        long fall = neuerFall(maria, "AnhangWord");
        upload(anhaenge(fall), maria, Map.of("docType", "vereinbarung"), "alt.doc", "application/msword", new byte[] {7}).ok(201);
        upload(anhaenge(fall), maria, Map.of("docType", "kfza"), "neu.docx", DOCX, new byte[] {7}).ok(201);
    }

    @Test
    void hochladenPrueftEingaben() {
        long fall = neuerFall(maria, "AnhangPruef");
        upload(anhaenge(fall), maria, Map.of("docType", "info"), null, null, null)
                .fehler(400, "Feld \"file\" ist erforderlich.");
        upload(anhaenge(fall), maria, Map.of("docType", "info"), "notiz.txt", "text/plain", new byte[] {1})
                .fehler(400, "Nur Word- (.doc, .docx) und PDF-Dateien sind erlaubt.");
        upload(anhaenge(fall), maria, Map.of("docType", "anschreiben"), "a.pdf", "application/pdf", PDF)
                .fehler(400, "Ungültiger Schritt: anschreiben");
        upload(anhaenge(fall), maria, Map.of(), "a.pdf", "application/pdf", PDF)
                .fehler(400, "Ungültiger Schritt: undefined");
        upload(anhaenge(fall), maria, Map.of("docType", "info"), "gross.pdf", "application/pdf", new byte[20 * 1024 * 1024 + 1])
                .fehler(400, "Datei ist zu groß (max. 20 MB).");
        assertThat(get(anhaenge(fall), maria).ok(200).size()).as("nichts gespeichert").isZero();
    }

    /** Grenze wie bei Express (multer/busboy): erlaubt sind Dateien <em>unter</em> 20 MiB, genau 20 MiB nicht. */
    @Test
    void grenzeLiegtKnappUnter20Mb() {
        long fall = neuerFall(maria, "AnhangGrenze");
        var a = upload(anhaenge(fall), maria, Map.of("docType", "info"), "grenze.pdf", "application/pdf",
                new byte[20 * 1024 * 1024 - 1]).ok(201);
        assertThat(a.get("size").asLong()).isEqualTo(20L * 1024 * 1024 - 1);
        delete(anhaenge(fall) + "/" + a.get("id").asLong(), maria);
        upload(anhaenge(fall), maria, Map.of("docType", "info"), "genau.pdf", "application/pdf", new byte[20 * 1024 * 1024])
                .fehler(400, "Datei ist zu groß (max. 20 MB).");
    }

    @Test
    void fremdeFaelleUndAnhaengeLiefern404() {
        long fall = neuerFall(maria, "AnhangFremd");
        long anderer = neuerFall(maria, "AnhangAnderer");
        long id = upload(anhaenge(fall), maria, Map.of("docType", "info"), "a.pdf", "application/pdf", PDF).ok(201).get("id").asLong();

        String m = "Fall nicht gefunden.";
        get(anhaenge(stefanFall), maria).fehler(404, m);
        upload(anhaenge(stefanFall), maria, Map.of("docType", "info"), "a.pdf", "application/pdf", PDF).fehler(404, m);
        get(anhaenge(stefanFall) + "/" + id + "/download", maria).fehler(404, m);
        delete(anhaenge(stefanFall) + "/" + id, maria).fehler(404, m);

        get(anhaenge(anderer) + "/" + id + "/download", maria).fehler(404, "Dokument nicht gefunden.");
        delete(anhaenge(anderer) + "/" + id, maria).fehler(404, "Dokument nicht gefunden.");
        get(anhaenge(fall) + "/999999/download", maria).fehler(404, "Dokument nicht gefunden.");
    }
}
