# 0005 – Anmeldung: bcrypt, JWT (HS256) und Sperre nach Fehlversuchen

- **Status:** angenommen
- **Datum:** 2026-12-03
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** US-04.3 (#20), ADR 0003

## Kontext
Das Spring-Backend muss die bestehenden Konten übernehmen. Die Passwörter liegen als bcrypt-Hashes vor, erzeugt von
`bcryptjs` mit Kostenfaktor 12. Das Frontend erwartet Anmeldung und Token genau wie beim Express-Backend:
`POST /api/auth/login` liefert `{token, user}`, `GET /api/auth/me` liefert den Token-Inhalt.

Das Express-Backend hatte drei Schwächen:
- Ohne `JWT_SECRET` nahm es still einen festen, öffentlich bekannten Ersatzschlüssel.
- Es gab keinen Schutz gegen Passwort-Raten.
- Unbekannte Konten wurden schneller abgelehnt als falsche Passwörter. An der Antwortzeit ließ sich also erkennen, ob ein Konto existiert.

## Entscheidung

**Passwörter**
- Es wird `BCrypt` aus `spring-security-crypto` verwendet, nur dieses kleine Modul und nicht das übrige Spring Security.
- Bestehende Hashes mit `$2a$` und `$2b$` gelten weiter.
- Neue Hashes: `$2b$`, Kostenfaktor 12.
- Wie bei bcryptjs zählen nur die ersten 72 Bytes (UTF-8) eines Passworts. Das ist eine Eigenschaft von bcrypt; wir kürzen dafür selbst auf 72 Bytes.
- Bei unbekannten Konten wird trotzdem ein bcrypt-Vergleich gerechnet. So dauert die Antwort gleich lange wie bei einem falschen Passwort.

**Token**
- JWT mit HS256 aus der Bibliothek `nimbus-jose-jwt`, 8 Stunden gültig.
- Inhalt: `sub` (die Benutzer-ID als **Zahl**), `username`, `role`, `iat`, `exp`. Das ist dasselbe Format wie bei `jsonwebtoken`.
- Angenommen werden nur HS256-Tokens. `exp` ist Pflicht, `nbf` wird beachtet. Andere Algorithmen und `alg: none` werden abgelehnt.

**`JWT_SECRET`**
- Pflicht, mindestens 32 Zeichen (HS256 braucht 256 Bit). Fehlt es oder ist es kürzer, startet die Anwendung nicht und nennt den Grund.
- Erzeugen: `openssl rand -base64 48`.

**Zugriffsschutz**
- Ein Servlet-Filter (`AuthFilter`) prüft anhand des Pfads, wie die Router-Middleware in Express:
  - `/api/cases…` verlangt die Rolle Fallmanager.
  - `/api/users…` verlangt die Rolle Admin.
  - `GET /api/auth/me` verlangt nur eine Anmeldung.
- Reihenfolge der Antworten: 401 → 403 → erst dann 404 o. Ä.
- Pfade werden ohne Beachtung der Groß-/Kleinschreibung verglichen.
- Controller erhalten den geprüften `TokenInhalt` als Parameter. Fehlt er, ist die Antwort 401; ein Controller kann also nie versehentlich ohne Anmeldung laufen.

**Sperre**
- Nach 5 Fehlversuchen innerhalb von 15 Minuten ist ein Anmeldename 15 Minuten gesperrt. Eine erfolgreiche Anmeldung setzt den Zähler zurück.
- Antwort während der Sperre: wie bei falschen Anmeldedaten (401 „Ungültige Anmeldedaten.“). Das Passwort wird in dieser Zeit nicht geprüft.
- Gezählt wird je eingegebenem Namen, auch für unbekannte Namen.
- Der Zustand liegt **nur im Arbeitsspeicher** (Entscheidung C zu US-04).
- Anmeldenamen werden nicht geloggt: Wer sein Passwort versehentlich ins Namensfeld tippt, soll es nicht im Log wiederfinden.

**Fehler**
- Jede Fehlerantwort hat den Body `{"error": "…"}` (`FehlerBehandlung`).
- Bewusste Abweichung: Unlesbares JSON ergibt 400 „Ungültige Anfrage.“, bei Express war es 500.

## Nachweise
- **Unit-Tests:**
  - Mit bcryptjs erzeugte Hashes werden erkannt, auch mit Umlauten und über 72 Byte.
  - Token-Format wie bei jsonwebtoken; ein von Express signiertes Token wird angenommen.
  - Manipulierte, abgelaufene, falsch signierte, HS512- und `none`-Tokens werden abgelehnt.
  - Sperre und Zeitablauf werden mit einer stellbaren Uhr geprüft.
- **Integrationstest über HTTP mit PostgreSQL:**
  - Die Sperre greift auch beim richtigen Passwort, andere Konten bleiben unberührt.
  - Rollen werden vor dem Pfad geprüft, Fehlerformat stimmt.
- **Vertragstests:** `AuthVertragTest` und `AllgemeinVertragTest` laufen grün gegen das Spring-Backend. Die Konten dafür hat der Express-Seed mit bcryptjs angelegt.

## Betrachtete Alternativen
- **Komplettes Spring Security (Resource Server):** Es bringt viele eigene Standardantworten mit (Fehler-Bodies, CSRF, Header), die für den 1:1-Vertrag abgeschaltet werden müssten. Außerdem wandelt es `sub` in Text um. Für zwei Rollen und einen Token-Typ ist ein Filter übersichtlicher.
- **JWT selbst mit `javax.crypto` implementieren:** wenig Code, aber selbstgebaute Kryptografie ist zu vermeiden.
- **Sperre in der Datenbank:** übersteht Neustarts und mehrere Instanzen. Es gibt aber nur eine Instanz, und ein Neustart ist selten. Eine Datenbank-Lösung bräuchte eine Schemaänderung (V2), und die soll erst nach der Umstellung kommen.
- **Sperre je IP-Adresse:** Hinter Apache sehen alle Anfragen gleich aus, wenn man `X-Forwarded-For` nicht auswertet. Wertet man es aus, ist es fälschbar.

## Konsequenzen
- **Missbrauch der Sperre:** Wer einen Anmeldenamen kennt, kann das Konto mit 5 falschen Versuchen für 15 Minuten sperren. Das ist bei einer kleinen, internen Nutzergruppe hinnehmbar; Passwort-Raten wird dagegen praktisch unmöglich.
- **Neustart** hebt alle Sperren auf.
- **Speicher:** Ab 10 000 Einträgen werden abgelaufene Einträge entfernt.
- **Umstellung (#28):** Ist das produktive `JWT_SECRET` kürzer als 32 Zeichen, braucht Spring ein neues. Alle müssen sich dann einmal neu anmelden; das ist zugestimmt (Entscheidung D). Bleibt das Secret gleich, gelten bestehende Tokens weiter.
- **`nimbus-jose-jwt`** wird nicht von Spring Boot verwaltet. Die Version steht als Property in `pom.xml` und muss bei Updates mitgezogen werden.
