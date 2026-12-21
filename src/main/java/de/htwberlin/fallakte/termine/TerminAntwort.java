package de.htwberlin.fallakte.termine;

import java.time.Instant;

/**
 * Termin in API-Antworten – alle Spalten von {@code termine}, Feldnamen wie beim Express-Backend.
 *
 * @param id ID
 * @param caseId ID des Falls
 * @param docType BEM-Schritt, zu dem der Termin gehört
 * @param datum Zeitpunkt (UTC)
 * @param status {@code geplant} oder {@code durchgefuehrt}
 * @param notiz Freitext
 * @param createdAt angelegt am
 * @param updatedAt zuletzt geändert am
 */
public record TerminAntwort(Integer id, Integer caseId, String docType, Instant datum, String status, String notiz,
        Instant createdAt, Instant updatedAt) {

    /**
     * Wandelt den Datenbankeintrag in die API-Antwort um.
     *
     * @param t Entity
     * @return Antwort-Objekt
     */
    public static TerminAntwort von(Termin t) {
        return new TerminAntwort(t.getId(), t.getCaseId(), t.getDocType(), t.getDatum(), t.getStatus(), t.getNotiz(),
                t.getCreatedAt(), t.getUpdatedAt());
    }
}
