package de.htwberlin.fallakte.config;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Datenbankverbindung aus der Umgebungsvariable {@code DATABASE_URL} (wie beim Express-Backend).
 *
 * <p>Ist {@code DATABASE_URL} nicht gesetzt (z. B. in Tests mit Testcontainers), greift die normale
 * Spring-Boot-Konfiguration.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty("DATABASE_URL")
public class DatabaseUrlConfig {

    /** Wird von Spring erzeugt. */
    public DatabaseUrlConfig() {
        // keine Initialisierung nötig
    }

    /**
     * Connection-Pool zur PostgreSQL-Datenbank.
     *
     * @param databaseUrl Wert von {@code DATABASE_URL}
     * @return Hikari-Pool mit höchstens 5 Verbindungen (gaw hat wenig Arbeitsspeicher)
     */
    @Bean
    public DataSource dataSource(@Value("${DATABASE_URL}") String databaseUrl) {
        DatabaseUrl url = DatabaseUrl.parse(databaseUrl);
        var ds = new HikariDataSource();
        ds.setJdbcUrl(url.jdbcUrl());
        ds.setUsername(url.benutzer());
        ds.setPassword(url.passwort());
        ds.setMaximumPoolSize(5);
        ds.setPoolName("fallakte");
        return ds;
    }
}
