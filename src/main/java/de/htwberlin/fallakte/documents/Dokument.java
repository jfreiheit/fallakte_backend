package de.htwberlin.fallakte.documents;

import com.fasterxml.jackson.annotation.JsonRawValue;
import java.time.Instant;

/**
 * Formular in API-Antworten – Felder wie beim Express-Backend (alle Spalten von {@code form_documents}).
 *
 * @param id ID
 * @param caseId ID des Falls
 * @param type Formular-Schritt (z.&nbsp;B. {@code anschreiben})
 * @param payload Formularinhalt, unverändertes JSON
 * @param createdAt angelegt am
 * @param updatedAt zuletzt geändert am
 */
public record Dokument(Integer id, Integer caseId, String type, @JsonRawValue String payload, Instant createdAt,
        Instant updatedAt) {

    /**
     * Wandelt den Datenbankeintrag in die API-Antwort um.
     *
     * @param d Entity
     * @return Antwort-Objekt
     */
    public static Dokument von(FormDocument d) {
        return new Dokument(d.getId(), d.getCaseId(), d.getType(), d.getPayload(), d.getCreatedAt(), d.getUpdatedAt());
    }
}
