#!/usr/bin/env bash
# Zeigt Alter und Inhalt der letzten erfolgreichen Sicherung (US-10).
# Exit-Code 0 = Sicherung jünger als 26 Stunden, 1 = zu alt, 2 = keine Sicherung vorhanden.
# Installiert als /usr/local/sbin/fallakte-backup-status.
BACKUP_DIR="${BACKUP_DIR:-/var/backups/fallakte}"
MAX_HOURS="${MAX_HOURS:-26}"

if [ ! -f "$BACKUP_DIR/last-success" ]; then
  echo "KEINE erfolgreiche Sicherung in $BACKUP_DIR gefunden."; exit 2
fi
age_h=$(( ( $(date +%s) - $(stat -c %Y "$BACKUP_DIR/last-success") ) / 3600 ))
echo "Letzte erfolgreiche Sicherung: $(cat "$BACKUP_DIR/last-success") (vor ${age_h} h)"
echo "Vorhandene Sicherungen:"
for f in "$BACKUP_DIR"/gaw_*.dump "$BACKUP_DIR"/uploads_*.tgz; do
  [ -e "$f" ] && printf '  %s\t%s\n' "$(du -h "$f" | cut -f1)" "$f"
done
df -h "$BACKUP_DIR" | tail -1 | awk '{print "Platte: " $4 " frei (" $5 " belegt)"}'
systemctl list-timers fallakte-backup.timer --no-pager 2>/dev/null | sed -n 2p | awk '{print "Nächster Lauf: " $1 " " $2 " " $3}'
if [ "$age_h" -gt "$MAX_HOURS" ]; then
  echo "WARNUNG: Letzte Sicherung ist älter als ${MAX_HOURS} h – journalctl -u fallakte-backup prüfen!"; exit 1
fi
