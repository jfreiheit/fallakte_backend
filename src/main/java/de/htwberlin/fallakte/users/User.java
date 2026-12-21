package de.htwberlin.fallakte.users;

import de.htwberlin.fallakte.common.Zeit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** Systembenutzer (Tabelle {@code users}). */
@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, unique = true)
    private String username;

    /** bcrypt-Hash, kompatibel mit bcryptjs ({@code $2a$}/{@code $2b$}). */
    @Column(nullable = false)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false)
    private UserRole role;

    @Column(nullable = false)
    private Instant createdAt;

    /** Solange {@code true}, darf das Konto nur sein Passwort ändern (Startpasswort, ADR 0009). */
    @Column(nullable = false)
    private boolean mustChangePassword = true;

    /** Für JPA. */
    protected User() {
    }

    /**
     * Neuer Benutzer mit Startpasswort: Beim ersten Login muss er es ändern.
     *
     * @param username eindeutiger Anmeldename
     * @param passwordHash bcrypt-Hash des Passworts
     * @param role Rolle
     */
    public User(String username, String passwordHash, UserRole role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
    }

    @PrePersist
    void beimAnlegen() {
        if (createdAt == null) {
            createdAt = Zeit.jetzt();
        }
    }

    /** {@return Datenbank-ID} */
    public Integer getId() {
        return id;
    }

    /** {@return Anmeldename} */
    public String getUsername() {
        return username;
    }

    /** {@return bcrypt-Hash des Passworts} */
    public String getPasswordHash() {
        return passwordHash;
    }

    /**
     * Setzt das Feld {@code passwordHash}.
     *
     * @param passwordHash neuer bcrypt-Hash
     */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** {@return Rolle} */
    public UserRole getRole() {
        return role;
    }

    /** {@return {@code true}, solange das Startpasswort noch nicht geändert wurde} */
    public boolean isMustChangePassword() {
        return mustChangePassword;
    }

    /**
     * Setzt das Feld {@code mustChangePassword}.
     *
     * @param mustChangePassword {@code true}, wenn beim nächsten Login ein neues Passwort Pflicht ist
     */
    public void setMustChangePassword(boolean mustChangePassword) {
        this.mustChangePassword = mustChangePassword;
    }

    /** {@return Zeitpunkt der Anlage (UTC, Millisekunden)} */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
