# Architecture Decision Records (ADR)

Jede grundsätzliche Entscheidung wird hier als kurzes Dokument festgehalten: **Kontext → Entscheidung → Alternativen → Konsequenzen**.
ADRs werden nicht nachträglich umgeschrieben; wird eine Entscheidung revidiert, entsteht ein neues ADR, das das alte als *ersetzt* markiert.

| Nr. | Titel | Status | Datum |
|---|---|---|---|
| [0001](./0001-getrennte-repositories.md) | Frontend und Backend in getrennten GitHub-Repositories | angenommen | 2026-12-02 |
| [0002](./0002-deployment-self-hosted-runner.md) | Deployment über selbst gehosteten GitHub-Runner auf gaw | angenommen | 2026-12-02 |
| [0003](./0003-backend-spring-boot.md) | Backend wird mit Spring Boot neu implementiert | angenommen | 2026-12-03 |
| [0004](./0004-flyway-baseline.md) | Datenbankschema mit Flyway, Übernahme der Produktion per Baseline | angenommen | 2026-12-03 |
| [0005](./0005-anmeldung-jwt-sperre.md) | Anmeldung: bcrypt, JWT (HS256) und Sperre nach Fehlversuchen | angenommen | 2026-12-03 |
| [0006](./0006-umstellung-und-rueckweg.md) | Umstellung der Produktion auf Spring Boot und Rückweg zu Express | angenommen | 2026-12-18 |
| [0007](./0007-kfza-entwurf-und-massnahmen.md) | KFZA: Entwurf auf dem Server und nachtragbare Maßnahmen | angenommen | 2026-12-18 |
| [0008](./0008-abgeschlossene-faelle-nur-lesen.md) | Abgeschlossene Fälle sind nur lesbar | angenommen | 2026-12-18 |
| [0009](./0009-startpasswort-aendern.md) | Startpasswort muss beim ersten Login geändert werden | angenommen | 2026-12-21 |
| [0010](./0010-api-doku-openapi.md) | API-Doku: OpenAPI aus Code und JavaDoc, veröffentlicht auf GitHub Pages | angenommen | 2026-12-21 |

Vorlage: [0000-vorlage.md](./0000-vorlage.md)
