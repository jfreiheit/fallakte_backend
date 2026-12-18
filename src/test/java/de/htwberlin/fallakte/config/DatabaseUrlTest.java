package de.htwberlin.fallakte.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class DatabaseUrlTest {

    @Test
    void zerlegtPrismaUrlMitKodiertemPasswort() {
        var u = DatabaseUrl.parse("postgresql://fallakte:geh%C3%BCim%2Bx@localhost:5432/gaw?schema=public");
        assertThat(u.jdbcUrl()).isEqualTo("jdbc:postgresql://localhost:5432/gaw?currentSchema=public");
        assertThat(u.benutzer()).isEqualTo("fallakte");
        assertThat(u.passwort()).isEqualTo("gehüim+x");
    }

    @Test
    void plusBleibtPlusUndOhnePortUndSchema() {
        var u = DatabaseUrl.parse("postgres://u:a+b@db.example.org/gaw");
        assertThat(u.jdbcUrl()).isEqualTo("jdbc:postgresql://db.example.org/gaw");
        assertThat(u.passwort()).isEqualTo("a+b");
    }

    @Test
    void ohneZugangsdaten() {
        var u = DatabaseUrl.parse("postgresql://localhost:5432/gaw");
        assertThat(u.benutzer()).isNull();
        assertThat(u.passwort()).isNull();
    }

    @Test
    void passwortErscheintNichtInToString() {
        assertThat(DatabaseUrl.parse("postgresql://u:streng-geheim@h/db").toString()).doesNotContain("streng-geheim");
    }

    @Test
    void lehntFalscheUrlsAb() {
        assertThatThrownBy(() -> DatabaseUrl.parse("mysql://u:p@h/db")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> DatabaseUrl.parse("postgresql://h")).isInstanceOf(IllegalArgumentException.class);
    }
}
