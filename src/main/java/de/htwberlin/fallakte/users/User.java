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

    /** Für JPA. */
    protected User() {
    }

    /**
     * Neuer Benutzer.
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

    /** @return Datenbank-ID */
    public Integer getId() {
        return id;
    }

    /** @return Anmeldename */
    public String getUsername() {
        return username;
    }

    /** @return bcrypt-Hash des Passworts */
    public String getPasswordHash() {
        return passwordHash;
    }

    /** @param passwordHash neuer bcrypt-Hash */
    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** @return Rolle */
    public UserRole getRole() {
        return role;
    }

    /** @return Zeitpunkt der Anlage (UTC, Millisekunden) */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
