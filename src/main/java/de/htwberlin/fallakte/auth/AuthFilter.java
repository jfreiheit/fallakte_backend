package de.htwberlin.fallakte.auth;

import de.htwberlin.fallakte.common.Fehler;
import de.htwberlin.fallakte.users.UserRole;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

/**
 * Prüft Token und Rolle anhand des Pfads – vor jedem Controller und auch für Pfade, die es nicht gibt.
 *
 * <p>Regeln wie im Express-Backend:
 * <table>
 * <caption>Schutz je Pfad</caption>
 * <tr><th>Pfad</th><th>Voraussetzung</th></tr>
 * <tr><td>{@code GET /api/auth/me}, {@code POST /api/auth/change-password}</td><td>gültiges Token</td></tr>
 * <tr><td>{@code /api/users}, {@code /api/users/…}</td><td>gültiges Token, Rolle {@code admin}</td></tr>
 * <tr><td>{@code /api/cases}, {@code /api/cases/…}</td><td>gültiges Token, Rolle {@code fallmanager}</td></tr>
 * <tr><td>alles andere</td><td>keine</td></tr>
 * </table>
 * Reihenfolge der Antworten: erst 401 (kein/ungültiges Token), dann 403 (falsche Rolle), dann 403 „Bitte zuerst ein
 * eigenes Passwort vergeben.“ (Token mit {@code mustChangePassword}, ADR 0009), dann erst 404 o.&nbsp;Ä.
 * aus dem Controller. Pfade werden ohne Beachtung der Groß-/Kleinschreibung verglichen, damit eine andere
 * Schreibweise den Schutz nie umgeht. Der geprüfte {@link TokenInhalt} liegt danach im Request-Attribut
 * {@link #ATTRIBUT}.
 */
@Component
public class AuthFilter extends OncePerRequestFilter {

    /** Name des Request-Attributs mit dem {@link TokenInhalt}. */
    public static final String ATTRIBUT = TokenInhalt.class.getName();

    private static final String PRAEFIX = "Bearer ";
    private static final UrlPathHelper PFADE = new UrlPathHelper();

    private final TokenDienst tokens;

    /**
     * Wird von Spring mit den benötigten Abhängigkeiten erzeugt.
     *
     * @param tokens Token-Prüfung
     */
    public AuthFilter(TokenDienst tokens) {
        this.tokens = tokens;
    }

    /** Was ein Pfad verlangt. */
    public enum Schutz {
        /** Ohne Anmeldung. */
        OFFEN,
        /** Gültiges Token, jede Rolle. */
        ANGEMELDET,
        /** Gültiges Token, Rolle admin. */
        ADMIN,
        /** Gültiges Token, Rolle fallmanager. */
        FALLMANAGER
    }

    /**
     * Bestimmt, welche Anmeldung eine Anfrage braucht. Wird auch von der OpenAPI-Doku genutzt (ADR 0010).
     *
     * @param methode HTTP-Methode
     * @param pfad Pfad innerhalb der Anwendung
     * @return Schutzstufe des Pfads
     */
    public static Schutz schutz(String methode, String pfad) {
        String p = pfad.toLowerCase(Locale.ROOT);
        if (unter(p, "/api/cases")) {
            return Schutz.FALLMANAGER;
        }
        if (unter(p, "/api/users")) {
            return Schutz.ADMIN;
        }
        if ("GET".equalsIgnoreCase(methode) && (p.equals("/api/auth/me") || p.equals("/api/auth/me/"))) {
            return Schutz.ANGEMELDET;
        }
        if ("POST".equalsIgnoreCase(methode)
                && (p.equals("/api/auth/change-password") || p.equals("/api/auth/change-password/"))) {
            return Schutz.ANGEMELDET;
        }
        return Schutz.OFFEN;
    }

    private static boolean unter(String pfad, String basis) {
        return pfad.equals(basis) || pfad.startsWith(basis + "/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Schutz schutz = schutz(request.getMethod(), PFADE.getPathWithinApplication(request));
        if (schutz == Schutz.OFFEN) {
            chain.doFilter(request, response);
            return;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(PRAEFIX) || header.substring(PRAEFIX.length()).isBlank()) {
            fehler(response, HttpServletResponse.SC_UNAUTHORIZED, Fehler.NICHT_AUTHENTIFIZIERT);
            return;
        }
        Optional<TokenInhalt> inhalt = tokens.pruefen(header.substring(PRAEFIX.length()).trim());
        if (inhalt.isEmpty()) {
            fehler(response, HttpServletResponse.SC_UNAUTHORIZED, Fehler.TOKEN_UNGUELTIG);
            return;
        }
        UserRole rolle = inhalt.get().role();
        if ((schutz == Schutz.ADMIN && rolle != UserRole.admin)
                || (schutz == Schutz.FALLMANAGER && rolle != UserRole.fallmanager)) {
            fehler(response, HttpServletResponse.SC_FORBIDDEN, Fehler.KEINE_BERECHTIGUNG);
            return;
        }
        if (schutz != Schutz.ANGEMELDET && inhalt.get().mustChangePassword()) {
            fehler(response, HttpServletResponse.SC_FORBIDDEN, Fehler.PASSWORT_AENDERN);
            return;
        }
        request.setAttribute(ATTRIBUT, inhalt.get());
        chain.doFilter(request, response);
    }

    private static void fehler(HttpServletResponse response, int status, String meldung) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(new Fehler(meldung).alsJson());
    }
}
