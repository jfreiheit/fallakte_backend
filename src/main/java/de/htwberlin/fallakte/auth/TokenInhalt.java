package de.htwberlin.fallakte.auth;

import de.htwberlin.fallakte.users.UserRole;

/**
 * Inhalt eines geprüften Tokens – zugleich die Antwort von {@code GET /api/auth/me} (Felder wie beim
 * Express-Backend, ergänzt um {@code mustChangePassword}).
 *
 * @param sub Benutzer-ID (als Zahl, nicht als Text)
 * @param username Anmeldename
 * @param role Rolle
 * @param iat Ausstellungszeit (Sekunden seit 1970, UTC)
 * @param exp Ablaufzeit (Sekunden seit 1970, UTC)
 * @param mustChangePassword {@code true}: Startpasswort, nur {@code /api/auth/…} ist erlaubt (ADR 0009)
 */
public record TokenInhalt(long sub, String username, UserRole role, long iat, long exp, boolean mustChangePassword) {
}
