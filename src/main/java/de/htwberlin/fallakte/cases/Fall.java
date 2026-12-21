package de.htwberlin.fallakte.cases;

import java.time.Instant;
import java.util.List;

/**
 * Fall in API-Antworten – alle Spalten von {@code cases}, Feldnamen wie beim Express-Backend.
 *
 * @param id ID
 * @param vorname Vorname der beschäftigten Person
 * @param nachname Nachname
 * @param status Status
 * @param berechtigtSeit Anzeige-Text, z.&nbsp;B. {@code 3.12.2026}
 * @param letzteAktivitaet Anzeige-Text, z.&nbsp;B. {@code gerade eben}
 * @param abteilung Abteilung
 * @param firma Firma
 * @param sektor Branche
 * @param email E-Mail
 * @param interessenvertretung gewünschte Interessenvertretungen; bei Altdaten ggf. {@code null}
 * @param userId zuständiger Fallmanager
 * @param createdAt angelegt am
 * @param updatedAt zuletzt geändert am
 */
public record Fall(Integer id, String vorname, String nachname, BemStatus status, String berechtigtSeit,
        String letzteAktivitaet, String abteilung, String firma, String sektor, String email,
        List<String> interessenvertretung, Integer userId, Instant createdAt, Instant updatedAt) {

    /**
     * Wandelt den Datenbankeintrag in die API-Antwort um.
     *
     * @param f Entity
     * @return Antwort-Objekt
     */
    public static Fall von(BemCase f) {
        return new Fall(f.getId(), f.getVorname(), f.getNachname(), f.getStatus(), f.getBerechtigtSeit(),
                f.getLetzteAktivitaet(), f.getAbteilung(), f.getFirma(), f.getSektor(), f.getEmail(),
                f.getInteressenvertretung(), f.getUserId(), f.getCreatedAt(), f.getUpdatedAt());
    }
}
