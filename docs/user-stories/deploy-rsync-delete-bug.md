# Deploy-Pipeline löschte `backend/dist/` direkt nach dem Schreiben

**Status:** behoben · **Datum:** 2026-08-07 · **Art:** Produktions-Ausfall / CI/CD-Bug

## Ausgangslage

Bei der Diagnose, warum ein automatisches Deployment nach `git push` nicht
auf `gaw.f4.htw-berlin.de` ankam (siehe
[handbuch-verlinkung.md](./handbuch-verlinkung.md) für den ursprünglichen
Anlass), zeigte sich zunächst ein Berechtigungsproblem: Die Dateien unter
`/opt/fallakte/releases/fallakte/backend/dist/` gehörten auf dem
Zielserver einem anderen Benutzer als `gitlab-runner`, mit dem die
Pipeline sich per SSH verbindet – `rsync` scheiterte mit
`Permission denied`. Das wurde serverseitig per `chown -R
gitlab-runner:gitlab-runner /opt/fallakte/releases` behoben.

Danach lief die Pipeline weiter, aber `fallakte-api.service` kam nicht
mehr hoch:

```
Error: Cannot find module '/opt/fallakte/releases/fallakte/backend/dist/index.js'
```

## Root Cause

`.gitlab-ci.yml` führte im `deploy`-Job **zwei separate `rsync
--delete`-Aufrufe gegen dasselbe Zielverzeichnis** (`$RELEASE_DIR/backend/`)
aus:

```yaml
- rsync -rlvO --delete -e "ssh $SSH_OPTS" backend/dist/ ".../backend/dist/"
- rsync -rlvO --delete -e "ssh $SSH_OPTS" backend/package.json backend/package-lock.json backend/tsconfig.json backend/prisma/ ".../backend/"
```

`rsync --delete` löscht bei jedem Aufruf im Zielverzeichnis alles, was in
der **aktuellen** Quellliste dieses einen Aufrufs nicht vorkommt – nicht
nur, was insgesamt über mehrere Aufrufe hinweg fehlt. Der zweite Befehl
kennt `backend/dist/` nicht (es ist nicht Teil seiner Quellliste) und
löschte es deshalb direkt wieder, obwohl der erste Befehl es Sekunden
zuvor korrekt geschrieben hatte:

```
deleting dist/index.js
deleting dist/db.js
deleting dist/
```

Da `$RELEASE_DIR` bei jedem Deploy wiederverwendet wird (kein
`CI_COMMIT_SHA`-Suffix, siehe `GITLAB_RUNNER_SETUP.md`), blieb dieses
Verhalten bislang unbemerkt: Alle vorherigen Deploy-Läufe scheiterten
bereits vorher am oben genannten Berechtigungsproblem beim ersten
`rsync`, sodass der zweite, destruktive Aufruf nie erreicht wurde. Erst
nach dessen Behebung trat dieser zweite, unabhängige Fehler zutage.

## Fix

`--delete` beim zweiten `rsync`-Aufruf entfernt – dort werden nur wenige,
namentlich bekannte Konfigurationsdateien synchronisiert
(`package.json`, `package-lock.json`, `tsconfig.json`, `prisma/`), ein
Aufräumen alter Dateien ist dort nicht nötig. `--delete` bleibt bei den
beiden eigentlichen Build-Output-Syncs (`backend/dist/`,
`frontend/dist/`) erhalten, wo es sinnvoll alte, nicht mehr vorhandene
Build-Artefakte entfernt.

```diff
- rsync -rlvO --delete -e "ssh $SSH_OPTS" backend/package.json backend/package-lock.json backend/tsconfig.json backend/prisma/ "$DEPLOY_USER@$DEPLOY_HOST:$RELEASE_DIR/backend/"
+ rsync -rlvO -e "ssh $SSH_OPTS" backend/package.json backend/package-lock.json backend/tsconfig.json backend/prisma/ "$DEPLOY_USER@$DEPLOY_HOST:$RELEASE_DIR/backend/"
```

## Betroffene Dateien

- `.gitlab-ci.yml`

## Test

Nach dem Push wird die Pipeline automatisch neu ausgelöst. Erfolgskriterium:

1. `deploy`-Job wird grün.
2. `https://gaw.f4.htw-berlin.de/api/health` liefert wieder `200`
   `{"status":"ok","service":"fallakte-server"}` statt `503`.
3. `https://gaw.f4.htw-berlin.de/handbuch/` liefert `200` (ursprünglicher
   Anlass der Diagnose).
4. Auf dem Server: `systemctl status fallakte-api.service` zeigt „active
   (running)“ ohne Neustart-Schleife (`restart counter` bleibt stabil).

## Bekannte Einschränkungen / mögliche Anschlussarbeiten

- Die Berechtigungskorrektur (`chown -R gitlab-runner:gitlab-runner
  /opt/fallakte/releases`) war unabhängig von diesem Fix notwendig und
  wurde bereits serverseitig durchgeführt (nicht Teil dieses Commits).
- `RELEASE_DIR` wird bei jedem Deploy wiederverwendet statt pro Commit neu
  angelegt. Das spart Plattenplatz, macht Deploys aber empfindlicher
  gegenüber genau solchen Teilsynchronisations-Fehlern, da alte Zustände
  nicht automatisch verschwinden. Ein Wechsel auf
  Ordner-je-Release (`$CI_COMMIT_SHA`) mit atomarem Symlink-Wechsel wäre
  robuster, war für diesen gezielten Fix aber nicht notwendig.
