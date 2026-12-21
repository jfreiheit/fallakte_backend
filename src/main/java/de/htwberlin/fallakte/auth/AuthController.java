package de.htwberlin.fallakte.auth;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.Fehler;
import de.htwberlin.fallakte.common.JsWerte;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * Anmeldung ({@code POST /api/auth/login}), eigener Token-Inhalt ({@code GET /api/auth/me}) und Passwortwechsel
 * ({@code POST /api/auth/change-password}, ADR 0009).
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    static final String FEHLENDE_ANGABEN = "Benutzername und Passwort sind erforderlich.";
    static final String UNGUELTIGE_ANMELDEDATEN = "Ungültige Anmeldedaten.";
    static final String PASSWOERTER_FEHLEN = "Bisheriges und neues Passwort sind erforderlich.";
    static final String BISHERIGES_FALSCH = "Das bisherige Passwort ist nicht richtig.";
    static final String NEUES_ZU_KURZ = "Das neue Passwort muss mindestens 12 Zeichen haben.";
    static final String NEUES_ZU_LANG = "Das neue Passwort darf höchstens 72 Zeichen haben.";
    static final String NEUES_GLEICH = "Das neue Passwort muss sich vom bisherigen unterscheiden.";
    /** Mindestlänge eines selbst gewählten Passworts (AK2 in #38). */
    static final int MIN_NEUES_PASSWORT = 12;

    private final UserRepository users;
    private final Passwoerter passwoerter;
    private final TokenDienst tokens;
    private final LoginSperre sperre;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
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
     * @param mustChangePassword {@code true}: Startpasswort, zuerst {@code change-password} aufrufen
     */
    public record Benutzer(Integer id, String username, UserRole role, boolean mustChangePassword) {

        static Benutzer von(User u) {
            return new Benutzer(u.getId(), u.getUsername(), u.getRole(), u.isMustChangePassword());
        }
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
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Login.class)))
    @PostMapping("/login")
    public Anmeldung anmelden(@RequestBody(required = false) JsonNode body) {
        JsonNode name = JsWerte.feld(body, "username");
        JsonNode passwort = JsWerte.feld(body, "password");
        if (JsWerte.falsy(name) || JsWerte.falsy(passwort)) {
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
        String klartext = JsWerte.text(passwort);
        if (!passwoerter.pruefen(klartext, user.map(User::getPasswordHash).orElse(null))) {
            sperre.fehlversuch(anmeldename);
            throw new ApiFehler(HttpStatus.UNAUTHORIZED, UNGUELTIGE_ANMELDEDATEN);
        }
        sperre.erfolg(anmeldename);
        User u = user.orElseThrow();
        return new Anmeldung(tokens.ausstellen(u), Benutzer.von(u));
    }

    /**
     * Ändert das eigene Passwort. Erlaubt auch mit Startpasswort ({@code mustChangePassword}); danach ist das Konto
     * frei. Die Antwort enthält ein neues Token – das bisherige bleibt gültig, darf aber mit Startpasswort weiterhin
     * nur {@code /api/auth/…} aufrufen.
     *
     * <p>Falsche bisherige Passwörter zählen als Fehlversuche der {@link LoginSperre}, damit sich das Passwort eines
     * offen gelassenen Browsers nicht hier erraten lässt. Die Antwort ist dann 400 (nicht 401), damit das Frontend
     * nicht abmeldet.
     *
     * @param angemeldet Token-Inhalt
     * @param body {@code {"currentPassword": "…", "newPassword": "…"}}
     * @return neues Token und Benutzer
     * @throws ApiFehler 400 bei fehlenden Angaben, falschem bisherigem Passwort oder Verstoß gegen die Regeln
     *     (mindestens 12 Zeichen, höchstens 72 Bytes, anders als das bisherige), 401 bei gesperrtem oder
     *     gelöschtem Konto
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.PasswortAendern.class)))
    @PostMapping("/change-password")
    @Transactional
    public Anmeldung passwortAendern(TokenInhalt angemeldet, @RequestBody(required = false) JsonNode body) {
        JsonNode bisher = JsWerte.feld(body, "currentPassword");
        JsonNode neu = JsWerte.feld(body, "newPassword");
        if (JsWerte.falsy(bisher) || JsWerte.falsy(neu) || !bisher.isString() || !neu.isString()) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, PASSWOERTER_FEHLEN);
        }
        User u = users.findById((int) angemeldet.sub())
                .orElseThrow(() -> new ApiFehler(HttpStatus.UNAUTHORIZED, Fehler.TOKEN_UNGUELTIG));
        if (sperre.istGesperrt(u.getUsername())) {
            throw new ApiFehler(HttpStatus.UNAUTHORIZED, UNGUELTIGE_ANMELDEDATEN);
        }
        String alt = bisher.asString();
        if (!passwoerter.pruefen(alt, u.getPasswordHash())) {
            sperre.fehlversuch(u.getUsername());
            throw new ApiFehler(HttpStatus.BAD_REQUEST, BISHERIGES_FALSCH);
        }
        sperre.erfolg(u.getUsername());
        String klartext = neu.asString();
        if (klartext.codePointCount(0, klartext.length()) < MIN_NEUES_PASSWORT) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, NEUES_ZU_KURZ);
        }
        if (klartext.getBytes(StandardCharsets.UTF_8).length > Passwoerter.MAX_BYTES) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, NEUES_ZU_LANG);
        }
        if (klartext.equals(alt)) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, NEUES_GLEICH);
        }
        u.setPasswordHash(passwoerter.hashen(klartext));
        u.setMustChangePassword(false);
        users.save(u);
        return new Anmeldung(tokens.ausstellen(u), Benutzer.von(u));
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
}
