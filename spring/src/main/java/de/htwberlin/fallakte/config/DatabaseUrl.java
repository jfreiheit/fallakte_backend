package de.htwberlin.fallakte.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

/**
 * Zerlegt eine Verbindungs-URL im Prisma-/libpq-Format in JDBC-URL, Benutzer und Passwort.
 *
 * <p>Beispiel: {@code postgresql://fallakte:geh%C3%BCim@localhost:5432/gaw?schema=public} ergibt
 * {@code jdbc:postgresql://localhost:5432/gaw?currentSchema=public}, Benutzer {@code fallakte},
 * Passwort {@code gehüim}. So nutzt das Spring-Backend dieselbe Umgebungsvariable {@code DATABASE_URL}
 * wie das Express-Backend.
 *
 * @param jdbcUrl JDBC-URL für den PostgreSQL-Treiber
 * @param benutzer Datenbankbenutzer, URL-dekodiert
 * @param passwort Passwort, URL-dekodiert ({@code +} bleibt {@code +})
 */
public record DatabaseUrl(String jdbcUrl, String benutzer, String passwort) {

    /**
     * Liest eine URL der Form {@code postgresql://benutzer:passwort@host:port/datenbank?schema=name}.
     *
     * @param url Wert von {@code DATABASE_URL}; Schema {@code postgresql} oder {@code postgres}
     * @return die zerlegte Verbindung
     * @throws IllegalArgumentException wenn die URL nicht diesem Format entspricht
     */
    public static DatabaseUrl parse(String url) {
        URI uri;
        try {
            uri = URI.create(url.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("DATABASE_URL ist keine gültige URL", e);
        }
        if (!"postgresql".equals(uri.getScheme()) && !"postgres".equals(uri.getScheme())) {
            throw new IllegalArgumentException("DATABASE_URL muss mit postgresql:// beginnen");
        }
        if (uri.getHost() == null || uri.getRawPath() == null || uri.getRawPath().length() < 2) {
            throw new IllegalArgumentException("DATABASE_URL braucht Host und Datenbanknamen");
        }
        String benutzer = null;
        String passwort = null;
        String info = uri.getRawUserInfo();
        if (info != null) {
            int doppelpunkt = info.indexOf(':');
            benutzer = dekodiere(doppelpunkt < 0 ? info : info.substring(0, doppelpunkt));
            passwort = doppelpunkt < 0 ? null : dekodiere(info.substring(doppelpunkt + 1));
        }
        var jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
        if (uri.getPort() > 0) {
            jdbc.append(':').append(uri.getPort());
        }
        jdbc.append(uri.getRawPath());
        String schema = parameter(uri.getRawQuery(), "schema");
        if (schema != null) {
            jdbc.append("?currentSchema=").append(schema);
        }
        return new DatabaseUrl(jdbc.toString(), benutzer, passwort);
    }

    private static String parameter(String query, String name) {
        if (query == null) {
            return null;
        }
        for (String teil : query.split("&")) {
            int gleich = teil.indexOf('=');
            if (gleich > 0 && teil.substring(0, gleich).equals(name)) {
                return teil.substring(gleich + 1);
            }
        }
        return null;
    }

    /** Prozent-Dekodierung ohne die Formular-Regel „+ = Leerzeichen“. */
    private static String dekodiere(String s) {
        return URLDecoder.decode(s.replace("+", "%2B"), StandardCharsets.UTF_8);
    }

    /** Passwort wird in Logs und Fehlermeldungen nie ausgegeben. */
    @Override
    public String toString() {
        return "DatabaseUrl[" + jdbcUrl + ", benutzer=" + benutzer + "]";
    }
}
