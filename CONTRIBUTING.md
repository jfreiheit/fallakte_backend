# Mitarbeiten an der BEM-Fallakte

Die Fallakte besteht aus zwei Repositories, die gemeinsam in einem Planungsboard geführt werden:

| Repository | Inhalt |
|---|---|
| [fallakte_frontend](https://github.com/jfreiheit/fallakte_frontend) | Angular-Oberfläche, Anwenderhandbuch |
| [fallakte_backend](https://github.com/jfreiheit/fallakte_backend) | REST-API, Datenbank, Betriebsdoku; außerdem alle Stories, die **beide** Teile betreffen |
| [Project 6](https://github.com/users/jfreiheit/projects/6) | Planungsboard für beide Repos |

## Ablauf einer Änderung

```mermaid
flowchart LR
  A[User Story] --> B[Sub-Issues]
  B --> C["Branch feature/&lt;Nr&gt;-&lt;kurzname&gt;"]
  C --> D[Pull Request]
  D --> E[Build + Tests grün]
  E --> F[Merge auf main]
  F --> G[Automatisches Deployment]
```

1. **Plan:** Vor der Umsetzung wird ein Plan erstellt und abgestimmt.
2. **User Story anlegen** (Vorlage „User Story“): Story-Satz „Als … möchte ich …, damit …“, Hintergrund und
   Akzeptanzkriterien im Format *Gegeben / Wenn / Dann*. Akzeptanzkriterien müssen auch ohne technisches Wissen prüfbar sein.
3. **In Sub-Issues zerlegen** (Vorlage „Sub-Issue“): je Sub-Issue eine abgeschlossene Teilaufgabe, angelegt in dem Repo,
   in dem gearbeitet wird, und in der Story als Sub-Issue verknüpft.
4. **Feature-Branch** pro Sub-Issue: `feature/<Issue-Nr>-<kurzname>`, z. B. `feature/12-spike-ssh-reachability`.
5. **Pull Request** auf `main` (Vorlage wird automatisch eingefügt) mit `Closes #<Nr>` –
   für ein Issue im anderen Repo `Closes jfreiheit/fallakte_backend#<Nr>`. Im PR steht, **was wie geprüft** wurde.
6. **Merge** per *Squash and merge*, sobald der Build grün ist; der Branch wird danach gelöscht.
7. Nach dem Merge wird automatisch nach `gaw.f4.htw-berlin.de` ausgeliefert (ab US-03).

## Status im Planungsboard

| Status | Bedeutung |
|---|---|
| Backlog | angelegt, noch nicht eingeplant |
| Ready | geklärt und bereit zur Umsetzung |
| In progress | wird bearbeitet (Branch existiert) |
| In review | Pull Request offen |
| Done | gemergt bzw. abgeschlossen (automatisch beim Schließen) |

## Commit-Nachrichten

- Deutsch, erste Zeile kurz und aussagekräftig (≤ 72 Zeichen), mit Issue-Verweis, z. B. `Seed: Startpasswörter nur aus Umgebungsvariablen (#7)`.
- Darunter bei Bedarf das **Warum** der Änderung.

## Definition of Done

- [ ] Alle Akzeptanzkriterien erfüllt und nachvollziehbar geprüft (Ergebnis im PR bzw. als Kommentar)
- [ ] Build und Tests grün
- [ ] Entwicklungsdoku aktualisiert; neue Entscheidungen als ADR (`docs/adr/`) festgehalten
- [ ] Anwenderhandbuch aktualisiert, falls für Anwender:innen sichtbar
- [ ] Keine Geheimnisse im Repository

## Geheimnisse und Konfiguration

Die Repositories sind **öffentlich**. Passwörter, Schlüssel und echte Personendaten gehören nie ins Repository –
auch nicht in Screenshots, Tests oder Commit-Nachrichten.

- Konfiguration nur über Umgebungsvariablen; Vorlage ist `.env.example` (Backend). Die Datei `.env` ist per `.gitignore` ausgeschlossen.
- Zugangsdaten für das Deployment liegen ausschließlich in den GitHub-Secrets.
- Wer versehentlich ein Geheimnis committet hat: **sofort** den Wert ändern (rotieren) – ein Löschen aus der Historie allein genügt nicht.

## Lizenz

Mit einem Beitrag erklärst du dich einverstanden, dass er unter der [EUPL-1.2](./LICENSE) veröffentlicht wird.
