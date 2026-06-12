# Produktions-Checkliste für Debian 13 + Apache2

Diese Liste hilft dir, den Server nach dem Deployment sauber zu verifizieren.

## 1. Backend-Service

```bash
sudo systemctl status fallakte-api.service
sudo journalctl -u fallakte-api.service -n 100 --no-pager
```

Erwartet:
- `Active: active (running)`
- kein `EXEC`- oder `MODULE_NOT_FOUND`-Fehler

## 2. Health-Check direkt auf dem Server

```bash
curl http://127.0.0.1:3000/api/health
```

Erwartet:
```json
{"status":"ok","service":"fallakte-server"}
```

## 3. Apache2-VHost prüfen

```bash
sudo apache2ctl -S
sudo systemctl status apache2
```

Erwartet:
- deine Domain auf Port 80 und 443
- kein Default-VHost führt auf deine App

## 4. HTTPS über die Domain

```bash
curl -I https://gaw.f4.htw-berlin.de/api/health
curl -I https://gaw.f4.htw-berlin.de/
```

Erwartet:
- HTTP 200 oder 204
- keine 404/500-Fehler

## 5. Frontend-Dateien vorhanden

```bash
ls -la /opt/fallakte/current/frontend/dist/fallakte/browser
```

Erwartet:
- `index.html`
- JavaScript-/CSS-Dateien vorhanden

## 6. Datenbankverbindung

```bash
cd /opt/fallakte/current/backend
npx prisma migrate status
```

Erwartet:
- Datenbankverbindung erfolgreich
- keine Migration-Fehler

## 7. Finaler Smoke-Test

```bash
curl https://gaw.f4.htw-berlin.de/api/health
curl https://gaw.f4.htw-berlin.de/
```

Wenn beide Aufrufe erfolgreich sind, ist der Produktions-Deploy vollständig funktionsfähig.
