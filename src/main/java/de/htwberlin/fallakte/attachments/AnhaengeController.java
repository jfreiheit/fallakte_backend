package de.htwberlin.fallakte.attachments;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.cases.BemCase;
import de.htwberlin.fallakte.cases.FallZugriff;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.JsWerte;
import jakarta.servlet.http.HttpServletRequest;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.multipart.MultipartHttpServletRequest;

/**
 * Word- und PDF-Dokumente je BEM-Schritt eines eigenen Falls ({@code /api/cases/:caseId/attachments}).
 *
 * <p>Prüfreihenfolge beim Hochladen wie beim Express-Backend: Fall (404), Größe, Dateityp, Feld {@code file},
 * Schritt (alle 400). Der Upload wird erst nach der Fallprüfung gelesen ({@code resolve-lazily}); die Datei wird erst
 * gespeichert, wenn alles gültig ist. Die Größengrenze (unter 20 MiB) setzt Spring beim Lesen durch, die Meldung
 * kommt aus {@code FehlerBehandlung}.
 */
@RestController
@RequestMapping("/api/cases/{caseId}/attachments")
public class AnhaengeController {

    /** BEM-Schritte, denen Dokumente zugeordnet werden können. */
    static final Set<String> SCHRITTE = Set.of("info", "analyse", "massnahmen", "beendigung", "kfza", "vereinbarung");
    /** Erlaubte MIME-Typen und die Endung des gespeicherten Dateinamens. */
    static final Map<String, String> TYPEN = Map.of(
            "application/pdf", ".pdf",
            "application/msword", ".doc",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document", ".docx");
    static final String TYP_UNGUELTIG = "Nur Word- (.doc, .docx) und PDF-Dateien sind erlaubt.";
    static final String DATEI_FEHLT = "Feld \"file\" ist erforderlich.";
    static final String NICHT_GEFUNDEN = "Dokument nicht gefunden.";
    static final String DATEI_WEG = "Datei nicht mehr vorhanden.";
    /** Längster gespeicherter Anzeigename (wie {@code slice(0, 255)} bei Express). */
    static final int MAX_NAME = 255;

    private final AttachmentRepository anhaenge;
    private final UploadAblage ablage;
    private final FallZugriff zugriff;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param anhaenge Dokumente
     * @param ablage Upload-Verzeichnis
     * @param zugriff Prüfung der Fallzugehörigkeit
     */
    public AnhaengeController(AttachmentRepository anhaenge, UploadAblage ablage, FallZugriff zugriff) {
        this.anhaenge = anhaenge;
        this.ablage = ablage;
        this.zugriff = zugriff;
    }

    /**
     * Listet die hochgeladenen Dateien eines Falls, wahlweise nur für einen BEM-Schritt ({@code docType}).
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param docType optional: nur Dokumente dieses Schritts (leer = alle)
     * @return Dokumente, neueste zuerst
     * @throws ApiFehler 404 bei fremdem oder unbekanntem Fall
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Anhang> liste(TokenInhalt angemeldet, @PathVariable int caseId,
            @RequestParam(required = false) String docType) {
        zugriff.eigenerFall(caseId, angemeldet);
        List<Attachment> liste = docType == null || docType.isEmpty()
                ? anhaenge.findByCaseIdOrderByUploadedAtDesc(caseId)
                : anhaenge.findByCaseIdAndDocTypeOrderByUploadedAtDesc(caseId, docType);
        return liste.stream().map(Anhang::von).toList();
    }

    /**
     * Lädt ein Dokument hoch ({@code multipart/form-data} mit {@code file} und {@code docType}) und vermerkt am Fall
     * „gerade eben“ als letzte Aktivität.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param anfrage die Anfrage; ohne Multipart-Inhalt fehlt die Datei
     * @return das neue Dokument (201)
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall (zuerst), 400 bei zu großer Datei, falschem Typ, fehlender Datei oder
     *         ungültigem Schritt
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "multipart/form-data",
            schema = @Schema(implementation = Anfragen.Upload.class)))
    @PostMapping
    @Transactional
    public ResponseEntity<Anhang> hochladen(TokenInhalt angemeldet, @PathVariable int caseId,
            HttpServletRequest anfrage) {
        BemCase fall = zugriff.bearbeitbarerFall(caseId, angemeldet);
        MultipartFile datei = null;
        String schritt = null;
        if (anfrage instanceof MultipartHttpServletRequest multipart) {
            datei = multipart.getFile("file"); // liest den Upload; zu groß → MaxUploadSizeExceededException
            schritt = multipart.getParameter("docType");
        }
        if (datei != null && !TYPEN.containsKey(datei.getContentType())) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, TYP_UNGUELTIG);
        }
        if (datei == null) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, DATEI_FEHLT);
        }
        if (schritt == null || !SCHRITTE.contains(schritt)) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, "Ungültiger Schritt: " + (schritt == null ? "undefined" : schritt));
        }

        String gespeichert;
        try {
            gespeichert = ablage.speichern(caseId, TYPEN.get(datei.getContentType()), datei.getInputStream());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        try {
            var a = anhaenge.saveAndFlush(new Attachment(caseId, schritt, anzeigename(datei), gespeichert,
                    datei.getContentType(), Math.toIntExact(datei.getSize())));
            fall.aktivitaetVermerken();
            nachAbbruch(() -> ablage.loeschen(caseId, gespeichert));
            return ResponseEntity.status(HttpStatus.CREATED).body(Anhang.von(a));
        } catch (RuntimeException e) {
            ablage.loeschen(caseId, gespeichert);
            throw e;
        }
    }

    /**
     * Lädt eine hochgeladene Datei herunter (Originalname im Header {@code Content-Disposition}).
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param id Dokument-ID
     * @return die Datei mit gespeichertem MIME-Typ und {@code Content-Disposition: attachment; filename*=UTF-8''…}
     * @throws ApiFehler 404 bei fremdem Fall, Dokument eines anderen Falls oder fehlender Datei
     */
    @GetMapping("/{id}/download")
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> herunterladen(TokenInhalt angemeldet, @PathVariable int caseId,
            @PathVariable int id) {
        Attachment a = eigenesDokument(angemeldet, caseId, id, false);
        Path datei = ablage.datei(caseId, a.getStoredName())
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, DATEI_WEG));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(a.getMimeType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename*=UTF-8''" + JsWerte.encodeURIComponent(a.getFilename()))
                .body(new FileSystemResource(datei));
    }

    /**
     * Löscht Datensatz und Datei; die Datei erst, wenn das Löschen in der Datenbank feststeht.
     *
     * @param angemeldet Fallmanager
     * @param caseId Fall-ID
     * @param id Dokument-ID
     * @return 204 ohne Inhalt
     * @throws ApiFehler 409 bei abgeschlossenem Fall (#88); 404 bei fremdem Fall oder Dokument eines anderen Falls
     */
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> loeschen(TokenInhalt angemeldet, @PathVariable int caseId, @PathVariable int id) {
        Attachment a = eigenesDokument(angemeldet, caseId, id, true);
        anhaenge.delete(a);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                ablage.loeschen(caseId, a.getStoredName());
            }
        });
        return ResponseEntity.noContent().build();
    }

    /** @param schreiben {@code true}: Fall darf nicht abgeschlossen sein (409, #88) */
    private Attachment eigenesDokument(TokenInhalt angemeldet, int caseId, int id, boolean schreiben) {
        if (schreiben) {
            zugriff.bearbeitbarerFall(caseId, angemeldet);
        } else {
            zugriff.eigenerFall(caseId, angemeldet);
        }
        return anhaenge.findById(id).filter(a -> a.getCaseId() == caseId)
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
    }

    /** Ursprünglicher Dateiname, gekürzt wie {@code slice(0, 255)} in JavaScript (UTF-16-Einheiten). */
    private static String anzeigename(MultipartFile datei) {
        String name = datei.getOriginalFilename() == null ? "" : datei.getOriginalFilename();
        return name.length() > MAX_NAME ? name.substring(0, MAX_NAME) : name;
    }

    /** Räumt die gespeicherte Datei weg, falls die Transaktion doch noch zurückgerollt wird. */
    private static void nachAbbruch(Runnable aufraeumen) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    aufraeumen.run();
                }
            }
        });
    }
}
