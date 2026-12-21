# 0010 – API-Doku: OpenAPI aus Code und JavaDoc, veröffentlicht auf GitHub Pages

- **Status:** angenommen
- **Datum:** 2026-12-21
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** Story #29, Sub-Issues #30–#33

## Kontext
Die REST-API soll vollständig und immer aktuell beschrieben sein (AK1, AK5 in #29). Gleichzeitig gilt:
- Die Controller lesen ihre Bodies als `JsonNode`, damit Fehlermeldungen und Sonderfälle genau wie beim früheren
  Express-Backend bleiben. Daraus kann kein Werkzeug die Felder ableiten.
- Die JavaDoc der Controller beschreibt Zweck, Parameter und Fehler schon ausführlich (`@throws ApiFehler 400 …`).
- Der Server gaw hat 2 GB RAM und ist öffentlich erreichbar. Doku-Endpunkte in Produktion bringen dort keinen Nutzen.

## Entscheidung
- **springdoc-openapi** (`starter-webmvc-api`, ohne eingebaute Swagger UI) erzeugt die Beschreibung aus den Controllern.
- **therapi-runtime-javadoc** macht die JavaDoc zur Laufzeit lesbar. springdoc übernimmt sie als Zusammenfassung,
  Beschreibung und Parametertext, damit nichts doppelt gepflegt wird.
- **`OpenApiKonfig`** ergänzt, was sich aus dem Code ableiten lässt:
  - Sicherheitsanforderung (JWT) und die Antworten 401/403 je Pfad aus `AuthFilter.schutz()`, also aus derselben Regel,
    die zur Laufzeit gilt
  - fachliche Fehler (400, 404, 409 …) aus dem `@throws ApiFehler` der JavaDoc
  - 204 bei `ResponseEntity<Void>`, 201 bei „(201)“ in `@return`, Datei-Antwort bei `Resource`
- **Bodies:** Records in `doku/Anfragen` beschreiben die JSON-Anfragen mit Beispielwerten. Sie werden nur in der Doku
  verwendet.
- **In Produktion abgeschaltet** (`springdoc.api-docs.enabled=false`). Die Datei `openapi.yaml` erzeugt der Test
  `OpenApiExportTest` beim Build. Im Profil `dev` ist `/v3/api-docs.yaml` lokal abrufbar.
- **Vollständigkeit wird getestet:** `OpenApiExportTest` prüft für jede der 29 Routen Zweck, Tag, Erfolg, Fehler,
  JWT und Beispielwerte im Body.
- **Veröffentlichung auf GitHub Pages** (#32), weil das Wiki kein HTML anzeigen kann:
  - `/api/` mit Swagger UI und `openapi.yaml`
  - `/javadoc/` mit der JavaDoc
  - wird bei jedem Merge auf `main` neu gebaut

## Betrachtete Alternativen
- **`openapi.yaml` von Hand schreiben:** verworfen. Die Datei würde veralten, und kein Test merkt es.
- **Bodies als typisierte DTOs mit Bean Validation:** verworfen. Das würde Fehlermeldungen und Sonderfälle ändern, die
  die Vertragstests festschreiben, ein großer Umbau ohne Nutzen für die Anwender:innen.
- **Swagger UI auf gaw:** verworfen. Das kostet zusätzlichen Arbeitsspeicher und vergrößert die Angriffsfläche auf
  einem öffentlichen Server. Die Doku ist ohnehin öffentlich (Open Source).
- **`springdoc-openapi-maven-plugin`:** verworfen. Es startet die Anwendung im Build und bräuchte dafür eine Datenbank.
  Der Test nutzt den vorhandenen Testcontainer.

## Konsequenzen
- Neue Endpunkte brauchen JavaDoc mit Beschreibungssatz und `@throws ApiFehler …`. Für einen JSON-Body kommt ein Record
  in `Anfragen` dazu, sonst schlägt `OpenApiExportTest` fehl.
- `AuthFilter.Schutz` und `AuthFilter.schutz()` sind jetzt `public`, damit die Doku dieselbe Regel nutzt.
- Zwei zusätzliche Abhängigkeiten im JAR (springdoc, therapi); sie sind in Produktion inaktiv.
