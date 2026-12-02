# 0002 – Deployment über selbst gehosteten GitHub-Runner auf gaw

- **Status:** angenommen
- **Datum:** 2026-12-02
- **Beteiligte:** Projektverantwortlicher (Admin von gaw), Claude
- **Bezug:** Spike US-03.1 (#12), Story US-03 (#11)

## Kontext
Nach jedem Merge auf `main` soll automatisch nach `gaw.f4.htw-berlin.de` ausgeliefert werden.
Der Spike (#12) hat gemessen: Von GitHub-gehosteten Runnern (Azure) ist **TCP 22 nicht erreichbar** (Timeout),
HTTPS (443) schon. Ursache ist die nftables-Konfiguration auf gaw:

- eingehend: SSH nur aus `141.45.0.0/16` und `10.4.0.0/16` (HTW-Netz), HTTP/HTTPS von überall,
- ausgehend: HTTP/HTTPS zu beliebigen Zielen, DNS nur zu HTW-Servern.

Weitere Rahmenbedingungen: Repos sind öffentlich; gaw hat nur ~9,8 GB Platte (der bisherige GitLab-Runner hat sie mit
Build-Caches gefüllt). Die Anwendung soll **öffentlich erreichbar** bleiben.

## Entscheidung
- Auf gaw läuft je Repo ein **selbst gehosteter GitHub-Actions-Runner** (persönliche Accounts haben keine gemeinsamen Runner).
  Er baut nur **ausgehende** HTTPS-Verbindungen zu GitHub auf; an der Firewall wird nichts geöffnet.
- **Bauen und Testen** finden ausschließlich auf GitHub-gehosteten Runnern statt. Der Runner auf gaw lädt nur das fertige
  Build-Artefakt herunter, legt eine neue Release an, setzt den `current`-Link um und startet den Dienst neu.
- Der Deploy-Job läuft **nur bei Push auf `main`** (nie bei Pull Requests, insbesondere nicht aus Forks) im GitHub-Environment `production`.
- Der Runner läuft als eigener, unprivilegierter Benutzer; per sudo darf er nur den Anwendungsdienst neu starten.

## Betrachtete Alternativen
- **SSH-Push von GitHub-Runnern, Port 22 öffnen:** GitHub nutzt tausende, wechselnde Adressbereiche → faktisch SSH fürs ganze
  Internet; zusätzlich unklar, ob die HTW-Randfirewall blockiert – verworfen.
- **Pull durch den Server (Timer prüft auf neue Releases):** ohne Runner möglich, aber kein Deploy-Status in GitHub – verworfen.
- **Alles (inkl. Build) auf dem selbst gehosteten Runner:** bekannte Plattenplatzprobleme, Fremdcode-Risiko – verworfen.

## Konsequenzen
- Firewall bleibt unverändert; SSH bleibt auf das HTW-Netz beschränkt.
- Kein `npm ci`/Maven auf gaw → kaum Plattenverbrauch durch Caches; alte Releases werden nach 3 Versionen gelöscht.
- Sicherheitsrisiko öffentlicher Repos + Self-hosted Runner wird begrenzt durch: nur `push` auf `main`, Branch-Schutz
  (nur Maintainer mergen), Environment `production`, unprivilegierter Benutzer.
- Zwei Runner-Dienste auf gaw müssen aktuell gehalten werden (Runner aktualisieren sich standardmäßig selbst).
- Der bisherige GitLab-Runner wird nach der Umstellung entfernt (US-03.5).
