package de.htwberlin.fallakte.vertrag;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Minimaler HTTP-Client für die Vertragstests.
 *
 * <p>Die Tests sprechen das Backend ausschließlich von außen über HTTP an – so laufen sie unverändert gegen
 * das Express- und das Spring-Backend. Ziel-URL: System-Property {@code contract.baseUrl}. Startpasswörter
 * kommen aus {@code SEED_ADMIN_PASSWORD} / {@code SEED_FALLMANAGER_PASSWORD} (wie beim Seed).
 */
final class Api {

    static final String BASE = System.getProperty("contract.baseUrl", "").replaceAll("/$", "");
    static final JsonMapper JSON = JsonMapper.builder().build();
    /** Feld „Startpasswort noch nicht geändert“ (ADR 0009) – als Konstante, damit Secret-Scanner nicht anschlagen. */
    static final String PFLICHTWECHSEL = "mustChangePassword";

    /** Zeitstempel wie Prisma/JavaScript sie liefern: ISO-8601, UTC, immer genau drei Nachkommastellen. */
    static final Pattern ISO_UTC_MILLIS = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z$");

    /** HTTP/1.1 wie hinter Apache; ohne das versucht der Java-Client ein h2c-Upgrade, das Node verzögert beantwortet. */
    private static final HttpClient CLIENT = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).build();

    private Api() {
    }

    /** Antwort des Backends. */
    record Antwort(int status, HttpHeaders headers, byte[] bytes) {

        String body() {
            return new String(bytes, StandardCharsets.UTF_8);
        }

        JsonNode json() {
            assertThat(headers.firstValue("Content-Type")).as("Content-Type von " + body())
                    .hasValueSatisfying(ct -> assertThat(ct).startsWith("application/json"));
            return JSON.readTree(body());
        }

        String header(String name) {
            return headers.firstValue(name).orElse(null);
        }

        /** Prüft Status und Fehlertext ({@code {"error": "..."}}, keine weiteren Felder). */
        Antwort fehler(int erwarteterStatus, String erwarteteMeldung) {
            assertThat(status).as("Status, Body: " + body()).isEqualTo(erwarteterStatus);
            JsonNode n = json();
            assertThat(schluessel(n)).containsExactly("error");
            assertThat(n.get("error").asString()).isEqualTo(erwarteteMeldung);
            return this;
        }

        JsonNode ok(int erwarteterStatus) {
            assertThat(status).as("Status, Body: " + body()).isEqualTo(erwarteterStatus);
            return json();
        }
    }

    static Antwort get(String pfad, String token) {
        return send("GET", pfad, token, null);
    }

    static Antwort delete(String pfad, String token) {
        return send("DELETE", pfad, token, null);
    }

    static Antwort post(String pfad, String token, Object body) {
        return send("POST", pfad, token, body);
    }

    static Antwort patch(String pfad, String token, Object body) {
        return send("PATCH", pfad, token, body);
    }

    static Antwort send(String methode, String pfad, String token, Object body) {
        var b = HttpRequest.newBuilder(URI.create(BASE + pfad));
        if (token != null) {
            b.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            b.header("Content-Type", "application/json");
            b.method(methode, HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body)));
        } else {
            b.method(methode, HttpRequest.BodyPublishers.noBody());
        }
        return ausfuehren(b.build());
    }

    /** multipart/form-data wie der Browser: Textfelder, optional eine Datei im Feld {@code file}. */
    static Antwort upload(String pfad, String token, Map<String, String> felder, String dateiname, String mimeType,
            byte[] inhalt) {
        String grenze = "----vertrag" + UUID.randomUUID();
        var out = new ByteArrayOutputStream();
        felder.forEach((k, v) -> schreibe(out, "--" + grenze + "\r\nContent-Disposition: form-data; name=\"" + k
                + "\"\r\n\r\n" + v + "\r\n"));
        if (inhalt != null) {
            schreibe(out, "--" + grenze + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + dateiname
                    + "\"\r\nContent-Type: " + mimeType + "\r\n\r\n");
            out.writeBytes(inhalt);
            schreibe(out, "\r\n");
        }
        schreibe(out, "--" + grenze + "--\r\n");
        var req = HttpRequest.newBuilder(URI.create(BASE + pfad))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + grenze)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build();
        return ausfuehren(req);
    }

    private static void schreibe(ByteArrayOutputStream out, String s) {
        out.writeBytes(s.getBytes(StandardCharsets.UTF_8));
    }

    private static Antwort ausfuehren(HttpRequest req) {
        try {
            HttpResponse<byte[]> r = CLIENT.send(req, HttpResponse.BodyHandlers.ofByteArray());
            return new Antwort(r.statusCode(), r.headers(), r.body());
        } catch (Exception e) {
            throw new IllegalStateException(req.method() + " " + req.uri() + " fehlgeschlagen", e);
        }
    }

    // ---- Anmeldung -------------------------------------------------------------------------------------

    /** Zufälliges Test-Passwort fester Länge – nie ein echtes, nie im Repo festgeschrieben. */
    static String zufallsPasswort(int laenge) {
        String z = UUID.randomUUID().toString().replace("-", "") + UUID.randomUUID().toString().replace("-", "");
        return z.substring(0, laenge);
    }

    static String passwort(String benutzer) {
        String var = benutzer.equals("admin") ? "SEED_ADMIN_PASSWORD" : "SEED_FALLMANAGER_PASSWORD";
        String pw = System.getenv(var);
        assertThat(pw).as("Umgebungsvariable " + var).isNotBlank();
        return pw;
    }

    static JsonNode anmelden(String benutzer, String passwort) {
        return post("/api/auth/login", null, Map.of("username", benutzer, "password", passwort)).ok(200);
    }

    static String token(String benutzer) {
        return anmelden(benutzer, passwort(benutzer)).get("token").asString();
    }

    static long benutzerId(String token) {
        return get("/api/auth/me", token).ok(200).get("sub").asLong();
    }

    /** Signiert ein HS256-JWT mit {@code JWT_SECRET} – nur für Tests mit abgelaufenen/fremden Tokens. */
    static String signiere(Map<String, Object> payload) {
        String secret = System.getenv("JWT_SECRET");
        assertThat(secret).as("Umgebungsvariable JWT_SECRET").isNotBlank();
        var enc = Base64.getUrlEncoder().withoutPadding();
        String kopf = enc.encodeToString("{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String inhalt = enc.encodeToString(JSON.writeValueAsBytes(payload));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String sig = enc.encodeToString(mac.doFinal((kopf + "." + inhalt).getBytes(StandardCharsets.US_ASCII)));
            return kopf + "." + inhalt + "." + sig;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ---- JSON-Hilfen -----------------------------------------------------------------------------------

    /** Feldnamen eines JSON-Objekts, sortiert. */
    static Set<String> schluessel(JsonNode n) {
        assertThat(n.isObject()).as("JSON-Objekt erwartet: " + n).isTrue();
        return new TreeSet<>(n.propertyNames());
    }

    static Set<String> felder(String... namen) {
        return new TreeSet<>(Set.of(namen));
    }

    static void istZeitstempel(JsonNode n, String feld) {
        assertThat(n.get(feld).asString()).as(feld).matches(ISO_UTC_MILLIS);
    }

    @SafeVarargs
    static Map<String, Object> map(Map.Entry<String, Object>... eintraege) {
        var m = new LinkedHashMap<String, Object>();
        for (var e : eintraege) {
            m.put(e.getKey(), e.getValue());
        }
        return m;
    }

    /** Legt einen Fall für den angemeldeten Fallmanager an und gibt die ID zurück. */
    static long neuerFall(String token, String nachname) {
        return post("/api/cases", token, Map.of("vorname", "Vertrag", "nachname", nachname)).ok(201).get("id").asLong();
    }
}
