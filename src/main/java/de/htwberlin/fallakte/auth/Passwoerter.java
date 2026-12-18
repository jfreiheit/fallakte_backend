package de.htwberlin.fallakte.auth;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Component;

/**
 * Passwort-Hashes mit bcrypt – kompatibel zu {@code bcryptjs} aus dem Express-Backend.
 *
 * <p>Bestehende Hashes ({@code $2a$}/{@code $2b$}, beliebige Kostenfaktoren) bleiben gültig, niemand muss sein
 * Passwort neu setzen. Wie bei bcryptjs zählen nur die ersten <b>72 Bytes</b> (UTF-8) eines Passworts; das ist eine
 * Eigenschaft von bcrypt selbst. Neue Hashes: {@code $2b$}, Kostenfaktor 12 (wie bisher).
 */
@Component
public class Passwoerter {

    /** bcrypt verarbeitet höchstens so viele Bytes. */
    static final int MAX_BYTES = 72;
    /** Kostenfaktor für neue Hashes, wie im Express-Backend. */
    static final int KOSTEN = 12;

    private static final Logger LOG = LoggerFactory.getLogger(Passwoerter.class);

    /** Ersatz-Hash für unbekannte Konten: gleiche Rechenzeit, damit die Antwortzeit nichts verrät. */
    private final String ersatzHash;

    /** Erzeugt den Ersatz-Hash für unbekannte Konten. */
    public Passwoerter() {
        byte[] zufall = new byte[16];
        new SecureRandom().nextBytes(zufall);
        this.ersatzHash = hashen(HexFormat.of().formatHex(zufall));
    }

    /**
     * Prüft ein Passwort.
     *
     * @param klartext eingegebenes Passwort
     * @param hash gespeicherter bcrypt-Hash; {@code null} bei unbekanntem Konto (dann wird trotzdem gerechnet)
     * @return {@code true} nur bei vorhandenem Hash und passendem Passwort
     */
    public boolean pruefen(String klartext, String hash) {
        try {
            boolean passt = BCrypt.checkpw(bytes(klartext), hash != null ? hash : ersatzHash);
            return hash != null && passt;
        } catch (IllegalArgumentException e) {
            LOG.warn("Gespeicherter Passwort-Hash ist kein gültiger bcrypt-Hash");
            return false;
        }
    }

    /**
     * Erzeugt einen neuen Hash.
     *
     * @param klartext Passwort
     * @return bcrypt-Hash ({@code $2b$12$…})
     */
    public String hashen(String klartext) {
        return BCrypt.hashpw(bytes(klartext), BCrypt.gensalt("$2b", KOSTEN));
    }

    /** UTF-8, auf 72 Bytes gekürzt – genau wie bcryptjs. */
    private static byte[] bytes(String klartext) {
        byte[] b = klartext.getBytes(StandardCharsets.UTF_8);
        return b.length > MAX_BYTES ? Arrays.copyOf(b, MAX_BYTES) : b;
    }
}
