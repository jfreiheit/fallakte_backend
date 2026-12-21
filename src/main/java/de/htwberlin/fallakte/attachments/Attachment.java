package de.htwberlin.fallakte.attachments;

import de.htwberlin.fallakte.common.Zeit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Ein hochgeladenes Dokument (Tabelle {@code attachments}).
 *
 * <p>Die Datei liegt im Upload-Verzeichnis unter {@code <caseId>/<storedName>}; {@code storedName} ist zufällig
 * und wird nie nach außen gegeben, {@code filename} ist nur der Anzeigename.
 */
@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private Integer caseId;

    @Column(nullable = false)
    private String docType;

    @Column(nullable = false)
    private String filename;

    @Column(nullable = false, unique = true)
    private String storedName;

    @Column(nullable = false)
    private String mimeType;

    @Column(nullable = false)
    private Integer size;

    @Column(nullable = false)
    private Instant uploadedAt;

    /** Für JPA. */
    protected Attachment() {
    }

    /**
     * Neues Dokument.
     *
     * @param caseId ID des Falls
     * @param docType BEM-Schritt
     * @param filename ursprünglicher Dateiname (Anzeige)
     * @param storedName zufälliger Dateiname im Upload-Verzeichnis
     * @param mimeType geprüfter MIME-Typ
     * @param size Größe in Bytes
     */
    public Attachment(Integer caseId, String docType, String filename, String storedName, String mimeType, Integer size) {
        this.caseId = caseId;
        this.docType = docType;
        this.filename = filename;
        this.storedName = storedName;
        this.mimeType = mimeType;
        this.size = size;
    }

    @PrePersist
    void beimAnlegen() {
        uploadedAt = Zeit.jetzt();
    }


    /** {@return Datenbank-ID} */
    public Integer getId() {
        return id;
    }

    /** {@return ID des Falls} */
    public Integer getCaseId() {
        return caseId;
    }

    /** {@return BEM-Schritt} */
    public String getDocType() {
        return docType;
    }

    /** {@return ursprünglicher Dateiname} */
    public String getFilename() {
        return filename;
    }

    /** {@return Dateiname im Upload-Verzeichnis} */
    public String getStoredName() {
        return storedName;
    }

    /** {@return MIME-Typ} */
    public String getMimeType() {
        return mimeType;
    }

    /** {@return Größe in Bytes} */
    public Integer getSize() {
        return size;
    }

    /** {@return Zeitpunkt des Hochladens} */
    public Instant getUploadedAt() {
        return uploadedAt;
    }
}
