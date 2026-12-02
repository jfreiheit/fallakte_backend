#!/usr/bin/env bash
# Tägliche, konsistente Sicherung der BEM-Fallakte: Datenbank + hochgeladene Dokumente.
# US-10 (jfreiheit/fallakte_backend#55). Installiert als /usr/local/sbin/fallakte-backup,
# ausgeführt als root durch fallakte-backup.timer (01:30 Uhr, vor der VM-Sicherung der HTW).
#
# Ablauf: pg_dump -Fc → Prüfung mit pg_restore --list → tar der Uploads → Prüfung mit tar -t
#         → erst dann ins Sicherungsverzeichnis verschieben → Markierung last-success → Alte löschen.
# Alle Werte lassen sich per Umgebungsvariable überschreiben (z. B. für Tests).
set -euo pipefail
umask 077   # Sicherungen enthalten Personendaten: nur für den Besitzer (root) lesbar

BACKUP_DIR="${BACKUP_DIR:-/var/backups/fallakte}"
UPLOADS_DIR="${UPLOADS_DIR:-/opt/fallakte/shared/uploads}"
DB="${DB:-gaw}"                 # Datenbankname oder Verbindungs-URI
DB_USER="${DB_USER-postgres}"  # Systembenutzer für pg_dump (lokale peer-Anmeldung, kein Passwort); leer = aktueller Benutzer
KEEP_DAYS="${KEEP_DAYS:-7}"     # so viele Tage bleiben lokal; ältere Stände liegen in der VM-Sicherung
PG_BIN="${PG_BIN:-}"            # optionales Verzeichnis der PostgreSQL-Programme, mit abschließendem /

log() { echo "fallakte-backup: $*"; }
run_as_db_user() {
  if [ -n "$DB_USER" ] && [ "$(id -un)" != "$DB_USER" ]; then runuser -u "$DB_USER" -- "$@"; else "$@"; fi
}

ts=$(date +%F_%H%M%S)
mkdir -p "$BACKUP_DIR"
chmod 700 "$BACKUP_DIR"
tmp=$(mktemp -d "$BACKUP_DIR/.tmp.XXXXXX")
trap 'rm -rf "$tmp"' EXIT

# 1) Datenbank (konsistenter Schnappschuss innerhalb einer Transaktion)
dump="$tmp/gaw_$ts.dump"
run_as_db_user "${PG_BIN}pg_dump" -Fc -d "$DB" > "$dump"
entries=$("${PG_BIN}pg_restore" --list "$dump" | grep -cv '^;' || true)
[ "$entries" -gt 0 ] || { log "FEHLER: Dump enthält keine Einträge"; exit 1; }
log "Datenbank gesichert: $(du -h "$dump" | cut -f1), $entries Einträge"

# 2) Hochgeladene Dokumente
uploads="$tmp/uploads_$ts.tgz"
tar czf "$uploads" -C "$(dirname "$UPLOADS_DIR")" "$(basename "$UPLOADS_DIR")"
files=$(tar tzf "$uploads" | grep -cv '/$' || true)
log "Uploads gesichert: $(du -h "$uploads" | cut -f1), $files Dateien"

# 3) Erst nach erfolgreicher Prüfung übernehmen
mv "$dump" "$uploads" "$BACKUP_DIR/"
date '+%F %T' > "$BACKUP_DIR/last-success"

# 4) Aufräumen: nur die letzten KEEP_DAYS Tage behalten
find "$BACKUP_DIR" -maxdepth 1 -type f \( -name 'gaw_*.dump' -o -name 'uploads_*.tgz' \) \
     -mtime +"$((KEEP_DAYS - 1))" -print -delete | sed 's/^/fallakte-backup: entfernt /'

log "fertig ($BACKUP_DIR)"
