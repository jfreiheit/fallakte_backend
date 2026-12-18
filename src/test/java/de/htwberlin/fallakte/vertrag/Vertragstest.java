package de.htwberlin.fallakte.vertrag;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/**
 * Markiert einen API-Vertragstest (US-04.10, #27).
 *
 * <p>Vertragstests laufen nur, wenn {@code -Dcontract.baseUrl=http://host:port} gesetzt ist, und erwarten eine
 * frisch migrierte und mit dem Seed befüllte Datenbank. Sie gelten für das Express- <em>und</em> das
 * Spring-Backend: Was hier steht, ist das verbindliche Verhalten der API.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Tag("vertrag")
@EnabledIfSystemProperty(named = "contract.baseUrl", matches = ".+")
@interface Vertragstest {
}
