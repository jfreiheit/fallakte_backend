package de.htwberlin.fallakte.termine;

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
 * Ein Termin zu einem BEM-Schritt (Tabelle {@code termine}).
 *
 * <p>{@code datum} ist der fachliche Gesprächs-/Ausführungstermin, nicht der Speicherzeitpunkt.
 */
@Entity
@Table(name = "termine")
public class Termin {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private Integer caseId;

    @Column(nullable = false)
    private String docType;

    @Column(nullable = false)
    private Instant datum;

    /** {@code geplant} oder {@code durchgefuehrt}. */
    @Column(nullable = false)
    private String status = "geplant";

    @Column(nullable = false)
    private String notiz = "";

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** Für JPA. */
    protected Termin() {
    }

    /**
     * Neuer Termin.
     *
     * @param caseId ID des Falls
     * @param docType BEM-Schritt
     * @param datum Termin (UTC)
     * @param status geplant oder durchgefuehrt
     * @param notiz freie Notiz
     */
    public Termin(Integer caseId, String docType, Instant datum, String status, String notiz) {
        this.caseId = caseId;
        this.docType = docType;
        this.datum = datum;
        this.status = status;
        this.notiz = notiz;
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

    /** {@return BEM-Schritt} */
    public String getDocType() {
        return docType;
    }

    /** {@return Termin (UTC, Millisekunden)} */
    public Instant getDatum() {
        return datum;
    }

    /**
     * Setzt das Feld {@code datum}.
     *
     * @param datum neuer Termin
     */
    public void setDatum(Instant datum) {
        this.datum = datum;
    }

    /** {@return geplant oder durchgefuehrt} */
    public String getStatus() {
        return status;
    }

    /**
     * Setzt das Feld {@code status}.
     *
     * @param status geplant oder durchgefuehrt
     */
    public void setStatus(String status) {
        this.status = status;
    }

    /** {@return Notiz} */
    public String getNotiz() {
        return notiz;
    }

    /**
     * Setzt das Feld {@code notiz}.
     *
     * @param notiz Notiz
     */
    public void setNotiz(String notiz) {
        this.notiz = notiz;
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
