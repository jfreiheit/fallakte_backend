# GitLab Runner Setup für Debian 13

Diese Anleitung beschreibt, wie du einen GitLab-Runner auf dem Debian-13-Server einrichtest, der die CI/CD-Pipeline aus [.gitlab-ci.yml](.gitlab-ci.yml) ausführen kann.

---

## 1. GitLab Runner installieren

```bash
sudo apt update
sudo apt install -y curl gnupg ca-certificates

curl -L "https://packages.gitlab.com/install/repositories/runner/gitlab-runner/script.deb.sh" | sudo bash
sudo apt install -y gitlab-runner
```

---

## 2. Runner registrieren

Auf GitLab:
1. Projekt → Settings → CI/CD → Runners
2. „New project runner" öffnen
3. Tag(s) festlegen, z. B. `deploy`
4. Executor wählen: `shell`

Dann auf dem Server:

```bash
sudo gitlab-runner register \
  --url https://gitlab.com/DEIN_GITLAB_URL \
  --registration-token DEIN_REGISTRATION_TOKEN \
  --executor shell \
  --description "fallakte-debian13-runner" \
  --tag-list deploy
```

Alternativ bei einem Self-Managed GitLab:

```bash
sudo gitlab-runner register \
  --url https://gitlab.example.com \
  --registration-token DEIN_TOKEN \
  --executor shell \
  --description "fallakte-debian13-runner" \
  --tag-list deploy
```

---

## 3. nötige Pakete für den Runner

Der Runner führt Shell-Befehle aus. Damit die Pipeline läuft, müssen diese Tools vorhanden sein.

Wichtig: Auf Debian 13 sollte Node.js über das offizielle NodeSource-Repo installiert werden. Die Debian-Paketquelle kann bei `nodejs` + `npm` zu einem Konflikt führen. Falls bereits `npm` aus Debian vorhanden ist, installiere nur die fehlenden Basiswerkzeuge und lasse `nodejs`/`npm` unverändert:

```bash
sudo apt install -y rsync openssh-client sudo
```

Wenn `nodejs` oder `npm` auf dem Server fehlgeschlagen ist oder nicht korrekt vorhanden ist, installiere Node.js sauber über NodeSource:

```bash
curl -fsSL https://deb.nodesource.com/setup_22.x | sudo -E bash -
sudo apt install -y nodejs
```

Danach sollte `node -v` und `npm -v` funktionieren. Falls du bereits NodeSource-Installationen verwendest, nicht zusätzlich `apt install -y npm` aus Debian ausführen.

---

## 4. Runner darf Deploy-Befehle ausführen

Der GitLab-Runner läuft normalerweise als Benutzer `gitlab-runner`. Damit der Deploy-Schritt `sudo apt-get ...` und `sudo systemctl restart ...` ausführen kann, muss dieser Nutzer in sudo ohne Passwort erlaubt sein.

Datei erstellen:

```bash
sudo visudo -f /etc/sudoers.d/gitlab-runner
```

Inhalt:

```sudoers
gitlab-runner ALL=(root) NOPASSWD: /usr/bin/apt-get update, \
  /usr/bin/apt-get install -y *, \
  /bin/systemctl restart fallakte-api.service
```

Wenn du später weitere Befehle brauchst, ergänze sie dort.

---

## 5. SSH-Key für Deployment

Der Runner benötigt einen SSH-Key, um auf den Server zu deployen.

Als Benutzer `gitlab-runner`:

```bash
sudo -u gitlab-runner -H mkdir -p /home/gitlab-runner/.ssh
sudo -u gitlab-runner -H ssh-keygen -t ed25519 -C "gitlab-runner@debian13" -f /home/gitlab-runner/.ssh/id_ed25519
```

Den öffentlichen Key in den `~/.ssh/authorized_keys` des Deploy-Users auf dem Zielserver eintragen.

Wichtig: Falls die Datei noch nicht existiert, muss sie ausdrücklich angelegt werden.

Beispiel auf dem Zielserver:

```bash
mkdir -p ~/.ssh
chmod 700 ~/.ssh
touch ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys
cat /home/gitlab-runner/.ssh/id_ed25519.pub >> ~/.ssh/authorized_keys
```

---

## 6. Passwort oder Token dauerhaft hinterlegen

Die sauberste Lösung ist: kein Passwort, sondern einen SSH-Deploy-Key verwenden.

### Variante A: SSH-Deploy-Key (empfohlen)

1. Auf dem Server als `gitlab-runner` oder `deploy`-Benutzer einen Key erzeugen:

   ```bash
   sudo -u gitlab-runner -H ssh-keygen -t ed25519 -C "gitlab-runner@debian13" -f /home/gitlab-runner/.ssh/id_ed25519
   ```

2. Den öffentlichen Key `id_ed25519.pub` in GitLab eintragen:
   - GitLab → Preferences → SSH Keys (für den eigenen Nutzer) oder
   - Projekt → Settings → Repository → Deploy keys

3. Das Remote-Repository dann mit SSH-URL verwenden:

   ```bash
   git remote set-url origin git@gitlab.example.com:GROUP/REPO.git
   ```

Damit muss bei `git pull` oder `git fetch` nie mehr ein Passwort eingegeben werden.

### Variante B: HTTPS + Personal Access Token (PAT)

Wenn du stattdessen HTTPS verwendest, erzeugst du in GitLab einen Personal Access Token mit Rechten für das Repo (z. B. `read_repository`, `write_repository`).

Dann auf dem Server einmal konfigurieren:

```bash
git config --global credential.helper store
```

Und danach den Token einmal speichern:

```bash
printf 'https://<USER>:<PAT>@gitlab.example.com\n' >> ~/.git-credentials
```

Alternativ kannst du den Token auch nur für den `gitlab-runner`-Benutzer unter `/home/gitlab-runner/.git-credentials` speichern. Wichtig: Der Token wird dann als Klartext-Datei abgelegt – nur für den Server-Benutzer und mit passenden Dateirechten verwenden.

### Empfehlung für diesen Server

- Für die CI/CD-Deploy-Pipeline: SSH-Deploy-Key verwenden.
- Für manuelle `git pull`-Aufrufe auf dem Server: ebenfalls SSH-Deploy-Key verwenden, weil das am zuverlässigsten und sichersten ist.

---

## 7. GitLab-Variablen setzen

Im GitLab-Projekt unter Settings → CI/CD → Variables:

- `SSH_PRIVATE_KEY` = als GitLab-Variable vom Typ `File` anlegen, nicht als `Masked`-Wert.
  - Grund: GitLab erlaubt bei `Masked` keine Whitespace-/Zeilenumbruchwerte; ein SSH-Private-Key besteht aber aus mehreren Zeilen.
  - Den kompletten Inhalt der privaten SSH-Key-Datei einfügen, z. B. `/home/deploy/.ssh/id_ed25519` oder `/home/gitlab-runner/.ssh/id_ed25519`.
  - Nicht den öffentlichen Key (`.pub`) eintragen.
  - Nicht die Passphrase, sondern den tatsächlichen privaten Schlüssel inklusive `-----BEGIN OPENSSH PRIVATE KEY----- ... -----END OPENSSH PRIVATE KEY-----`.
  - Die dazugehörige öffentliche Key-Datei muss auf dem Zielserver in `~/.ssh/authorized_keys` des Deploy-Users liegen.
- `DEPLOY_USER` = z. B. `gitlab-runner`
- `DEPLOY_HOST` = z. B. `141.45.191.186`
- `DEPLOY_PATH` = z. B. `/opt/fallakte`
  - Die Deployment-Logik verwendet dann automatisch `"$DEPLOY_PATH/releases/fallakte"` als festes Release-Verzeichnis.
  - Dadurch wird bei jedem Deploy auf denselben Ordner geschrieben; ein `CI_COMMIT_SHA`-Suffix wird nicht mehr verwendet.

---

## 8. Runner-Status prüfen

```bash
sudo systemctl status gitlab-runner
sudo gitlab-runner list
```

---

## 9. Testlauf

Ein Test-Pipeline sollte auf `main` oder `master` laufen. Wenn der Runner korrekt eingerichtet ist, sollte der `deploy`-Job auf dem Server landen.
