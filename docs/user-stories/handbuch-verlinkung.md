# Anwenderhandbuch in die Anwendung einbinden

**Status:** umgesetzt · **Datum:** 2026-08-07

## Anforderung

> Binde das Handbuch über einen Link in die Anwendung ein. Es soll auch
> dann verfügbar sein, wenn man nicht eingeloggt ist.

Bezieht sich auf das zuvor erstellte
[Anwenderhandbuch für Fallmanager](../handbuch-fallmanager.md).

## Akzeptanzkriterien

1. Das Handbuch ist über einen Link innerhalb der Anwendung erreichbar.
2. Der Link ist auch auf Seiten sichtbar, die **ohne Anmeldung** erreichbar
   sind (Anmeldeseite) – nicht erst nach dem Login.
3. Der eigentliche Aufruf des Handbuchs selbst erfordert **keine**
   Anmeldung und keinen gültigen Sitzungs-/API-Token, unabhängig davon,
   von welcher Seite aus der Link angeklickt wurde.
4. Innerhalb der eingeloggten Anwendung ist das Handbuch ebenfalls
   erreichbar, ohne die aktuelle Ansicht (z. B. eine offene Fallakte) zu
   verlassen.

## Umsetzung

### Warum eine statische HTML-Seite statt einer Angular-Route

Die Anwendung verwendet **keinen Angular Router** – Ansichten werden über
ein Signal (`CaseService.view`) und manuelles `history.pushState`/
`popstate`-Handling umgeschaltet (siehe `case.service.ts`), nicht über
URL-Routen. Alle Programmatik/Formulare hängen zudem an einem gültigen
JWT, das über den `authInterceptor` an jeden `/api`-Aufruf angehängt wird.

Für ein Dokument, das **ausdrücklich ohne Anmeldung** erreichbar sein
soll, wäre eine neue Angular-Komponente + Router-Route unnötig komplex
und hätte ein strukturelles Risiko: Jede Komponente hängt aktuell direkt
oder indirekt an `AuthService`/`CaseService`, die beim Laden bereits
Seiteneffekte auslösen (z. B. `reloadCases()` bei Login). Stattdessen
wurde das Handbuch als **eigenständige, statische HTML-Seite** unter
`frontend/public/handbuch/index.html` abgelegt.

`frontend/public/` wird von Angular unverändert 1:1 in den Build kopiert
(`angular.json` → `assets: [{ glob: "**/*", input: "public" }]`) und sowohl
im Dev-Server (`ng serve`) als auch im späteren Apache-Deployment (siehe
`DEPLOYMENT_DEBIAN_APACHE2.md`) als gewöhnliche statische Datei
ausgeliefert – **außerhalb** des Express-Backends und damit außerhalb
jeder `requireAuth`-Middleware. Das erfüllt Kriterium 3 automatisch,
ohne dass im Backend irgendetwas angepasst werden musste: Es gibt schlicht
keinen API-Aufruf, der einen Token verlangen könnte.

### Die Handbuch-Seite

`frontend/public/handbuch/index.html` (+ Bilder unter
`frontend/public/handbuch/bilder/`, dieselben Bildschirmfotos wie im
Repo-Dokument `docs/handbuch-fallmanager.md`) ist eine vollständig
eigenständige HTML-Seite mit eingebettetem CSS im BEM-digital-Design
(gleiche Farbtokens `--plum`/`--cream`/`--teal-lt` wie die App selbst),
identischem Inhalt zum Markdown-Handbuch, aber mit:

- Sprungmarken-Inhaltsverzeichnis (Kapitel 1–15 direkt anspringbar),
- „Zum Seitenanfang“-Link am Ende,
- Druckfreundlichen Regeln (`@media print`), damit sich das Handbuch bei
  Bedarf ausdrucken lässt,
- Keiner JavaScript-Abhängigkeit – rein statisches HTML/CSS, damit auch
  bei restriktiven Firmen-Browsereinstellungen nichts blockiert werden
  kann.

Erreichbar unter der Adresse `/handbuch/` (bzw. `/handbuch/index.html`)
relativ zur jeweiligen Installation.

### Verlinkung in der Anwendung

- **Anmeldeseite** (`frontend/src/app/components/login/login.html`):
  neuer, dezenter Link „Anwenderhandbuch für Fallmanager“ unterhalb des
  Anmeldeformulars, öffnet `/handbuch/` in einem neuen Tab
  (`target="_blank" rel="noopener"`) – damit bleibt die Anmeldeseite mit
  bereits eingegebenen Zugangsdaten im ursprünglichen Tab erhalten.
- **Sidebar** (`frontend/src/app/components/sidebar/sidebar.html`): der
  bestehende, bislang funktionslose Navigationspunkt „Hilfe“ wurde von
  einem reinen `<div>` zu einem Link auf dieselbe Adresse umgebaut,
  ebenfalls mit `target="_blank"`. So bleibt eine ggf. geöffnete Fallakte
  beim Aufruf des Handbuchs erhalten (Kriterium 4).

Beide Links zeigen auf **dieselbe** Datei – es gibt nur eine Quelle für
den eigentlichen Handbuchinhalt innerhalb der ausgelieferten Anwendung.

## Betroffene Dateien

- `frontend/public/handbuch/index.html` (neu)
- `frontend/public/handbuch/bilder/*.png` (neu, 12 Bilder)
- `frontend/src/app/components/login/login.html` / `.css`
- `frontend/src/app/components/sidebar/sidebar.html` / `.css`

## Test

1. `curl` **ohne** jeglichen Authorization-Header gegen den laufenden
   Dev-Server: `GET /handbuch/`, `/handbuch/index.html` und
   `/handbuch/bilder/01-anmeldung.png` liefern jeweils `200`.
2. Per Puppeteer: Anmeldeseite (nicht eingeloggt) geöffnet → Link
   „Anwenderhandbuch für Fallmanager“ vorhanden, Ziel `/handbuch/`. Klick
   öffnet einen neuen Tab, der die Handbuchseite korrekt lädt (Titel und
   Überschrift stimmen), **ohne** dass zuvor eine Anmeldung stattfand.
3. Als Fallmanager `maria.koch` eingeloggt → Sidebar-Eintrag „Hilfe“
   verweist ebenfalls auf `/handbuch/`.
4. Sprungmarken im Inhaltsverzeichnis geprüft (u. a. Kapitel 9 „Status und
   Planung“ und Kapitel 14 „Häufige Fragen“) – Bilder, Tabellen und
   Hinweis-Kästen werden korrekt dargestellt.
5. `ng build` (Produktions-ähnlicher Build) geprüft: `frontend/public/`
   wird vollständig nach `dist/fallakte/browser/handbuch/` übernommen,
   inklusive aller Bilder.
6. `npx tsc --noEmit` lief fehlerfrei durch (reine Markup-/CSS-Änderungen
   an bestehenden Komponenten, keine TypeScript-Änderungen nötig).

Ergebnis: alle Akzeptanzkriterien erfüllt.

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Es gibt zwei Kopien desselben Inhalts: das Quelldokument
  `docs/handbuch-fallmanager.md` (Markdown, für die Repo-Dokumentation)
  und die ausgelieferte `frontend/public/handbuch/index.html` (HTML, für
  Endanwender). Beide müssen bei künftigen inhaltlichen Änderungen des
  Handbuchs manuell synchron gehalten werden. Eine automatische
  Markdown-zu-HTML-Generierung beim Build wäre eine denkbare spätere
  Vereinfachung, war für diese Anforderung aber nicht notwendig.
- Die Topbar zeigt aktuell keinen eigenen Handbuch-Link (dort ist im
  eingeloggten Zustand ohnehin die Sidebar mit „Hilfe“ sichtbar; in der
  Admin-Ansicht – Benutzerverwaltung – fehlt die Sidebar allerdings, da
  sich das Handbuch ausdrücklich an Fallmanager richtet und nicht an
  Admins).
