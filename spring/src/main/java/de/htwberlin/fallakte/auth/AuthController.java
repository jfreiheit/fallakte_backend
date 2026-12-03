package de.htwberlin.fallakte.auth;

import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/** Anmeldung ({@code POST /api/auth/login}) und eigener Token-Inhalt ({@code GET /api/auth/me}). */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String FEHLENDE_ANGABEN = "Benutzername und Passwort sind erforderlich.";
    static final String UNGUELTIGE_ANMELDEDATEN = "Ungültige Anmeldedaten.";

    private final UserRepository users;
    private final Passwoerter passwoerter;
    private final TokenDienst tokens;
    private final LoginSperre sperre;

    /**
     * @param users Benutzer
     * @param passwoerter Passwortprüfung
     * @param tokens Token-Ausstellung
     * @param sperre Sperre nach Fehlversuchen
     */
    public AuthController(UserRepository users, Passwoerter passwoerter, TokenDienst tokens, LoginSperre sperre) {
        this.users = users;
        this.passwoerter = passwoerter;
        this.tokens = tokens;
        this.sperre = sperre;
    }

    /**
     * Benutzer in der Antwort der Anmeldung.
     *
     * @param id Benutzer-ID
     * @param username Anmeldename
     * @param role Rolle
     */
    public record Benutzer(Integer id, String username, UserRole role) {
    }

    /**
     * Antwort der Anmeldung.
     *
     * @param token Anmelde-Token für den Header {@code Authorization: Bearer …}
     * @param user angemeldeter Benutzer
     */
    public record Anmeldung(String token, Benutzer user) {
    }

    /**
     * Meldet einen Benutzer an.
     *
     * <p>Unbekannter Name, falsches Passwort und gesperrter Name ergeben dieselbe Antwort (401
     * „Ungültige Anmeldedaten.“), damit niemand vorhandene Konten oder Sperren erkennen kann.
     *
     * @param body {@code {"username": "…", "password": "…"}}
     * @return Token und Benutzer
     * @throws ApiFehler 400 bei fehlenden Angaben, 401 bei falschen Anmeldedaten oder Sperre
     */
    @PostMapping("/login")
    public Anmeldung anmelden(@RequestBody(required = false) JsonNode body) {
        JsonNode name = body == null ? null : body.get("username");
        JsonNode passwort = body == null ? null : body.get("password");
        if (leer(name) || leer(passwort)) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, FEHLENDE_ANGABEN);
        }
        if (!name.isString()) {
            throw new ApiFehler(HttpStatus.UNAUTHORIZED, UNGUELTIGE_ANMELDEDATEN);
        }
        String anmeldename = name.asString();
        if (sperre.istGesperrt(anmeldename)) {
            throw new ApiFehler(HttpStatus.UNAUTHORIZED, UNGUELTIGE_ANMELDEDATEN);
        }
        Optional<User> user = users.findByUsername(anmeldename);
        String klartext = passwort.isString() ? passwort.asString() : passwort.toString();
        if (!passwoerter.pruefen(klartext, user.map(User::getPasswordHash).orElse(null))) {
            sperre.fehlversuch(anmeldename);
            throw new ApiFehler(HttpStatus.UNAUTHORIZED, UNGUELTIGE_ANMELDEDATEN);
        }
        sperre.erfolg(anmeldename);
        User u = user.orElseThrow();
        return new Anmeldung(tokens.ausstellen(u), new Benutzer(u.getId(), u.getUsername(), u.getRole()));
    }

    /**
     * Gibt den Inhalt des eigenen Tokens zurück.
     *
     * @param angemeldet geprüfter Token-Inhalt (vom {@link AuthFilter})
     * @return {@code sub, username, role, iat, exp}
     */
    @GetMapping("/me")
    public TokenInhalt ich(TokenInhalt angemeldet) {
        return angemeldet;
    }

    /** „Falsy“ wie in JavaScript (Express prüft {@code !username || !password}). */
    private static boolean leer(JsonNode n) {
        return n == null || n.isNull() || n.isMissingNode()
                || (n.isString() && n.asString().isEmpty())
                || (n.isNumber() && n.asDouble() == 0)
                || (n.isBoolean() && !n.asBoolean());
    }
}
