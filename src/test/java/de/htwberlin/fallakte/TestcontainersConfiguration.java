package de.htwberlin.fallakte;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** PostgreSQL 17 im Container für Tests – dieselbe Hauptversion wie in Produktion. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    /** @return Datenbank-Container; Spring Boot verbindet sich automatisch */
    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17");
    }
}
