package de.htwberlin.fallakte.datenbank;

import static org.assertj.core.api.Assertions.assertThat;

import de.htwberlin.fallakte.FallakteApplication;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Sichert die Übernahme der Produktionsdatenbank (US-04.2, #19, ADR 0004).
 *
 * <ul>
 *   <li>Eine Datenbank wie in Produktion – erzeugt mit den <em>originalen Prisma-Migrationen</em> und mit Daten –
 *       wird von Flyway per Baseline übernommen: V1 läuft dort nicht, die Daten bleiben unverändert, die späteren
 *       Migrationen (ab V2, #83) laufen, Hibernate akzeptiert das Schema. Bestehende Konten müssen danach ihr
 *       Passwort ändern (V3, #39).</li>
 *   <li>Eine leere Datenbank, die Flyway nur bis V1 aufbaut, hat <em>exakt</em> dasselbe Schema wie die
 *       Prisma-Datenbank (Vergleich per {@code pg_dump --schema-only}). Die Referenz {@code prisma_referenz} wird von
 *       keiner Anwendung angefasst.</li>
 * </ul>
 */
@Testcontainers
class FlywayBaselineTest {

    @Container
    static final PostgreSQLContainer PG = new PostgreSQLContainer("postgres:17");

    /** Frühere Prisma-Migrationen des Express-Backends, als Testdaten im Repo (Maven läuft im Projektordner). */
    static final Path PRISMA_MIGRATIONEN = Path.of("src", "test", "resources", "prisma-migrationen");

    @BeforeAll
    static void datenbankenAnlegen() throws Exception {
        try (Connection c = verbindung("test")) {
            c.createStatement().execute("CREATE DATABASE wie_produktion");
            c.createStatement().execute("CREATE DATABASE prisma_referenz");
            c.createStatement().execute("CREATE DATABASE nur_flyway");
        }
        for (String db : List.of("wie_produktion", "prisma_referenz")) {
            prismaDatenbank(db);
        }
    }

    static void prismaDatenbank(String db) throws Exception {
        try (Connection c = verbindung(db)) {
            // Prisma-Buchhaltungstabelle wie in Produktion (Inhalt für Flyway unerheblich)
            c.createStatement().execute("CREATE TABLE \"_prisma_migrations\" (id VARCHAR(36) PRIMARY KEY, migration_name VARCHAR(255) NOT NULL)");
            for (Path sql : prismaMigrationen()) {
                c.createStatement().execute(Files.readString(sql));
                c.createStatement().execute("INSERT INTO \"_prisma_migrations\" VALUES (gen_random_uuid(), '"
                        + sql.getParent().getFileName() + "')");
            }
            c.createStatement().execute("""
                    INSERT INTO users (username, "passwordHash", role) VALUES ('maria.koch', '$2a$12$x', 'fallmanager');
                    INSERT INTO cases (vorname, nachname, "berechtigtSeit", abteilung, "updatedAt", "userId", interessenvertretung)
                      VALUES ('Anna', 'Becker', '12.03.2024', 'Vertrieb', now(), 1, ARRAY['betriebsrat']);
                    INSERT INTO form_documents ("caseId", type, payload, "updatedAt") VALUES (1, 'info', '{"a":1}', now());
                    INSERT INTO kfza_assessments ("caseId", sektor, answers, "customBelastungen", "criticalCount", "totalQuestions", "createdAt")
                      VALUES (1, 'gala', '{"F1":4}', '[{"desc":"Lärm","value":4}]', 1, 26, '2026-11-02 10:00:00');
                    """);
        }
    }

    @Test
    void produktionsdatenbankWirdPerBaselineUebernommen() throws Exception {
        String vorher = inhalt("wie_produktion");
        starteAnwendungGegen("wie_produktion");

        try (Connection c = verbindung("wie_produktion")) {
            var rs = c.createStatement().executeQuery("SELECT version, type FROM flyway_schema_history ORDER BY installed_rank");
            var eintraege = new ArrayList<String>();
            while (rs.next()) {
                eintraege.add(rs.getString(1) + "/" + rs.getString(2));
            }
            assertThat(eintraege).as("Baseline statt V1, danach die späteren Migrationen")
                    .containsExactly("1/BASELINE", "2/SQL", "3/SQL");

            // V3 (#39, AK5 in #38): auch die vorhandenen Konten müssen beim nächsten Login ein neues Passwort vergeben
            var u = c.createStatement().executeQuery("SELECT bool_and(\"mustChangePassword\") FROM users");
            assertThat(u.next()).isTrue();
            assertThat(u.getBoolean(1)).isTrue();

            // V2 (#83): bestehende Auswertungen sind abgeschlossen, ohne Maßnahmen, updatedAt = createdAt
            var k = c.createStatement().executeQuery(
                    "SELECT status, massnahmen::text, \"updatedAt\" = \"createdAt\" FROM kfza_assessments");
            assertThat(k.next()).isTrue();
            assertThat(k.getString(1)).isEqualTo("abgeschlossen");
            assertThat(k.getString(2)).isEqualTo("{}");
            assertThat(k.getBoolean(3)).isTrue();
        }
        assertThat(inhalt("wie_produktion")).as("Daten unverändert").isEqualTo(vorher);
    }

    @Test
    void flywayV1ErzeugtDasselbeSchemaWiePrisma() throws Exception {
        Flyway.configure().dataSource(url("nur_flyway"), PG.getUsername(), PG.getPassword()).target("1").load().migrate();
        String prisma = schema("prisma_referenz");
        assertThat(prisma).as("Vergleich ist nicht leer")
                .contains("CREATE TABLE public.cases", "CREATE TYPE public.\"BemStatus\"", "cases_userId_fkey");
        assertThat(schema("nur_flyway")).isEqualTo(prisma);
    }

    @Test
    void leereDatenbankWirdVollstaendigAufgebaut() throws Exception {
        try (Connection c = verbindung("test")) {
            c.createStatement().execute("CREATE DATABASE leer");
        }
        starteAnwendungGegen("leer");
        try (Connection c = verbindung("leer")) {
            var rs = c.createStatement().executeQuery("SELECT version FROM flyway_schema_history ORDER BY installed_rank");
            var versionen = new ArrayList<String>();
            while (rs.next()) {
                versionen.add(rs.getString(1));
            }
            assertThat(versionen).containsExactly("1", "2", "3");
        }
    }

    // ---------------------------------------------------------------------------------------------------

    static List<Path> prismaMigrationen() throws Exception {
        try (Stream<Path> s = Files.list(PRISMA_MIGRATIONEN)) {
            var liste = s.filter(Files::isDirectory).sorted().map(d -> d.resolve("migration.sql")).toList();
            assertThat(liste).as("Prisma-Migrationen gefunden").hasSize(5);
            return liste;
        }
    }

    /** Startet die echte Anwendung (ohne Webserver) gegen die Datenbank: Flyway + Hibernate-Validierung. */
    static void starteAnwendungGegen(String db) {
        try (var ctx = new SpringApplicationBuilder(FallakteApplication.class)
                .web(WebApplicationType.NONE)
                .properties("spring.datasource.url=" + url(db), "spring.datasource.username=" + PG.getUsername(),
                        "spring.datasource.password=" + PG.getPassword())
                .run()) {
            assertThat(ctx.isRunning()).isTrue();
        }
    }

    static String url(String db) {
        return PG.getJdbcUrl().replace("/" + PG.getDatabaseName(), "/" + db);
    }

    static Connection verbindung(String db) throws Exception {
        return DriverManager.getConnection(url(db), PG.getUsername(), PG.getPassword());
    }

    /** Alle Nutzdaten als Text – zum Vergleich vorher/nachher. */
    static String inhalt(String db) throws Exception {
        var out = new StringBuilder();
        try (Connection c = verbindung(db)) {
            for (String t : List.of("users", "cases", "form_documents", "kfza_assessments", "attachments", "termine")) {
                // kfza_assessments und users nur mit den Spalten aus V1 – V2/V3 ergänzen Spalten, ändern aber keine Daten
                String zeile = switch (t) {
                    case "kfza_assessments" ->
                        "(x.id, x.\"caseId\", x.sektor, x.answers, x.\"customBelastungen\", x.\"criticalCount\", x.\"totalQuestions\", x.\"createdAt\")::text";
                    case "users" -> "(x.id, x.username, x.\"passwordHash\", x.role, x.\"createdAt\")::text";
                    default -> "x::text";
                };
                var rs = c.createStatement().executeQuery("SELECT " + zeile + " FROM \"" + t + "\" x ORDER BY 1");
                while (rs.next()) {
                    out.append(t).append(':').append(rs.getString(1)).append('\n');
                }
            }
        }
        return out.toString();
    }

    /** Schema ohne Buchhaltungstabellen, ohne Kommentare/Leerzeilen. */
    static String schema(String db) throws Exception {
        var r = PG.execInContainer("pg_dump", "--schema-only", "--no-owner", "--no-privileges",
                "-T", "flyway_schema_history", "-T", "_prisma_migrations", "-U", PG.getUsername(), db);
        assertThat(r.getExitCode()).as(r.getStderr()).isZero();
        return r.getStdout().lines()
                .filter(l -> !l.isBlank() && !l.startsWith("--") && !l.startsWith("\\restrict") && !l.startsWith("\\unrestrict"))
                .collect(Collectors.joining("\n"));
    }
}
