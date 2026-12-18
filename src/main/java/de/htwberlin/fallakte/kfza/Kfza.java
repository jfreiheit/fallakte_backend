package de.htwberlin.fallakte.kfza;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.Instant;

/**
 * KFZA-Auswertung in API-Antworten – Felder wie beim Express-Backend (alle Spalten von {@code kfza_assessments}).
 *
 * @param id ID
 * @param caseId ID des Falls
 * @param sektor Branche
 * @param answers Antworten, unverändertes JSON
 * @param customBelastungen eigene Belastungen, unverändertes JSON
 * @param criticalCount Anzahl kritischer Antworten
 * @param totalQuestions Anzahl Fragen
 * @param createdAt angelegt am
 */
public record Kfza(Integer id, Integer caseId, String sektor, @JsonRawValue String answers,
        @JsonRawValue String customBelastungen, Integer criticalCount, Integer totalQuestions, Instant createdAt) {

    /**
     * @param k Entity
     * @return Antwort-Objekt
     */
    public static Kfza von(KfzaAssessment k) {
        return new Kfza(k.getId(), k.getCaseId(), k.getSektor(), k.getAnswers(), k.getCustomBelastungen(),
                k.getCriticalCount(), k.getTotalQuestions(), k.getCreatedAt());
    }
}
