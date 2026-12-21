package de.htwberlin.fallakte.auth;

import static de.htwberlin.fallakte.auth.AuthFilter.Schutz.ADMIN;
import static de.htwberlin.fallakte.auth.AuthFilter.Schutz.ANGEMELDET;
import static de.htwberlin.fallakte.auth.AuthFilter.Schutz.FALLMANAGER;
import static de.htwberlin.fallakte.auth.AuthFilter.Schutz.OFFEN;
import static de.htwberlin.fallakte.auth.AuthFilter.schutz;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Schutzstufe je Pfad – wie die Router-Middleware im Express-Backend. */
class AuthFilterTest {

    @Test
    void offenePfade() {
        assertThat(schutz("GET", "/api/health")).isEqualTo(OFFEN);
        assertThat(schutz("POST", "/api/auth/login")).isEqualTo(OFFEN);
        assertThat(schutz("GET", "/api/gibt-es-nicht")).isEqualTo(OFFEN);
        assertThat(schutz("POST", "/api/auth/me")).as("nur GET /me ist geschützt").isEqualTo(OFFEN);
        assertThat(schutz("GET", "/api/casesx")).isEqualTo(OFFEN);
        assertThat(schutz("GET", "/api/usersx")).isEqualTo(OFFEN);
    }

    @Test
    void faelleNurFuerFallmanager() {
        assertThat(schutz("GET", "/api/cases")).isEqualTo(FALLMANAGER);
        assertThat(schutz("POST", "/api/cases/")).isEqualTo(FALLMANAGER);
        assertThat(schutz("GET", "/api/cases/3/documents")).isEqualTo(FALLMANAGER);
        assertThat(schutz("GET", "/api/cases/3/gibt-es-nicht")).isEqualTo(FALLMANAGER);
    }

    @Test
    void benutzerNurFuerAdmin() {
        assertThat(schutz("GET", "/api/users")).isEqualTo(ADMIN);
        assertThat(schutz("DELETE", "/api/users/4")).isEqualTo(ADMIN);
    }

    @Test
    void me() {
        assertThat(schutz("GET", "/api/auth/me")).isEqualTo(ANGEMELDET);
        assertThat(schutz("GET", "/api/auth/me/")).isEqualTo(ANGEMELDET);
    }

    @Test
    void passwortAendernBrauchtNurEinToken() {
        assertThat(schutz("POST", "/api/auth/change-password")).isEqualTo(ANGEMELDET);
        assertThat(schutz("POST", "/api/auth/Change-Password/")).isEqualTo(ANGEMELDET);
        assertThat(schutz("POST", "/api/users/4/password")).isEqualTo(ADMIN);
    }

    @Test
    void andereSchreibweiseUmgehtDenSchutzNicht() {
        assertThat(schutz("GET", "/API/Cases")).isEqualTo(FALLMANAGER);
        assertThat(schutz("GET", "/api/USERS/1")).isEqualTo(ADMIN);
        assertThat(schutz("get", "/api/Auth/Me")).isEqualTo(ANGEMELDET);
    }
}
