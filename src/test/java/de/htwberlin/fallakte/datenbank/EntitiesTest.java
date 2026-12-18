package de.htwberlin.fallakte.datenbank;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.TestcontainersConfiguration;
import de.htwberlin.fallakte.attachments.Attachment;
import de.htwberlin.fallakte.attachments.AttachmentRepository;
import de.htwberlin.fallakte.cases.BemCase;
import de.htwberlin.fallakte.cases.BemCaseRepository;
import de.htwberlin.fallakte.cases.BemStatus;
import de.htwberlin.fallakte.documents.FormDocument;
import de.htwberlin.fallakte.documents.FormDocumentRepository;
import de.htwberlin.fallakte.kfza.KfzaAssessment;
import de.htwberlin.fallakte.kfza.KfzaAssessmentRepository;
import de.htwberlin.fallakte.termine.Termin;
import de.htwberlin.fallakte.termine.TerminRepository;
import de.htwberlin.fallakte.users.User;
import de.htwberlin.fallakte.users.UserRepository;
import de.htwberlin.fallakte.users.UserRole;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

/** Speichern und Lesen aller Entities gegen das Flyway-Schema in PostgreSQL 17. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Import(TestcontainersConfiguration.class)
class EntitiesTest {

    @Autowired UserRepository users;
    @Autowired BemCaseRepository cases;
    @Autowired FormDocumentRepository documents;
    @Autowired KfzaAssessmentRepository kfza;
    @Autowired AttachmentRepository attachments;
    @Autowired TerminRepository termine;
    @Autowired JdbcTemplate jdbc;

    static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void benutzerUndFallMitEnumArrayUndZeitstempeln() throws InterruptedException {
        User u = users.save(new User("entities.test", "$2a$12$abc", UserRole.fallmanager));
        assertThat(users.findByUsername("entities.test")).get().extracting(User::getRole).isEqualTo(UserRole.fallmanager);
        assertThat(u.getCreatedAt().getNano() % 1_000_000).as("Millisekunden-Genauigkeit").isZero();

        var f = new BemCase();
        f.setVorname("Anna");
        f.setNachname("Becker");
        f.setBerechtigtSeit("12.03.2024");
        f.setStatus(BemStatus.ausstehend);
        f.setInteressenvertretung(List.of("betriebsrat", "schwerbehinderung"));
        f.setUserId(u.getId());
        f = cases.save(f);
        Instant angelegt = f.getUpdatedAt();

        var gelesen = cases.findById(f.getId()).orElseThrow();
        assertThat(gelesen.getStatus()).isEqualTo(BemStatus.ausstehend);
        assertThat(gelesen.getInteressenvertretung()).containsExactly("betriebsrat", "schwerbehinderung");
        assertThat(gelesen.getLetzteAktivitaet()).isEmpty();
        assertThat(gelesen.getCreatedAt()).isEqualTo(f.getCreatedAt());
        assertThat(jdbc.queryForObject("SELECT status::text FROM cases WHERE id = ?", String.class, f.getId())).isEqualTo("ausstehend");
        assertThat(cases.findByUserIdOrderByIdAsc(u.getId())).hasSize(1);

        Thread.sleep(5);
        gelesen.setVorname("Anne");
        var geaendert = cases.saveAndFlush(gelesen);
        assertThat(geaendert.getUpdatedAt()).isAfter(angelegt);
    }

    @Test
    void zeitstempelWerdenInUtcGespeichert() {
        var f = neuerFall();
        var t = termine.save(new Termin(f.getId(), "info", Instant.parse("2026-12-10T09:30:00.123Z"), "geplant", ""));
        assertThat(jdbc.queryForObject("SELECT to_char(datum, 'YYYY-MM-DD\"T\"HH24:MI:SS.MS') FROM termine WHERE id = ?",
                String.class, t.getId())).as("ohne Zeitzonen-Verschiebung").isEqualTo("2026-12-10T09:30:00.123");
        assertThat(termine.findById(t.getId()).orElseThrow().getDatum()).isEqualTo(Instant.parse("2026-12-10T09:30:00.123Z"));
    }

    @Test
    void jsonInhalteBleibenErhalten() throws Exception {
        var f = neuerFall();
        String payload = "{\"text\":\"Grüße\",\"liste\":[1,{\"a\":null}],\"ja\":true}";
        var d = documents.save(new FormDocument(f.getId(), "info", payload));
        assertThat(JSON.readTree(documents.findById(d.getId()).orElseThrow().getPayload())).isEqualTo(JSON.readTree(payload));

        var k = kfza.save(new KfzaAssessment(f.getId(), "energie", "{\"F1\":4}", "[{\"text\":\"Lärm\"}]", 2, 26));
        var kg = kfza.findById(k.getId()).orElseThrow();
        assertThat(JSON.readTree(kg.getAnswers())).isEqualTo(JSON.readTree("{\"F1\":4}"));
        assertThat(JSON.readTree(kg.getCustomBelastungen())).isEqualTo(JSON.readTree("[{\"text\":\"Lärm\"}]"));
        assertThat(jdbc.queryForObject("SELECT jsonb_typeof(payload) FROM form_documents WHERE id = ?", String.class, d.getId()))
                .isEqualTo("object");
    }

    @Test
    void anhangUndLoeschkaskade() {
        var f = neuerFall();
        attachments.save(new Attachment(f.getId(), "info", "Ärztlicher Bericht.pdf", java.util.UUID.randomUUID() + ".pdf",
                "application/pdf", 9));
        assertThat(attachments.findByCaseIdAndDocTypeOrderByUploadedAtDesc(f.getId(), "info"))
                .singleElement().extracting(Attachment::getFilename).isEqualTo("Ärztlicher Bericht.pdf");
        cases.deleteById(f.getId());
        cases.flush();
        assertThat(attachments.findByCaseIdOrderByUploadedAtDesc(f.getId())).as("ON DELETE CASCADE").isEmpty();
    }

    @Test
    void altdatenOhneInteressenvertretungSindLesbar() {
        Integer id = jdbc.queryForObject("""
                INSERT INTO cases (vorname, nachname, "berechtigtSeit", abteilung, "updatedAt", interessenvertretung)
                VALUES ('Alt', 'Daten', '01.01.2024', '', now(), NULL) RETURNING id""", Integer.class);
        assertThat(cases.findById(id).orElseThrow().getInteressenvertretung()).isNull();
    }

    private BemCase neuerFall() {
        var f = new BemCase();
        f.setVorname("T");
        f.setNachname("Test");
        f.setBerechtigtSeit("1.1.2026");
        return cases.save(f);
    }
}
