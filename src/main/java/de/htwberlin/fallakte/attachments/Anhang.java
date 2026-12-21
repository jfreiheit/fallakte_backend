package de.htwberlin.fallakte.attachments;

import java.time.Instant;

/**
 * Dokument in API-Antworten – Feldnamen wie beim Express-Backend, <b>ohne</b> {@code storedName}.
 *
 * @param id ID
 * @param caseId ID des Falls
 * @param docType BEM-Schritt
 * @param filename ursprünglicher Dateiname (Anzeige)
 * @param mimeType MIME-Typ
 * @param size Größe in Bytes
 * @param uploadedAt hochgeladen am
 */
public record Anhang(Integer id, Integer caseId, String docType, String filename, String mimeType, Integer size,
        Instant uploadedAt) {

    /**
     * Wandelt den Datenbankeintrag in die API-Antwort um.
     *
     * @param a Entity
     * @return Antwort-Objekt
     */
    public static Anhang von(Attachment a) {
        return new Anhang(a.getId(), a.getCaseId(), a.getDocType(), a.getFilename(), a.getMimeType(), a.getSize(),
                a.getUploadedAt());
    }
}
