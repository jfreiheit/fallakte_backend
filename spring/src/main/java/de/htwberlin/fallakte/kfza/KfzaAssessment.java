package de.htwberlin.fallakte.kfza;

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

/** Eine KFZA-Auswertung zu einem Fall (Tabelle {@code kfza_assessments}). */
@Entity
@Table(name = "kfza_assessments")
public class KfzaAssessment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private Integer caseId;

    @Column(nullable = false)
    private String sektor = "";

    /** Antworten je Frage als JSON-Text, z. B. {@code {"F1":4}}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String answers = "{}";

    /** Frei beschriebene zusätzliche Belastungen als JSON-Text. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String customBelastungen = "[]";

    @Column(nullable = false)
    private Integer criticalCount = 0;

    @Column(nullable = false)
    private Integer totalQuestions = 0;

    @Column(nullable = false)
    private Instant createdAt;

    /** Für JPA. */
    protected KfzaAssessment() {
    }

    /**
     * Neue Auswertung.
     *
     * @param caseId ID des Falls
     * @param sektor Sektor
     * @param answers Antworten als JSON-Text
     * @param customBelastungen zusätzliche Belastungen als JSON-Text
     * @param criticalCount Anzahl kritischer Antworten
     * @param totalQuestions Anzahl Fragen
     */
    public KfzaAssessment(Integer caseId, String sektor, String answers, String customBelastungen, Integer criticalCount,
            Integer totalQuestions) {
        this.caseId = caseId;
        this.sektor = sektor;
        this.answers = answers;
        this.customBelastungen = customBelastungen;
        this.criticalCount = criticalCount;
        this.totalQuestions = totalQuestions;
    }

    @PrePersist
    void beimAnlegen() {
        createdAt = Zeit.jetzt();
    }

    /** @return Datenbank-ID */
    public Integer getId() {
        return id;
    }

    /** @return ID des Falls */
    public Integer getCaseId() {
        return caseId;
    }

    /** @return Sektor */
    public String getSektor() {
        return sektor;
    }

    /** @return Antworten als JSON-Text */
    public String getAnswers() {
        return answers;
    }

    /** @return zusätzliche Belastungen als JSON-Text */
    public String getCustomBelastungen() {
        return customBelastungen;
    }

    /** @return Anzahl kritischer Antworten */
    public Integer getCriticalCount() {
        return criticalCount;
    }

    /** @return Anzahl Fragen */
    public Integer getTotalQuestions() {
        return totalQuestions;
    }

    /** @return Zeitpunkt der Anlage */
    public Instant getCreatedAt() {
        return createdAt;
    }

}
