package de.htwberlin.fallakte.kfza;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.Instant;

/**
 * KFZA-Auswertung oder -Entwurf in API-Antworten: Felder wie beim Express-Backend, seit #83 ergänzt um
 * {@code massnahmen} und {@code updatedAt}. Der Status steckt in der Route (Entwurf nur unter {@code /kfza/entwurf}).
 *
 * @param id ID
 * @param caseId ID des Falls
 * @param sektor Branche
 * @param answers Antworten, unverändertes JSON
 * @param customBelastungen eigene Belastungen, unverändertes JSON
 * @param criticalCount Anzahl kritischer Antworten
 * @param totalQuestions Anzahl Fragen
 * @param createdAt angelegt am
 * @param massnahmen vereinbarte Maßnahmen je Frage, unverändertes JSON (seit #83)
 * @param updatedAt zuletzt geändert (seit #83; Entwurf oder nachgetragene Maßnahmen)
 */
public record Kfza(Integer id, Integer caseId, String sektor, @JsonRawValue String answers,
        @JsonRawValue String customBelastungen, Integer criticalCount, Integer totalQuestions, Instant createdAt,
        @JsonRawValue String massnahmen, Instant updatedAt) {

    /**
     * Wandelt den Datenbankeintrag in die API-Antwort um.
     *
     * @param k Entity
     * @return Antwort-Objekt
     */
    public static Kfza von(KfzaAssessment k) {
        return new Kfza(k.getId(), k.getCaseId(), k.getSektor(), k.getAnswers(), k.getCustomBelastungen(),
                k.getCriticalCount(), k.getTotalQuestions(), k.getCreatedAt(), k.getMassnahmen(), k.getUpdatedAt());
    }
}
