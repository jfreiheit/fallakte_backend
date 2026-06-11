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

Der Runner führt Shell-Befehle aus. Damit die Pipeline läuft, müssen diese Tools vorhanden sein:

```bash
sudo apt install -y nodejs npm rsync openssh-client sudo
```

---

## 4. Runner darf Deploy-Befehle ausführen

Der GitLab-Runner läuft normalerweise als Benutzer `gitlab-runner`. Damit der Deploy-Schritt `sudo systemctl restart ...` ausführen kann, muss dieser Nutzer in sudo ohne Passwort erlaubt sein.

Datei erstellen:

```bash
sudo visudo -f /etc/sudoers.d/gitlab-runner
```

Inhalt:

```sudoers
gitlab-runner ALL=(root) NOPASSWD: /bin/systemctl restart fallakte-api.service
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

Beispiel auf dem Zielserver:

```bash
mkdir -p ~/.ssh
chmod 700 ~/.ssh
cat /home/gitlab-runner/.ssh/id_ed25519.pub >> ~/.ssh/authorized_keys
chmod 600 ~/.ssh/authorized_keys
```

---

## 6. GitLab-Variablen setzen

Im GitLab-Projekt unter Settings → CI/CD → Variables:

- `SSH_PRIVATE_KEY` = privater SSH-Key für den Runner
- `DEPLOY_USER` = z. B. `deploy`
- `DEPLOY_HOST` = z. B. `192.168.1.50`
- `DEPLOY_PATH` = z. B. `/opt/fallakte`

---

## 7. Runner-Status prüfen

```bash
sudo systemctl status gitlab-runner
sudo gitlab-runner list
```

---

## 8. Testlauf

Ein Test-Pipeline sollte auf `main` oder `master` laufen. Wenn der Runner korrekt eingerichtet ist, sollte der `deploy`-Job auf dem Server landen.
