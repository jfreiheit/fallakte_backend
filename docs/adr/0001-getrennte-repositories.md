# 0001 – Frontend und Backend in getrennten GitHub-Repositories

- **Status:** angenommen
- **Datum:** 2026-12-02
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** US-02 (#6)

## Kontext
Frontend (Angular) und Backend lagen gemeinsam im GitLab-Monorepo `gitlab.rz.htw-berlin.de/freiheit/fallakte` mit einer
gemeinsamen Pipeline. Das Backend soll neu mit Spring Boot implementiert werden; beide Teile sollen unabhängig entwickelt,
getestet und ausgeliefert werden. Das Werkzeug wird als Open Source veröffentlicht.

## Entscheidung
- Zwei öffentliche GitHub-Repositories: `jfreiheit/fallakte_frontend` und `jfreiheit/fallakte_backend`, Lizenz **EUPL-1.2**.
- Die bisherige Git-Historie wird pro Teil mit `git filter-repo` übernommen; frühere Demo-Passwörter werden dabei per
  `--replace-text` aus **allen** Commits entfernt (Prüfung mit `gitleaks`).
- Ein gemeinsames Planungsboard (GitHub Project 6). Stories, die beide Teile betreffen, liegen im Backend-Repo.
- Das GitLab-Repo wird nach erfolgreicher Umstellung des Deployments archiviert (nicht gelöscht).

## Betrachtete Alternativen
- **Monorepo auf GitHub:** einfacher für übergreifende Änderungen, aber gemeinsame Pipeline und Versionierung – verworfen.
- **Neustart ohne Historie:** einfacher, aber Verlust der Nachvollziehbarkeit – verworfen.

## Konsequenzen
- Übergreifende Änderungen (z. B. API-Änderungen) brauchen zwei Pull Requests; die API muss kompatibel weiterentwickelt werden.
- Öffentliche Repos: keine Geheimnisse im Code, Konfiguration ausschließlich über Umgebungsvariablen (`.env.example`).
