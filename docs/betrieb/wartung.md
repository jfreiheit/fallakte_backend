# Wartung

## Updates

- **Sicherheitsupdates** installiert `unattended-upgrades` automatisch. Voraussetzung ist ein intaktes Paketsystem –
  `dpkg --audit` muss leer sein. (Im Dezember 2026 war es durch eine unterbrochene Installation blockiert; dadurch
  hatten sich 78 Updates angestaut.)
- **Monatlich** prüfen: `apt-get -s upgrade | grep -c '^Inst'`; bei Bedarf `apt-get upgrade` und Neustart in einem ruhigen Moment.
- Nach einem Neustart: `systemctl is-active fallakte-api apache2 postgresql 'actions.runner.*'`.

## Plattenplatz

Die Platte ist klein (9,8 GB). Größte Verbraucher und was man tun kann:

| Ort | Größe (ca.) | Maßnahme |
|---|---|---|
| `/var/cache/apt` | wächst mit Updates | `apt-get clean` (jederzeit sicher) |
| `/opt/fallakte/backend/releases` | ~280 MB je Release, 3 werden behalten | automatisch; manuell: alte Ordner löschen, **nie** den, auf den `current` zeigt |
| `/opt/fallakte/frontend/releases` | wenige MB | automatisch |
| `/opt/actions-runner` | ~1 GB | alte Runner-Versionen nach Selbst-Update entfernt der Runner selbst |
| `/opt/fallakte/shared/uploads` | Nutzdaten | **nie löschen** – gehört ins Backup |

## Runner

- Status auf GitHub: *Repo → Settings → Actions → Runners* (beide müssen „Idle“ oder „Active“ sein).
- Auf gaw: `systemctl status 'actions.runner.*'`, Logs: `journalctl -u 'actions.runner.*' -n 50`.
- Die Runner **aktualisieren sich selbst**. Ist ein Runner länger offline, akzeptiert GitHub ihn ggf. nicht mehr →
  neu registrieren (siehe [server.md](./server.md#neu-einrichten-kurzfassung), Schritt 6, mit `--replace`).
- Runner entfernen: im Runner-Ordner `./svc.sh stop && ./svc.sh uninstall`, dann
  `sudo -u fallakte-deploy ./config.sh remove --token <Token aus den Repo-Einstellungen>`.

## Backups

Zwei Ebenen (US-10, #55):

1. **VM-Sicherung durch die HTW** – täglich, ganzer Server, zweiter Standort.
2. **Konsistente Anwendungssicherung** – täglich **01:30 Uhr** (vor der VM-Sicherung) durch `fallakte-backup.timer`:
   `pg_dump -Fc` der Datenbank `gaw` und `tar` von `/opt/fallakte/shared/uploads` nach `/var/backups/fallakte/`
   (nur root, 7 Tage). Die VM-Sicherung enthält damit immer einen sauberen, einzeln wiederherstellbaren Stand –
   ein Abbild der laufenden Datenbank allein wäre nur „absturzkonsistent“.

Dateien im Repo: [`ops/backup/`](../../ops/backup/) (Skript, Status-Skript, systemd-Service und -Timer).

### Prüfen

```bash
fallakte-backup-status          # Alter der letzten Sicherung, vorhandene Dateien, nächster Lauf (Exit 1 = älter als 26 h)
journalctl -u fallakte-backup -n 20
systemctl --failed              # ein fehlgeschlagener Lauf erscheint hier
```

### Sofort sichern (z. B. vor riskanten Änderungen)

```bash
systemctl start fallakte-backup && fallakte-backup-status
```

### Installation (einmalig, als root)

Dateien aus einem festen Commit laden und Prüfsummen vergleichen (Werte stehen im Installations-Kommentar von #56):

```bash
C=<commit>; B=https://raw.githubusercontent.com/jfreiheit/fallakte_backend/$C/ops/backup
curl -fsSL -o /usr/local/sbin/fallakte-backup        $B/fallakte-backup.sh
curl -fsSL -o /usr/local/sbin/fallakte-backup-status $B/fallakte-backup-status.sh
curl -fsSL -o /etc/systemd/system/fallakte-backup.service $B/fallakte-backup.service
curl -fsSL -o /etc/systemd/system/fallakte-backup.timer   $B/fallakte-backup.timer
sha256sum /usr/local/sbin/fallakte-backup* /etc/systemd/system/fallakte-backup.*   # mit den veröffentlichten Werten vergleichen
chmod 755 /usr/local/sbin/fallakte-backup /usr/local/sbin/fallakte-backup-status
systemctl daemon-reload && systemctl enable --now fallakte-backup.timer
```

### Wiederherstellen

Anleitung folgt mit dem Wiederherstellungstest (#57).
