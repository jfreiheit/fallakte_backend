package de.htwberlin.fallakte.kfza;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.HttpTestBasis;
import de.htwberlin.fallakte.users.UserRole;
import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** KFZA-Entwurf und Maßnahmen (#83) – Details, die die Vertragstests nicht abdecken. */
class KfzaEntwurfIntegrationTest extends HttpTestBasis {

    @Autowired
    KfzaAssessmentRepository kfza;

    private String fm;
    private long fall;

    @BeforeEach
    void vorbereiten() throws Exception {
        fm = token(neuerBenutzer(UserRole.fallmanager));
        fall = anfrage("POST", "/api/cases", fm, Map.of("vorname", "E", "nachname", "I")).json().get("id").asLong();
    }

    @Test
    void gleichzeitigesSpeichernErgibtEinenEntwurf() throws Exception {
        var pool = Executors.newFixedThreadPool(16);
        try {
            for (int runde = 0; runde < 5; runde++) {
                long f = anfrage("POST", "/api/cases", fm, Map.of("vorname", "G", "nachname", "R" + runde)).json()
                        .get("id").asLong();
                var start = new CountDownLatch(1);
                var aufgaben = new ArrayList<Callable<Integer>>();
                for (int i = 1; i <= 16; i++) {
                    int wert = i % 5 + 1;
                    aufgaben.add(() -> {
                        start.await();
                        return anfrage("PUT", "/api/cases/" + f + "/kfza/entwurf", fm,
                                Map.of("answers", Map.of("F1", wert))).status();
                    });
                }
                var ergebnisse = aufgaben.stream().map(pool::submit).toList();
                start.countDown();
                for (var e : ergebnisse) {
                    assertThat(e.get()).as("Runde " + runde).isEqualTo(200);
                }
                assertThat(kfza.findAll().stream()
                        .filter(k -> k.getCaseId() == f && KfzaAssessment.ENTWURF.equals(k.getStatus())))
                        .hasSize(1);
            }
        } finally {
            pool.shutdown();
        }
    }

    @Test
    void entwurfAendertNichtDieLetzteAktivitaet() throws Exception {
        String vorher = anfrage("GET", "/api/cases/" + fall, fm, null).json().get("updatedAt").asString();
        anfrage("PUT", "/api/cases/" + fall + "/kfza/entwurf", fm, Map.of("answers", Map.of("F1", 1)));
        assertThat(anfrage("GET", "/api/cases/" + fall, fm, null).json().get("updatedAt").asString()).isEqualTo(vorher);
    }

    @Test
    void massnahmenAendernVermerktAktivitaetUndUpdatedAt() throws Exception {
        var k = anfrage("POST", "/api/cases/" + fall + "/kfza", fm, Map.of("answers", Map.of("F1", 5))).json();
        String vorherFall = anfrage("GET", "/api/cases/" + fall, fm, null).json().get("updatedAt").asString();
        Thread.sleep(5);
        var g = anfrage("PATCH", "/api/cases/" + fall + "/kfza/" + k.get("id").asLong() + "/massnahmen", fm,
                Map.of("massnahmen", Map.of("F1", Map.of("titel", "Gespräch")))).json();
        assertThat(g.get("updatedAt").asString()).isNotEqualTo(k.get("updatedAt").asString());
        assertThat(anfrage("GET", "/api/cases/" + fall, fm, null).json().get("updatedAt").asString())
                .isNotEqualTo(vorherFall);
    }

    @Test
    void abgeschlosseneAuswertungBleibtBeimNaechstenEntwurfUnveraendert() throws Exception {
        var k = anfrage("POST", "/api/cases/" + fall + "/kfza", fm, Map.of("answers", Map.of("F1", 5))).json();
        var e = anfrage("PUT", "/api/cases/" + fall + "/kfza/entwurf", fm, Map.of("answers", Map.of("F1", 1))).json();
        assertThat(e.get("id").asLong()).isNotEqualTo(k.get("id").asLong());
        var liste = anfrage("GET", "/api/cases/" + fall + "/kfza", fm, null).json();
        assertThat(liste.size()).isEqualTo(1);
        assertThat(liste.get(0).get("answers")).isEqualTo(JSON.readTree("{\"F1\":5}"));
    }

    @Test
    void entwurfWirdMitDemFallGeloescht() throws Exception {
        anfrage("PUT", "/api/cases/" + fall + "/kfza/entwurf", fm, Map.of());
        assertThat(anfrage("DELETE", "/api/cases/" + fall, fm, null).status()).isEqualTo(204);
        assertThat(kfza.findAll().stream().filter(k -> k.getCaseId() == fall)).isEmpty();
    }

    @Test
    void inhaltSetzenAufAbgeschlossenerAuswertungIstVerboten() {
        var k = new KfzaAssessment(1, "", "{}", "[]", 0, 0);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> k.inhaltSetzen("", "{}", "[]", "{}", 0, 0))
                .isInstanceOf(IllegalStateException.class);
    }
}
