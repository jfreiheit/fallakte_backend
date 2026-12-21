package de.htwberlin.fallakte.documents;

import de.htwberlin.fallakte.common.Zeit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Ein gespeichertes Formular zu einem Fall (Tabelle {@code form_documents}).
 *
 * <p>Der Inhalt ({@code payload}) ist beliebiges JSON und wird unverändert gespeichert und ausgeliefert.
 */
@Entity
@Table(name = "form_documents")
public class FormDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private Integer caseId;

    /** Formulartyp (anschreiben, datenschutz, info, analyse, massnahmen, beendigung, vereinbarung). */
    @Column(nullable = false)
    private String type;

    /** Formularinhalt als JSON-Text ({@code JSONB}). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String payload = "{}";

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** Für JPA. */
    protected FormDocument() {
    }

    /**
     * Neues Formular.
     *
     * @param caseId ID des Falls
     * @param type Formulartyp
     * @param payload Inhalt als JSON-Text
     */
    public FormDocument(Integer caseId, String type, String payload) {
        this.caseId = caseId;
        this.type = type;
        this.payload = payload;
    }

    @PrePersist
    void beimAnlegen() {
        Instant jetzt = Zeit.jetzt();
        createdAt = jetzt;
        updatedAt = jetzt;
    }

    @PreUpdate
    void beimAendern() {
        updatedAt = Zeit.jetzt();
    }

    /** {@return Datenbank-ID} */
    public Integer getId() {
        return id;
    }

    /** {@return ID des Falls} */
    public Integer getCaseId() {
        return caseId;
    }

    /** {@return Formulartyp} */
    public String getType() {
        return type;
    }

    /** {@return Inhalt als JSON-Text} */
    public String getPayload() {
        return payload;
    }

    /** {@return Zeitpunkt der Anlage} */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** {@return Zeitpunkt der letzten Änderung} */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
