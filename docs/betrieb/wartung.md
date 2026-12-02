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

> **Offen:** Ein automatisches Backup von Datenbank (`gaw`) und `/opt/fallakte/shared/uploads` ist noch nicht eingerichtet.
> Vor der Umstellung auf das Spring-Boot-Backend (US-04.11) wird es benötigt; bis dahin vor riskanten Änderungen manuell:
>
> ```bash
> sudo -u postgres pg_dump -Fc gaw > /root/gaw-$(date +%F).dump
> tar czf /root/uploads-$(date +%F).tgz -C /opt/fallakte/shared uploads
> ```
