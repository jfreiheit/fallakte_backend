package de.htwberlin.fallakte.common;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.module.SimpleModule;

/**
 * JSON-Ausgabe wie beim Express-Backend: Zeitstempel als {@code 2026-12-03T08:46:28.120Z} – UTC und
 * <b>immer</b> drei Nachkommastellen (JavaScript {@code Date.toISOString()}). Die Standardausgabe von Java ließe
 * Nullen am Ende weg ({@code …28.12Z}, {@code …28Z}).
 */
@Configuration(proxyBeanMethods = false)
public class JsonKonfig {

    /** Wird von Spring erzeugt. */
    public JsonKonfig() {
        // keine Initialisierung nötig
    }

    /** Format von {@code Date.toISOString()}. */
    public static final DateTimeFormatter ISO_MILLIS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    /** {@return Jackson-Modul mit dem Zeitstempel-Format; Spring Boot registriert es automatisch} */
    @Bean
    public SimpleModule zeitstempelWieJavaScript() {
        var modul = new SimpleModule("zeitstempel-wie-javascript");
        modul.addSerializer(Instant.class, new ValueSerializer<Instant>() {
            @Override
            public void serialize(Instant wert, JsonGenerator gen, SerializationContext ctxt) {
                gen.writeString(ISO_MILLIS.format(wert));
            }
        });
        return modul;
    }
}
