package de.htwberlin.fallakte.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRole;
import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Stellt Anmelde-Tokens aus und prüft sie (JWT, HS256, 8 Stunden gültig) – kompatibel zum Express-Backend: Tokens,
 * die vor der Umstellung ausgestellt wurden, bleiben gültig, wenn {@code JWT_SECRET} gleich bleibt.
 *
 * <p>Inhalt: {@code sub} (Benutzer-ID als Zahl), {@code username}, {@code role}, {@code mustChangePassword},
 * {@code iat}, {@code exp}. Fehlt {@code mustChangePassword} (Token von vor #39), gilt {@code false}.
 * Strenger als Express: nur HS256 wird angenommen, {@code exp} ist Pflicht, und ohne {@code JWT_SECRET} mit
 * mindestens 32 Zeichen startet die Anwendung nicht (Express nahm still einen festen Ersatzschlüssel).
 */
@Component
public class TokenDienst {

    /** Gültigkeit eines Tokens. */
    public static final Duration GUELTIGKEIT = Duration.ofHours(8);
    /** Mindestlänge von {@code JWT_SECRET} (HS256 braucht mindestens 256 Bit). */
    public static final int MIN_LAENGE_SECRET = 32;

    private final MACSigner signer;
    private final MACVerifier verifier;
    private final Clock clock;

    /**
     * Erzeugt den Dienst; ohne ausreichend langes Geheimnis startet die Anwendung nicht.
     *
     * @param secret Wert von {@code JWT_SECRET}
     * @param clock Uhr
     * @throws IllegalStateException wenn das Secret fehlt oder zu kurz ist – die Anwendung startet dann nicht
     */
    public TokenDienst(@Value("${fallakte.jwt.secret:}") String secret, Clock clock) {
        if (secret == null || secret.length() < MIN_LAENGE_SECRET) {
            throw new IllegalStateException("JWT_SECRET fehlt oder ist kürzer als " + MIN_LAENGE_SECRET
                    + " Zeichen. Erzeugen z. B. mit: openssl rand -base64 48");
        }
        byte[] schluessel = secret.getBytes(StandardCharsets.UTF_8);
        try {
            this.signer = new MACSigner(schluessel);
            this.verifier = new MACVerifier(schluessel);
        } catch (JOSEException e) {
            throw new IllegalStateException("JWT_SECRET ist als HS256-Schlüssel nicht verwendbar", e);
        }
        this.clock = clock;
    }

    /**
     * Stellt ein Token für einen Benutzer aus.
     *
     * @param user angemeldeter Benutzer
     * @return signiertes Token (kompakte JWS-Form)
     */
    public String ausstellen(User user) {
        long iat = clock.instant().getEpochSecond();
        Map<String, Object> inhalt = new LinkedHashMap<>();
        inhalt.put("sub", user.getId());
        inhalt.put("username", user.getUsername());
        inhalt.put("role", user.getRole().name());
        inhalt.put("mustChangePassword", user.isMustChangePassword());
        inhalt.put("iat", iat);
        inhalt.put("exp", iat + GUELTIGKEIT.toSeconds());
        var kopf = new JWSHeader.Builder(JWSAlgorithm.HS256).type(JOSEObjectType.JWT).build();
        var jws = new JWSObject(kopf, new Payload(inhalt));
        try {
            jws.sign(signer);
        } catch (JOSEException e) {
            throw new IllegalStateException("Token konnte nicht signiert werden", e);
        }
        return jws.serialize();
    }

    /**
     * Prüft ein Token: Format, Algorithmus HS256, Signatur, Ablauf und Pflichtfelder.
     *
     * @param token Token aus dem {@code Authorization}-Header
     * @return Inhalt, wenn das Token gültig ist; sonst leer
     */
    public Optional<TokenInhalt> pruefen(String token) {
        try {
            JWSObject jws = JWSObject.parse(token);
            if (!JWSAlgorithm.HS256.equals(jws.getHeader().getAlgorithm()) || !jws.verify(verifier)) {
                return Optional.empty();
            }
            Map<String, Object> c = jws.getPayload().toJSONObject();
            if (c == null) {
                return Optional.empty();
            }
            long jetzt = clock.instant().getEpochSecond();
            long exp = ganzzahl(c.get("exp"));
            if (jetzt >= exp) {
                return Optional.empty();
            }
            if (c.get("nbf") != null && jetzt < ganzzahl(c.get("nbf"))) {
                return Optional.empty();
            }
            if (!(c.get("username") instanceof String username) || !(c.get("role") instanceof String rolle)) {
                return Optional.empty();
            }
            Object pflicht = c.get("mustChangePassword");
            if (pflicht != null && !(pflicht instanceof Boolean)) {
                return Optional.empty();
            }
            return Optional.of(new TokenInhalt(ganzzahl(c.get("sub")), username, UserRole.valueOf(rolle),
                    ganzzahl(c.get("iat")), exp, Boolean.TRUE.equals(pflicht)));
        } catch (ParseException | JOSEException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    private static long ganzzahl(Object wert) {
        if (wert instanceof Long l) {
            return l;
        }
        if (wert instanceof Integer i) {
            return i;
        }
        throw new IllegalArgumentException("Zahl erwartet");
    }
}
