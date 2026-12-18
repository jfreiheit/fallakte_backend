# Betrieb der BEM-Fallakte

| Dokument | Inhalt |
|---|---|
| [deployment.md](./deployment.md) | Wie eine Änderung automatisch live geht, Rollback, Fehlersuche |
| [server.md](./server.md) | Aufbau des Servers `gaw.f4.htw-berlin.de`: Benutzer, Verzeichnisse, Dienste, Firewall, Runner – und wie man ihn neu einrichtet |
| [wartung.md](./wartung.md) | Regelmäßige Aufgaben: Updates, Plattenplatz, Runner, Backups |
| [umstellung-spring.md](./umstellung-spring.md) | Umstellung auf das Spring-Boot-Backend (#28, durchgeführt 2026-12-18) und Rückweg zu Express bis zum Aufräumen (#75) |
| [regressions-checkliste.md](./regressions-checkliste.md) | Handprüfung aller Frontend-Funktionen gegen das Backend (vor und nach Umstellungen) |

Grundsatzentscheidungen dazu: [ADR 0002 – Deployment über Self-hosted Runner](../adr/0002-deployment-self-hosted-runner.md),
[ADR 0006 – Umstellung auf Spring Boot und Rückweg](../adr/0006-umstellung-und-rueckweg.md).
Die früheren Anleitungen für das GitLab-Deployment (bis Dezember 2026) sind in der Git-Historie erhalten.
