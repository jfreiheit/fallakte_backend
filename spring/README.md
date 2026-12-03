# Spring-Boot-Backend (in Arbeit, US-04)

Neuimplementierung des Express-Backends mit Spring Boot 4.2 / Java 25 – siehe [ADR 0003](../docs/adr/0003-backend-spring-boot.md)
und Story [#17](https://github.com/jfreiheit/fallakte_backend/issues/17). **Noch nicht produktiv**; produktiv ist bis zur
Umstellung (#28) das Express-Backend im Repo-Wurzelverzeichnis.

## Voraussetzungen
- JDK 25 (z. B. Temurin: `brew install --cask temurin@25`)
- Maven ist nicht nötig – der Wrapper `./mvnw` lädt die passende Version (3.10.2).

## Bauen, testen, starten
```bash
cd spring
./mvnw verify                          # Build + Tests, erzeugt target/fallakte-backend.jar
PORT=3000 java -jar target/fallakte-backend.jar
curl http://localhost:3000/api/health  # {"status":"ok","service":"fallakte-server"}
```

Konfiguration über dieselben Umgebungsvariablen wie das Express-Backend (`PORT`, später `DATABASE_URL`, `JWT_SECRET`, …).

## Aufbau
Paket `de.htwberlin.fallakte`, je fachlichem Bereich ein Unterpaket (`health`, später `auth`, `users`, `cases`, …).
