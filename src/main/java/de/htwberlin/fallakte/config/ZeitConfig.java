package de.htwberlin.fallakte.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Stellt die Uhr bereit, damit zeitabhängige Logik (Token-Ablauf, Anmeldesperre) testbar bleibt. */
@Configuration(proxyBeanMethods = false)
public class ZeitConfig {

    /** Wird von Spring erzeugt. */
    public ZeitConfig() {
        // keine Initialisierung nötig
    }

    /** {@return Systemuhr in UTC} */
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
