package de.htwberlin.fallakte.users;

/** Rolle eines Benutzers – PostgreSQL-Enum {@code "UserRole"}. Namen klein, wie in der Datenbank. */
public enum UserRole {
    /** Verwaltet Fallmanager, sieht keine Fälle. */
    admin,
    /** Bearbeitet eigene BEM-Fälle. */
    fallmanager
}
