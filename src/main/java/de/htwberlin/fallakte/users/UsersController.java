package de.htwberlin.fallakte.users;

import de.htwberlin.fallakte.doku.Anfragen;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import de.htwberlin.fallakte.auth.Passwoerter;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.cases.BemCaseRepository;
import de.htwberlin.fallakte.common.ApiFehler;
import de.htwberlin.fallakte.common.JsWerte;
import java.time.Instant;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

/**
 * Benutzerverwaltung für Admins: Fallmanager auflisten, anlegen, Passwort zurücksetzen, löschen ({@code /api/users}).
 *
 * <p>Die Rolle Admin prüft bereits der {@link de.htwberlin.fallakte.auth.AuthFilter}. Admins selbst werden hier
 * weder angezeigt noch angelegt noch gelöscht.
 */
@RestController
@RequestMapping("/api/users")
public class UsersController {

    static final String FEHLENDE_ANGABEN = "Benutzername und Passwort sind erforderlich.";
    static final String PASSWORT_ZU_KURZ = "Passwort muss mindestens 6 Zeichen haben.";
    static final String PASSWORT_FEHLT = "Passwort ist erforderlich.";
    static final String NAME_VERGEBEN = "Benutzername bereits vergeben.";
    static final String NICHT_GEFUNDEN = "Benutzer nicht gefunden.";
    /** Mindestlänge neuer Passwörter (wie im Express-Backend). */
    static final int MIN_PASSWORT = 6;

    private final UserRepository users;
    private final BemCaseRepository cases;
    private final Passwoerter passwoerter;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param users Benutzer
     * @param cases Fälle (für die Fallzahl)
     * @param passwoerter Hashing
     */
    public UsersController(UserRepository users, BemCaseRepository cases, Passwoerter passwoerter) {
        this.users = users;
        this.cases = cases;
        this.passwoerter = passwoerter;
    }

    /**
     * Benutzer ohne Passwort-Hash.
     *
     * @param id ID
     * @param username Anmeldename
     * @param role Rolle
     * @param createdAt angelegt am
     * @param mustChangePassword {@code true}, solange das Startpasswort nicht geändert wurde
     */
    public record Benutzer(Integer id, String username, UserRole role, Instant createdAt, boolean mustChangePassword) {

        static Benutzer von(User u) {
            return new Benutzer(u.getId(), u.getUsername(), u.getRole(), u.getCreatedAt(), u.isMustChangePassword());
        }
    }

    /**
     * Eintrag der Übersicht (Feldname {@code _count} wie bei Prisma).
     *
     * @param id ID
     * @param username Anmeldename
     * @param role Rolle
     * @param createdAt angelegt am
     * @param mustChangePassword {@code true}, solange das Startpasswort nicht geändert wurde
     * @param _count Anzahl zugeordneter Fälle
     */
    public record Eintrag(Integer id, String username, UserRole role, Instant createdAt, boolean mustChangePassword,
            Anzahl _count) {
    }

    /**
     * Antwort auf das Löschen eines Fallmanagers.
     *
     * @param cases Anzahl der Fälle des Fallmanagers
     */
    public record Anzahl(long cases) {
    }

    /**
     * Alle Fallmanager, nach Anmeldename sortiert, mit Anzahl ihrer Fälle.
     *
     * @param angemeldet Admin
     * @return Liste der Fallmanager
     */
    @GetMapping
    @Transactional(readOnly = true)
    public List<Eintrag> liste(TokenInhalt angemeldet) {
        return users.findByRoleOrderByUsernameAsc(UserRole.fallmanager).stream()
                .map(u -> new Eintrag(u.getId(), u.getUsername(), u.getRole(), u.getCreatedAt(),
                        u.isMustChangePassword(), new Anzahl(cases.countByUserId(u.getId()))))
                .toList();
    }

    /**
     * Legt einen Fallmanager an. Eine im Body angegebene Rolle wird ignoriert.
     *
     * @param angemeldet Admin
     * @param body {@code {"username": "…", "password": "…"}}
     * @return der neue Benutzer (201)
     * @throws ApiFehler 400 bei fehlenden Angaben oder zu kurzem Passwort, 409 bei vergebenem Namen
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.BenutzerAnlegen.class)))
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Benutzer anlegen(TokenInhalt angemeldet, @RequestBody(required = false) JsonNode body) {
        JsonNode name = JsWerte.feld(body, "username");
        JsonNode passwort = JsWerte.feld(body, "password");
        if (JsWerte.falsy(name) || JsWerte.falsy(passwort)) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, FEHLENDE_ANGABEN);
        }
        String klartext = JsWerte.text(passwort);
        if (klartext.length() < MIN_PASSWORT) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, PASSWORT_ZU_KURZ);
        }
        String anmeldename = JsWerte.text(name);
        if (users.findByUsername(anmeldename).isPresent()) {
            throw new ApiFehler(HttpStatus.CONFLICT, NAME_VERGEBEN);
        }
        try {
            return Benutzer.von(users.saveAndFlush(
                    new User(anmeldename, passwoerter.hashen(klartext), UserRole.fallmanager)));
        } catch (DataIntegrityViolationException e) {
            // gleichzeitig angelegt: eindeutiger Index in der Datenbank greift
            throw new ApiFehler(HttpStatus.CONFLICT, NAME_VERGEBEN);
        }
    }

    /**
     * Vergibt einem Fallmanager ein neues Startpasswort (z.&nbsp;B. wenn er sein Passwort vergessen hat). Beim
     * nächsten Login muss er es ändern (AK4 in #38, ADR 0009). Bestehende Tokens laufen bis zu ihrem Ablauf weiter.
     *
     * @param angemeldet Admin
     * @param id Benutzer-ID
     * @param body {@code {"password": "…"}}
     * @return 204 ohne Inhalt
     * @throws ApiFehler 400 bei fehlendem oder zu kurzem Passwort, 404, wenn es keinen Fallmanager mit dieser ID gibt
     */
    @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(mediaType = "application/json",
            schema = @Schema(implementation = Anfragen.Startpasswort.class)))
    @PostMapping("/{id}/password")
    @Transactional
    public ResponseEntity<Void> passwortZuruecksetzen(TokenInhalt angemeldet, @PathVariable int id,
            @RequestBody(required = false) JsonNode body) {
        User u = users.findById(id).filter(x -> x.getRole() == UserRole.fallmanager)
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
        JsonNode passwort = JsWerte.feld(body, "password");
        if (JsWerte.falsy(passwort)) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, PASSWORT_FEHLT);
        }
        String klartext = JsWerte.text(passwort);
        if (klartext.length() < MIN_PASSWORT) {
            throw new ApiFehler(HttpStatus.BAD_REQUEST, PASSWORT_ZU_KURZ);
        }
        u.setPasswordHash(passwoerter.hashen(klartext));
        u.setMustChangePassword(true);
        users.save(u);
        return ResponseEntity.noContent().build();
    }

    /**
     * Löscht einen Fallmanager. Seine Fälle bleiben erhalten (Datenbank setzt {@code userId} auf {@code null}).
     *
     * <p>Abweichung vom Express-Backend, bewusst: Admin-Konten lassen sich hier nicht löschen (404) – sonst könnte
     * ein Admin sich selbst oder den letzten Admin entfernen.
     *
     * @param angemeldet Admin
     * @param id Benutzer-ID
     * @return 204 ohne Inhalt
     * @throws ApiFehler 404, wenn es keinen Fallmanager mit dieser ID gibt
     */
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> loeschen(TokenInhalt angemeldet, @PathVariable int id) {
        User u = users.findById(id).filter(x -> x.getRole() == UserRole.fallmanager)
                .orElseThrow(() -> new ApiFehler(HttpStatus.NOT_FOUND, NICHT_GEFUNDEN));
        users.delete(u);
        return ResponseEntity.noContent().build();
    }
}
