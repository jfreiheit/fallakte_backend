package de.htwberlin.fallakte.cases;

/** Status eines BEM-Falls – PostgreSQL-Enum {@code "BemStatus"}. Namen klein, wie in der Datenbank. */
public enum BemStatus {
    /** Fall wird bearbeitet. */
    aktiv,
    /** Fall ist angelegt, aber noch nicht begonnen. */
    offen,
    /** Es wird auf eine Rückmeldung gewartet. */
    ausstehend,
    /** Fall ist beendet. */
    abgeschlossen
}
