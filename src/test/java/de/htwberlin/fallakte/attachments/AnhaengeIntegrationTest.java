package de.htwberlin.fallakte.attachments;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;

/**
 * Anhänge über HTTP – ergänzt {@code AttachmentsVertragTest} um das, was man nur von innen sieht: Dateien im
 * Upload-Verzeichnis, Bestandsdaten aus dem Express-Backend und Schutz vor Path-Traversal.
 */
class AnhaengeIntegrationTest extends HttpTestBasis {

    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();
    private static final byte[] PDF = "%PDF-1.4\n% Test\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);

    @Autowired
    private Environment env;
    @Autowired
    private UploadAblage ablage;
    @Autowired
    private AttachmentRepository anhaenge;

    private String fm;
    private int fall;
    private String pfad;

    @BeforeEach
    void vorbereiten() throws Exception {
        fm = token(neuerBenutzer(UserRole.fallmanager));
        fall = anfrage("POST", "/api/cases", fm, Map.of("vorname", "A", "nachname", "A")).json().get("id").asInt();
        pfad = "/api/cases/" + fall + "/attachments";
    }

    /** „Fertig, wenn“ aus #24: Dateien, die das Express-Backend abgelegt hat, sind abrufbar. */
    @Test
    void bestandsdateiAusExpressIstAbrufbar() throws Exception {
        String name = UUID.randomUUID() + ".pdf";
        Path ordner = Files.createDirectories(ablage.wurzel().resolve(String.valueOf(fall)));
        Files.write(ordner.resolve(name), PDF);
        int id = anhaenge.saveAndFlush(new Attachment(fall, "info", "Alt.pdf", name, "application/pdf", PDF.length)).getId();

        HttpResponse<byte[]> r = roh("GET", pfad + "/" + id + "/download", fm, null, null);
        assertThat(r.statusCode()).isEqualTo(200);
        assertThat(r.body()).isEqualTo(PDF);
        assertThat(anfrage("GET", pfad, fm, null).json().get(0).get("filename").asString()).isEqualTo("Alt.pdf");
    }

    @Test
    void manipulierterDateinameFuehrtNichtAusDemOrdner() throws Exception {
        Path geheim = Files.writeString(ablage.wurzel().resolve("geheim-" + UUID.randomUUID() + ".pdf"), "geheim");
        for (String name : List.of("../" + geheim.getFileName(), "../../etc/passwd", "/etc/passwd", "a/../../x")) {
            int id = anhaenge.saveAndFlush(new Attachment(fall, "info", "x.pdf", name,
                    "application/pdf", 1)).getId();
            fehler(anfrage("GET", pfad + "/" + id + "/download", fm, null), 404, "Datei nicht mehr vorhanden.");
            assertThat(anfrage("DELETE", pfad + "/" + id, fm, null).status()).isEqualTo(204);
        }
        assertThat(geheim).as("Datei außerhalb des Fallordners unangetastet").hasContent("geheim");
    }

    @Test
    void hochladenLegtZufaelligenNamenAnUndLoeschenEntferntDatei() throws Exception {
        HttpResponse<byte[]> r = upload(fm, "info", "../../böse.pdf", "application/pdf", PDF);
        assertThat(r.statusCode()).isEqualTo(201);
        int id = JSON.readTree(r.body()).get("id").asInt();
        assertThat(JSON.readTree(r.body()).get("filename").asString()).isEqualTo("../../böse.pdf");

        List<Path> dateien = dateienDesFalls();
        assertThat(dateien).hasSize(1);
        assertThat(dateien.getFirst().getFileName().toString()).matches("[0-9a-f-]{36}\\.pdf");
        assertThat(dateien.getFirst()).hasBinaryContent(PDF);
        assertThat(anhaenge.findById(id).orElseThrow().getStoredName()).isEqualTo(dateien.getFirst().getFileName().toString());

        assertThat(anfrage("DELETE", pfad + "/" + id, fm, null).status()).isEqualTo(204);
        assertThat(dateienDesFalls()).isEmpty();
    }

    @Test
    void fehlerHinterlassenKeineDateien() throws Exception {
        assertThat(upload(fm, "anschreiben", "a.pdf", "application/pdf", PDF).statusCode()).isEqualTo(400);
        assertThat(upload(fm, "info", "a.txt", "text/plain", PDF).statusCode()).isEqualTo(400);
        assertThat(upload(fm, "info", "a.pdf", "application/pdf", new byte[20 * 1024 * 1024]).statusCode()).isEqualTo(400);
        assertThat(dateienDesFalls()).isEmpty();
        assertThat(anfrage("GET", pfad, fm, null).json().size()).isZero();
    }

    @Test
    void fehlendeDateiAufDerPlatteErgibt404() throws Exception {
        int id = JSON.readTree(upload(fm, "info", "a.pdf", "application/pdf", PDF).body()).get("id").asInt();
        Files.delete(dateienDesFalls().getFirst());
        fehler(anfrage("GET", pfad + "/" + id + "/download", fm, null), 404, "Datei nicht mehr vorhanden.");
        assertThat(anfrage("DELETE", pfad + "/" + id, fm, null).status()).as("Löschen geht trotzdem").isEqualTo(204);
    }

    /** Rolle und Fall werden geprüft, bevor der Upload gelesen wird. */
    @Test
    void rechteVorGroesse() throws Exception {
        byte[] zuGross = new byte[20 * 1024 * 1024];
        String admin = token(neuerBenutzer(UserRole.admin));
        assertThat(upload(admin, "info", "a.pdf", "application/pdf", zuGross).statusCode()).isEqualTo(403);
        String fremd = token(neuerBenutzer(UserRole.fallmanager));
        HttpResponse<byte[]> r = upload(fremd, "info", "a.pdf", "application/pdf", zuGross);
        assertThat(r.statusCode()).isEqualTo(404);
        assertThat(new String(r.body(), StandardCharsets.UTF_8)).isEqualTo("{\"error\":\"Fall nicht gefunden.\"}");
    }

    /** Auch deutlich zu große Dateien bekommen die Meldung statt eines Verbindungsabbruchs. */
    @Test
    void vielZuGrosseDateiBekommtFehlermeldung() throws Exception {
        HttpResponse<byte[]> r = upload(fm, "info", "riesig.pdf", "application/pdf", new byte[40 * 1024 * 1024]);
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(new String(r.body(), StandardCharsets.UTF_8)).isEqualTo("{\"error\":\"Datei ist zu groß (max. 20 MB).\"}");
    }

    @Test
    void langerDateinameWirdAuf255ZeichenGekuerzt() throws Exception {
        String name = "ä".repeat(300) + ".pdf";
        HttpResponse<byte[]> r = upload(fm, "info", name, "application/pdf", PDF);
        assertThat(r.statusCode()).as(new String(r.body(), StandardCharsets.UTF_8)).isEqualTo(201);
        assertThat(JSON.readTree(r.body()).get("filename").asString()).isEqualTo("ä".repeat(255));
    }

    @Test
    void ohneMultipartFehltDieDatei() throws Exception {
        fehler(anfrage("POST", pfad, fm, Map.of("docType", "info")), 400, "Feld \"file\" ist erforderlich.");
        fehler(anfrage("POST", pfad, fm, null), 400, "Feld \"file\" ist erforderlich.");
    }

    @Test
    void leereDateiIstErlaubt() throws Exception {
        HttpResponse<byte[]> r = upload(fm, "info", "leer.pdf", "application/pdf", new byte[0]);
        assertThat(r.statusCode()).isEqualTo(201);
        assertThat(JSON.readTree(r.body()).get("size").asInt()).isZero();
    }

    @Test
    void kaputterMultipartInhaltErgibt400() throws Exception {
        HttpResponse<byte[]> r = roh("POST", pfad, fm, "multipart/form-data; boundary=xyz",
                "--xyz\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.pdf\"\r\n\r\nabc".getBytes(StandardCharsets.UTF_8));
        assertThat(r.statusCode()).isEqualTo(400);
        assertThat(new String(r.body(), StandardCharsets.UTF_8)).isEqualTo("{\"error\":\"Datei-Upload fehlgeschlagen.\"}");
    }

    /** #79: Mit dem Fall verschwinden auch seine Dateien; andere Fälle bleiben unberührt. */
    @Test
    void fallLoeschenEntferntSeineDateien() throws Exception {
        assertThat(upload(fm, "info", "a.pdf", "application/pdf", PDF).statusCode()).isEqualTo(201);
        assertThat(upload(fm, "analyse", "b.pdf", "application/pdf", PDF).statusCode()).isEqualTo(201);
        int anderer = anfrage("POST", "/api/cases", fm, Map.of("vorname", "B", "nachname", "B")).json().get("id").asInt();
        Path andererOrdner = Files.createDirectories(ablage.wurzel().resolve(String.valueOf(anderer)));
        Files.write(andererOrdner.resolve(UUID.randomUUID() + ".pdf"), PDF);
        Path ordner = ablage.wurzel().resolve(String.valueOf(fall));
        assertThat(ordner).isDirectory();

        assertThat(anfrage("DELETE", "/api/cases/" + fall, fm, null).status()).isEqualTo(204);

        assertThat(ordner).doesNotExist();
        assertThat(andererOrdner).as("Ordner des anderen Falls").isDirectory();
        try (Stream<Path> s = Files.list(andererOrdner)) {
            assertThat(s.count()).isEqualTo(1);
        }
    }

    @Test
    void fallOhneDateienLaesstSichLoeschen() throws Exception {
        assertThat(ablage.wurzel().resolve(String.valueOf(fall))).doesNotExist();
        assertThat(anfrage("DELETE", "/api/cases/" + fall, fm, null).status()).isEqualTo(204);
    }

    @Test
    void fremderFallBehaeltSeineDateien() throws Exception {
        assertThat(upload(fm, "info", "a.pdf", "application/pdf", PDF).statusCode()).isEqualTo(201);
        String fremd = token(neuerBenutzer(UserRole.fallmanager));
        fehler(anfrage("DELETE", "/api/cases/" + fall, fremd, null), 404, "Fall nicht gefunden.");
        assertThat(dateienDesFalls()).hasSize(1);
    }

    /** #88: Ein abgeschlossener Fall nimmt keine Datei an und gibt keine her; Herunterladen geht weiter. */
    @Test
    void abgeschlossenerFallIstNurLesbar() throws Exception {
        int id = JSON.readTree(upload(fm, "info", "a.pdf", "application/pdf", PDF).body()).get("id").asInt();
        anfrage("PATCH", "/api/cases/" + fall, fm, Map.of("status", "abgeschlossen"));
        String meldung = "Der Fall ist abgeschlossen und kann nur gelesen werden.";

        HttpResponse<byte[]> r = upload(fm, "info", "b.pdf", "application/pdf", PDF);
        assertThat(r.statusCode()).isEqualTo(409);
        fehler(anfrage("DELETE", pfad + "/" + id, fm, null), 409, meldung);
        assertThat(dateienDesFalls()).as("keine neue Datei, keine gelöscht").hasSize(1);
        assertThat(anhaenge.findAll().stream().filter(a -> a.getCaseId() == fall)).hasSize(1);
        assertThat(roh("GET", pfad + "/" + id + "/download", fm, null, null).statusCode()).isEqualTo(200);
    }

    private List<Path> dateienDesFalls() throws Exception {
        Path ordner = ablage.wurzel().resolve(String.valueOf(fall));
        if (!Files.isDirectory(ordner)) {
            return List.of();
        }
        try (Stream<Path> s = Files.list(ordner)) {
            return s.toList();
        }
    }

    private HttpResponse<byte[]> upload(String token, String docType, String dateiname, String typ, byte[] inhalt)
            throws Exception {
        String grenze = "----test" + UUID.randomUUID();
        var out = new ByteArrayOutputStream();
        out.writeBytes(("--" + grenze + "\r\nContent-Disposition: form-data; name=\"docType\"\r\n\r\n" + docType
                + "\r\n--" + grenze + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + dateiname
                + "\"\r\nContent-Type: " + typ + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.writeBytes(inhalt);
        out.writeBytes(("\r\n--" + grenze + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return roh("POST", pfad, token, "multipart/form-data; boundary=" + grenze, out.toByteArray());
    }

    private HttpResponse<byte[]> roh(String methode, String p, String token, String typ, byte[] body) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://localhost:" + env.getRequiredProperty("local.server.port") + p))
                .header("Authorization", "Bearer " + token);
        if (typ != null) {
            b.header("Content-Type", typ);
        }
        b.method(methode, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        return CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }
}
