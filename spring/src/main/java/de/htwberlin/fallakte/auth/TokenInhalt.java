package de.htwberlin.fallakte.auth;

import de.htwberlin.fallakte.users.UserRole;

/**
 * Inhalt eines geprüften Tokens – zugleich die Antwort von {@code GET /api/auth/me} (Felder und Reihenfolge wie
 * beim Express-Backend).
 *
 * @param sub Benutzer-ID (als Zahl, nicht als Text)
 * @param username Anmeldename
 * @param role Rolle
 * @param iat Ausstellungszeit (Sekunden seit 1970, UTC)
 * @param exp Ablaufzeit (Sekunden seit 1970, UTC)
 */
public record TokenInhalt(long sub, String username, UserRole role, long iat, long exp) {
}
