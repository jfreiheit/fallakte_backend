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

    /** Bogen in Bearbeitung, wird automatisch gespeichert; höchstens einer je Fall */
    public static final String ENTWURF = "entwurf";
    /** Gespeicherte Auswertung; Antworten unveränderlich, Maßnahmen nachtragbar */
    public static final String ABGESCHLOSSEN = "abgeschlossen";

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

    /** {@link #ENTWURF} oder {@link #ABGESCHLOSSEN} (V2, #83) */
    @Column(nullable = false)
    private String status = ABGESCHLOSSEN;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false)
    private String massnahmen = "{}";

    @Column(nullable = false)
    private Instant updatedAt;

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
        updatedAt = createdAt;
    }

    /**
     * Legt einen Entwurf an.
     *
     * @param caseId Fall
     * @return neuer, noch nicht gespeicherter Entwurf (Inhalt per {@link #inhaltSetzen})
     */
    public static KfzaAssessment entwurf(Integer caseId) {
        var k = new KfzaAssessment(caseId, "", "{}", "[]", 0, 0);
        k.status = ENTWURF;
        return k;
    }

    /**
     * Ersetzt den Inhalt eines Entwurfs.
     *
     * @param sektor Branche
     * @param answers Antworten (JSON)
     * @param customBelastungen weitere Belastungen (JSON)
     * @param massnahmen Maßnahmen (JSON)
     * @param criticalCount Anzahl kritischer Antworten
     * @param totalQuestions Anzahl Fragen
     * @throws IllegalStateException bei einer abgeschlossenen Auswertung
     */
    public void inhaltSetzen(String sektor, String answers, String customBelastungen, String massnahmen,
            Integer criticalCount, Integer totalQuestions) {
        if (!ENTWURF.equals(status)) {
            throw new IllegalStateException("Abgeschlossene Auswertungen sind unveränderlich.");
        }
        this.sektor = sektor;
        this.answers = answers;
        this.customBelastungen = customBelastungen;
        this.massnahmen = massnahmen;
        this.criticalCount = criticalCount;
        this.totalQuestions = totalQuestions;
        this.updatedAt = Zeit.jetzt();
    }

    /**
     * Ersetzt die Maßnahmen (Entwurf oder abgeschlossene Auswertung).
     *
     * @param massnahmen Maßnahmen (JSON)
     */
    public void massnahmenSetzen(String massnahmen) {
        this.massnahmen = massnahmen;
        this.updatedAt = Zeit.jetzt();
    }

    /** {@return Datenbank-ID} */
    public Integer getId() {
        return id;
    }

    /** {@return ID des Falls} */
    public Integer getCaseId() {
        return caseId;
    }

    /** {@return Sektor} */
    public String getSektor() {
        return sektor;
    }

    /** {@return Antworten als JSON-Text} */
    public String getAnswers() {
        return answers;
    }

    /** {@return zusätzliche Belastungen als JSON-Text} */
    public String getCustomBelastungen() {
        return customBelastungen;
    }

    /** {@return Anzahl kritischer Antworten} */
    public Integer getCriticalCount() {
        return criticalCount;
    }

    /** {@return Anzahl Fragen} */
    public Integer getTotalQuestions() {
        return totalQuestions;
    }

    /** {@return Zeitpunkt der Anlage} */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** {@return {@link #ENTWURF} oder {@link #ABGESCHLOSSEN}} */
    public String getStatus() {
        return status;
    }

    /** {@return Maßnahmen als JSON-Text} */
    public String getMassnahmen() {
        return massnahmen;
    }

    /** {@return Zeitpunkt der letzten Änderung} */
    public Instant getUpdatedAt() {
        return updatedAt;
    }

}
