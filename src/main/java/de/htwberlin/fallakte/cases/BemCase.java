package de.htwberlin.fallakte.cases;

import de.htwberlin.fallakte.common.Zeit;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Ein BEM-Fall (Tabelle {@code cases}).
 *
 * <p>{@code berechtigtSeit} und {@code letzteAktivitaet} sind Anzeige-Texte („12.03.2024“, „gestern“), kein Datum –
 * so übernommen aus dem Prototyp.
 */
@Entity
@Table(name = "cases")
public class BemCase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false)
    private String vorname;

    @Column(nullable = false)
    private String nachname;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(nullable = false)
    private BemStatus status = BemStatus.offen;

    @Column(nullable = false)
    private String berechtigtSeit;

    @Column(nullable = false)
    private String letzteAktivitaet = "";

    @Column(nullable = false)
    private String abteilung = "";

    @Column(nullable = false)
    private String firma = "";

    @Column(nullable = false)
    private String sektor = "";

    @Column(nullable = false)
    private String email = "";

    /** Gewünschte Interessenvertretungen; in der Datenbank {@code TEXT[]}, darf dort {@code NULL} sein. */
    @JdbcTypeCode(SqlTypes.ARRAY)
    private List<String> interessenvertretung = new ArrayList<>();

    /** Zuständiger Fallmanager; {@code null}, wenn der Benutzer gelöscht wurde. */
    private Integer userId;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    /** Für JPA und zum Anlegen; Pflichtfelder über die Setter setzen. */
    public BemCase() {
    }

    @PrePersist
    void beimAnlegen() {
        Instant jetzt = Zeit.jetzt();
        if (createdAt == null) {
            createdAt = jetzt;
        }
        updatedAt = jetzt;
    }

    @PreUpdate
    void beimAendern() {
        updatedAt = Zeit.jetzt();
    }

    /** {@return Datenbank-ID} */
    public Integer getId() {
        return id;
    }

    /** {@return Vorname der/des Beschäftigten} */
    public String getVorname() {
        return vorname;
    }

    /**
     * Setzt das Feld {@code vorname}.
     *
     * @param vorname Vorname
     */
    public void setVorname(String vorname) {
        this.vorname = vorname;
    }

    /** {@return Nachname der/des Beschäftigten} */
    public String getNachname() {
        return nachname;
    }

    /**
     * Setzt das Feld {@code nachname}.
     *
     * @param nachname Nachname
     */
    public void setNachname(String nachname) {
        this.nachname = nachname;
    }

    /** {@return Status} */
    public BemStatus getStatus() {
        return status;
    }

    /**
     * Setzt das Feld {@code status}.
     *
     * @param status Status
     */
    public void setStatus(BemStatus status) {
        this.status = status;
    }

    /** {@return Datum der BEM-Berechtigung als Anzeigetext} */
    public String getBerechtigtSeit() {
        return berechtigtSeit;
    }

    /**
     * Setzt das Feld {@code berechtigtSeit}.
     *
     * @param berechtigtSeit Anzeigetext, z. B. „12.03.2024“
     */
    public void setBerechtigtSeit(String berechtigtSeit) {
        this.berechtigtSeit = berechtigtSeit;
    }

    /** {@return letzte Aktivität als Anzeigetext} */
    public String getLetzteAktivitaet() {
        return letzteAktivitaet;
    }

    /**
     * Vermerkt eine Bearbeitung am Fall (Formular oder KFZA gespeichert): letzte Aktivität „gerade eben“ und
     * {@code updatedAt} jetzt – auch wenn der Text schon so lautete (Prisma setzte {@code updatedAt} bei jeder
     * Änderung).
     */
    public void aktivitaetVermerken() {
        letzteAktivitaet = "gerade eben";
        updatedAt = Zeit.jetzt();
    }

    /**
     * Setzt das Feld {@code letzteAktivitaet}.
     *
     * @param letzteAktivitaet Anzeigetext, z. B. „gerade eben“
     */
    public void setLetzteAktivitaet(String letzteAktivitaet) {
        this.letzteAktivitaet = letzteAktivitaet;
    }

    /** {@return Abteilung} */
    public String getAbteilung() {
        return abteilung;
    }

    /**
     * Setzt das Feld {@code abteilung}.
     *
     * @param abteilung Abteilung
     */
    public void setAbteilung(String abteilung) {
        this.abteilung = abteilung;
    }

    /** {@return Firma} */
    public String getFirma() {
        return firma;
    }

    /**
     * Setzt das Feld {@code firma}.
     *
     * @param firma Firma
     */
    public void setFirma(String firma) {
        this.firma = firma;
    }

    /** {@return Sektor (für den KFZA)} */
    public String getSektor() {
        return sektor;
    }

    /**
     * Setzt das Feld {@code sektor}.
     *
     * @param sektor Sektor
     */
    public void setSektor(String sektor) {
        this.sektor = sektor;
    }

    /** {@return E-Mail-Adresse} */
    public String getEmail() {
        return email;
    }

    /**
     * Setzt das Feld {@code email}.
     *
     * @param email E-Mail-Adresse
     */
    public void setEmail(String email) {
        this.email = email;
    }

    /** {@return Interessenvertretungen; {@code null} nur bei Altdaten} */
    public List<String> getInteressenvertretung() {
        return interessenvertretung;
    }

    /**
     * Setzt das Feld {@code interessenvertretung}.
     *
     * @param interessenvertretung Interessenvertretungen
     */
    public void setInteressenvertretung(List<String> interessenvertretung) {
        this.interessenvertretung = interessenvertretung;
    }

    /** {@return ID des zuständigen Fallmanagers oder {@code null}} */
    public Integer getUserId() {
        return userId;
    }

    /**
     * Setzt das Feld {@code userId}.
     *
     * @param userId ID des zuständigen Fallmanagers
     */
    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    /** {@return Zeitpunkt der Anlage} */
    public Instant getCreatedAt() {
        return createdAt;
    }

    /** {@return Zeitpunkt der letzten Änderung} */
    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
