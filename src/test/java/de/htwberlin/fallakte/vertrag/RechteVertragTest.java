package de.htwberlin.fallakte.vertrag;

import static de.htwberlin.fallakte.vertrag.Api.*;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

/**
 * Zugriffsschutz für <b>jede</b> Route der API: ohne Token 401, falsche Rolle 403, fremder Fall 404.
 *
 * <p>{@link #ROUTEN} ist die vollständige Liste aller Endpunkte. Wer eine Route hinzufügt, trägt sie hier ein –
 * {@link #alleRoutenSindEingetragen()} zählt mit. Die übrigen Vertragstests prüfen 400er und Inhalte je Bereich.
 */
@Vertragstest
class RechteVertragTest {

    /** Was eine Route voraussetzt. */
    enum Schutz {
        /** ohne Anmeldung erreichbar */
        OFFEN,
        /** gültiges Token, jede Rolle */
        ANGEMELDET,
        /** Rolle admin */
        ADMIN,
        /** Rolle fallmanager */
        FALLMANAGER,
        /** Rolle fallmanager und eigener Fall ({@code {fall}} im Pfad) */
        EIGENER_FALL
    }

    /**
     * Eine Route. {@code {fall}} wird durch eine Fall-ID ersetzt, {@code {id}} durch eine beliebige ID. {@code body}
     * ist ein gültiger Body, damit beim fremden Fall nicht schon die Eingabeprüfung (400) greift.
     */
    record Route(String methode, String pfad, Schutz schutz, Object body) {

        String fuer(long fall) {
            return pfad.replace("{fall}", Long.toString(fall)).replace("{id}", "1");
        }

        @Override
        public String toString() {
            return methode + " " + pfad;
        }
    }

    static final List<Route> ROUTEN = List.of(
            new Route("GET", "/api/health", Schutz.OFFEN, null),
            new Route("POST", "/api/auth/login", Schutz.OFFEN, null),
            new Route("GET", "/api/auth/me", Schutz.ANGEMELDET, null),
            new Route("POST", "/api/auth/change-password", Schutz.ANGEMELDET, null),
            new Route("GET", "/api/users", Schutz.ADMIN, null),
            new Route("POST", "/api/users", Schutz.ADMIN, null),
            new Route("POST", "/api/users/{id}/password", Schutz.ADMIN, null),
            new Route("DELETE", "/api/users/{id}", Schutz.ADMIN, null),
            new Route("GET", "/api/cases", Schutz.FALLMANAGER, null),
            new Route("POST", "/api/cases", Schutz.FALLMANAGER, null),
            new Route("GET", "/api/cases/{fall}", Schutz.EIGENER_FALL, null),
            new Route("PATCH", "/api/cases/{fall}", Schutz.EIGENER_FALL, Map.of("vorname", "X")),
            new Route("DELETE", "/api/cases/{fall}", Schutz.EIGENER_FALL, null),
            new Route("GET", "/api/cases/{fall}/documents", Schutz.EIGENER_FALL, null),
            new Route("POST", "/api/cases/{fall}/documents", Schutz.EIGENER_FALL, Map.of("type", "info")),
            new Route("GET", "/api/cases/{fall}/kfza", Schutz.EIGENER_FALL, null),
            new Route("POST", "/api/cases/{fall}/kfza", Schutz.EIGENER_FALL, Map.of("answers", Map.of("F1", 1))),
            new Route("GET", "/api/cases/{fall}/kfza/entwurf", Schutz.EIGENER_FALL, null),
            new Route("PUT", "/api/cases/{fall}/kfza/entwurf", Schutz.EIGENER_FALL, Map.of("answers", Map.of("F1", 1))),
            new Route("DELETE", "/api/cases/{fall}/kfza/entwurf", Schutz.EIGENER_FALL, null),
            new Route("PATCH", "/api/cases/{fall}/kfza/{id}/massnahmen", Schutz.EIGENER_FALL, Map.of("massnahmen", Map.of())),
            new Route("GET", "/api/cases/{fall}/attachments", Schutz.EIGENER_FALL, null),
            new Route("POST", "/api/cases/{fall}/attachments", Schutz.EIGENER_FALL, null),
            new Route("GET", "/api/cases/{fall}/attachments/{id}/download", Schutz.EIGENER_FALL, null),
            new Route("DELETE", "/api/cases/{fall}/attachments/{id}", Schutz.EIGENER_FALL, null),
            new Route("GET", "/api/cases/{fall}/termine", Schutz.EIGENER_FALL, null),
            new Route("POST", "/api/cases/{fall}/termine", Schutz.EIGENER_FALL,
                    Map.of("docType", "info", "datum", "2026-12-10")),
            new Route("PATCH", "/api/cases/{fall}/termine/{id}", Schutz.EIGENER_FALL, Map.of("notiz", "x")),
            new Route("DELETE", "/api/cases/{fall}/termine/{id}", Schutz.EIGENER_FALL, null));

    static String admin;
    static String maria;
    static String stefan;
    static long stefanFall;

    @BeforeAll
    static void vorbereiten() {
        admin = token("admin");
        maria = token("maria.koch");
        stefan = token("stefan.berger");
        stefanFall = neuerFall(stefan, "FremdRechte");
    }

    static Stream<Route> geschuetzt() {
        return ROUTEN.stream().filter(r -> r.schutz() != Schutz.OFFEN);
    }

    static Stream<Route> nurAdmin() {
        return ROUTEN.stream().filter(r -> r.schutz() == Schutz.ADMIN);
    }

    static Stream<Route> nurFallmanager() {
        return ROUTEN.stream().filter(r -> r.schutz() == Schutz.FALLMANAGER || r.schutz() == Schutz.EIGENER_FALL);
    }

    static Stream<Route> mitFall() {
        return ROUTEN.stream().filter(r -> r.schutz() == Schutz.EIGENER_FALL);
    }

    /** 1 Health + 3 Auth + 4 Benutzer + 5 Fälle + 2 Formulare + 6 KFZA + 4 Anhänge + 4 Termine (vgl. README). */
    @Test
    void alleRoutenSindEingetragen() {
        assertThat(ROUTEN).hasSize(29).doesNotHaveDuplicates();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("geschuetzt")
    void ohneTokenLiefert401(Route r) {
        send(r.methode(), r.fuer(stefanFall), null, r.body()).fehler(401, "Nicht authentifiziert.");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nurAdmin")
    void fallmanagerAufAdminRoutenLiefert403(Route r) {
        send(r.methode(), r.fuer(stefanFall), maria, r.body()).fehler(403, "Keine Berechtigung.");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("nurFallmanager")
    void adminAufFallRoutenLiefert403(Route r) {
        send(r.methode(), r.fuer(stefanFall), admin, r.body()).fehler(403, "Keine Berechtigung.");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mitFall")
    void fremderFallLiefert404(Route r) {
        send(r.methode(), r.fuer(stefanFall), maria, r.body()).fehler(404, "Fall nicht gefunden.");
        var f = get("/api/cases/" + stefanFall, stefan).ok(200);
        assertThat(f.get("vorname").asString()).as("fremder Fall unverändert").isEqualTo("Vertrag");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("mitFall")
    void unbekannterFallLiefert404(Route r) {
        send(r.methode(), r.fuer(999_999), maria, r.body()).fehler(404, "Fall nicht gefunden.");
    }
}
