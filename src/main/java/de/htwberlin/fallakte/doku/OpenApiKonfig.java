package de.htwberlin.fallakte.doku;

import com.github.therapi.runtimejavadoc.RuntimeJavadoc;
import com.github.therapi.runtimejavadoc.ThrowsJavadoc;
import de.htwberlin.fallakte.auth.AuthFilter;
import de.htwberlin.fallakte.auth.AuthFilter.Schutz;
import de.htwberlin.fallakte.auth.TokenInhalt;
import de.htwberlin.fallakte.common.Fehler;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI-Beschreibung der REST-API (US-06, ADR 0010).
 *
 * <p>Was sich aus dem Code ableiten lässt, wird nicht von Hand gepflegt:
 * <ul>
 *   <li>Zweck, Parameter und Rückgabe kommen aus der JavaDoc der Controller (therapi).</li>
 *   <li>Anmeldung und die Antworten 401/403 folgen aus {@link AuthFilter#schutz} – derselben Regel, die zur Laufzeit
 *       gilt.</li>
 *   <li>Fachliche Fehler (400, 404, 409 …) stehen im {@code @throws ApiFehler} der JavaDoc und werden von dort
 *       übernommen.</li>
 * </ul>
 * In Produktion sind die Doku-Endpunkte abgeschaltet ({@code springdoc.api-docs.enabled=false}).
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiKonfig {

    /** Wird von Spring erzeugt. */
    public OpenApiKonfig() {
        // keine Initialisierung nötig
    }

    /** Name des Sicherheitsschemas (JWT im Header {@code Authorization: Bearer …}). */
    public static final String JWT = "jwt";

    private static final Pattern STATUS = Pattern.compile("\\b([1-5]\\d\\d)\\b");
    private static final Map<String, String> TAGS = Map.of(
            "health", "Betrieb",
            "auth", "Anmeldung",
            "users", "Benutzerverwaltung (Admin)",
            "cases", "Fälle");

    static {
        // Der angemeldete Benutzer wird vom AuthFilter gesetzt, nicht vom Aufrufer übergeben
        SpringDocUtils.getConfig().addRequestWrapperToIgnore(TokenInhalt.class);
    }

    /**
     * Grunddaten der Beschreibung: Titel, Lizenz, Server, Sicherheitsschema und Fehlerformat.
     *
     * @return OpenAPI-Grundgerüst
     */
    @Bean
    public OpenAPI fallakteOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("BEM-Fallakte – REST-API")
                        .version("1")
                        .description("""
                                REST-API der BEM-Fallakte (Betriebliches Eingliederungsmanagement).

                                * Anmelden mit `POST /api/auth/login`, danach das Token im Header \
                                `Authorization: Bearer <token>` mitsenden (8 Stunden gültig).
                                * Fallmanager:innen sehen nur ihre eigenen Fälle; fremde Fälle liefern 404.
                                * Admins verwalten nur Benutzer und sehen keine Fälle.
                                * Mit Startpasswort ist nur der Passwortwechsel erlaubt (403, ADR 0009).
                                * Fehler haben immer die Form `{"error": "<Meldung>"}`; die Meldungen sind für \
                                Anwender:innen formuliert.

                                Entwicklungsdoku: https://github.com/jfreiheit/fallakte_backend/tree/main/docs""")
                        .license(new License().name("EUPL-1.2")
                                .url("https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12")))
                .servers(List.of(new Server().url("/").description("dieselbe Adresse wie das Frontend")))
                .components(new Components()
                        .addSecuritySchemes(JWT, new SecurityScheme().type(SecurityScheme.Type.HTTP)
                                .scheme("bearer").bearerFormat("JWT")
                                .description("Token aus POST /api/auth/login"))
                        .addSchemas("Fehler", new ObjectSchema().description("Fehlerantwort")
                                .addProperty("error", new StringSchema().example("Fall nicht gefunden."))
                                .addRequiredItem("error")));
    }

    /**
     * Übernimmt die fachlichen Fehler aus {@code @throws ApiFehler} der JavaDoc einer Controller-Methode.
     *
     * @return Customizer je Operation
     */
    @Bean
    public OperationCustomizer fehlerAusJavadoc() {
        return (operation, handler) -> {
            var doc = RuntimeJavadoc.getJavadoc(handler.getMethod());
            for (ThrowsJavadoc t : doc.getThrows()) {
                if (t.getName().endsWith("ApiFehler")) {
                    fehlerUebernehmen(operation, t.getComment().toString());
                }
            }
            erfolgAnpassen(operation, handler.getMethod(), doc.getReturns().toString());
            // Body-Beschreibung steht im Schema (Anfragen); die JavaDoc-Kurzform {"…"} wäre dort doppelt und unleserlich
            if (operation.getRequestBody() != null) {
                operation.getRequestBody().setDescription(null);
            }
            return operation;
        };
    }

    /**
     * Ergänzt je Pfad Sicherheitsanforderung, 401/403 aus dem {@link AuthFilter} und ordnet Tags zu.
     *
     * @return Customizer für die ganze Beschreibung
     */
    @Bean
    public OpenApiCustomizer schutzAusAuthFilter() {
        return api -> {
            api.setTags(new ArrayList<>(List.of(
                    new Tag().name("Anmeldung").description("Anmelden, eigenes Konto, Passwort ändern"),
                    new Tag().name("Fälle").description("BEM-Fälle und alles, was dazugehört (nur Fallmanager)"),
                    new Tag().name("Benutzerverwaltung (Admin)").description("Fallmanager verwalten"),
                    new Tag().name("Betrieb").description("Health-Check"))));
            api.getPaths().forEach((pfad, item) -> item.readOperationsMap().forEach((methode, op) -> {
                String beispiel = pfad.replaceAll("\\{[^}]+}", "1");
                Schutz schutz = AuthFilter.schutz(methode.name(), beispiel);
                op.setTags(List.of(TAGS.getOrDefault(pfad.split("/")[2], "Fälle")));
                if (schutz != Schutz.OFFEN) {
                    schutzErgaenzen(op, schutz);
                }
                // Antworten nach Status-Code sortieren (200 vor 400 vor 401 …)
                var sortiert = new ApiResponses();
                op.getResponses().entrySet().stream().sorted(Map.Entry.comparingByKey())
                        .forEach(e -> sortiert.addApiResponse(e.getKey(), e.getValue()));
                op.setResponses(sortiert);
            }));
        };
    }

    private static void schutzErgaenzen(Operation op, Schutz schutz) {
        op.setSecurity(List.of(new SecurityRequirement().addList(JWT)));
        antwort(op, "401", "Kein oder ungültiges Token", Fehler.NICHT_AUTHENTIFIZIERT, Fehler.TOKEN_UNGUELTIG);
        if (schutz == Schutz.ADMIN || schutz == Schutz.FALLMANAGER) {
            antwort(op, "403", schutz == Schutz.ADMIN
                            ? "Rolle ist nicht admin, oder das Konto hat noch das Startpasswort"
                            : "Rolle ist nicht fallmanager, oder das Konto hat noch das Startpasswort",
                    Fehler.KEINE_BERECHTIGUNG, Fehler.PASSWORT_AENDERN);
        }
    }

    /**
     * Passt die Erfolgsantwort an, wo springdoc sie nicht erkennen kann: {@code ResponseEntity<Void>} → 204 ohne
     * Inhalt, „(201)“ in {@code @return} → 201, {@code Resource} → Datei.
     */
    static void erfolgAnpassen(Operation op, java.lang.reflect.Method methode, String rueckgabe) {
        ApiResponses antworten = op.getResponses();
        ApiResponse ok = antworten == null ? null : antworten.get("200");
        if (ok == null) {
            return;
        }
        var typ = methode.getGenericReturnType().getTypeName();
        if (typ.endsWith("ResponseEntity<java.lang.Void>") || methode.getReturnType() == void.class) {
            antworten.remove("200");
            antworten.addApiResponse("204", new ApiResponse().description("Erfolgreich, ohne Inhalt"));
        } else if (typ.contains("org.springframework.core.io.Resource")) {
            ok.description("Die Datei (Name im Header Content-Disposition)").content(new Content().addMediaType(
                    "application/octet-stream", new MediaType().schema(new StringSchema().format("binary"))));
        } else if (rueckgabe.contains("(201)")) {
            antworten.remove("200");
            antworten.addApiResponse("201", ok.description("Angelegt"));
        }
    }

    /** Zerlegt z.&nbsp;B. „400 bei fehlenden Angaben, 409 bei vergebenem Namen“ in einzelne Antworten. */
    static void fehlerUebernehmen(Operation op, String text) {
        String klar = text.replaceAll("<[^>]+>", "").replaceAll("\\{@code ([^}]*)}", "$1").replaceAll("\\s+", " ");
        Matcher m = STATUS.matcher(klar);
        List<int[]> treffer = new ArrayList<>();
        while (m.find()) {
            treffer.add(new int[] {m.start(), m.end()});
        }
        for (int i = 0; i < treffer.size(); i++) {
            String code = klar.substring(treffer.get(i)[0], treffer.get(i)[1]);
            int ende = i + 1 < treffer.size() ? treffer.get(i + 1)[0] : klar.length();
            String grund = klar.substring(treffer.get(i)[1], ende).trim()
                    .replaceAll("^[:–-]\\s*", "").replaceAll("[,;.]?\\s*(und|oder)?\\s*$", "").trim();
            antwort(op, code, grund.isEmpty() ? "Fehler" : grosserAnfang(grund));
        }
    }

    private static String grosserAnfang(String s) {
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Fügt eine Fehlerantwort hinzu oder ergänzt deren Beschreibung. */
    private static void antwort(Operation op, String code, String beschreibung, String... meldungen) {
        if (op.getResponses() == null) {
            op.setResponses(new ApiResponses());
        }
        ApiResponse vorhanden = op.getResponses().get(code);
        if (vorhanden != null) {
            if (!vorhanden.getDescription().contains(beschreibung)) {
                vorhanden.setDescription(vorhanden.getDescription() + "; " + beschreibung);
            }
            return;
        }
        MediaType json = new MediaType().schema(new ObjectSchema().$ref("#/components/schemas/Fehler"));
        for (String meldung : meldungen) {
            json.addExamples(meldung, new Example().value(Map.of("error", meldung)));
        }
        op.getResponses().addApiResponse(code, new ApiResponse().description(beschreibung)
                .content(new Content().addMediaType("application/json", json)));
    }

    /** {@return alle Operationen der Beschreibung – für Prüfungen in Tests} */
    static List<Operation> operationen(OpenAPI api) {
        List<Operation> alle = new ArrayList<>();
        for (PathItem p : api.getPaths().values()) {
            alle.addAll(p.readOperations());
        }
        return alle;
    }
}
