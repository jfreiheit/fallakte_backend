# 0009 – Startpasswort muss beim ersten Login geändert werden

- **Status:** angenommen
- **Datum:** 2026-12-21
- **Beteiligte:** Projektverantwortlicher, Claude
- **Bezug:** Story #38, Sub-Issues #39 (Backend), jfreiheit/fallakte_frontend#13 und #14, ADR 0005

## Kontext
Admins vergeben Startpasswörter und übermitteln sie an die Fallmanager:innen. Bisher blieben diese Passwörter dauerhaft
gültig, und niemand konnte das eigene Passwort ändern. Die Story verlangt: Wechsel beim ersten Login erzwingen (auch für
alle bestehenden Konten), eigenes Passwort jederzeit änderbar, Admin kann ein neues Startpasswort vergeben.

## Entscheidung
- **Spalte `users.mustChangePassword`** (Flyway V3, `BOOLEAN NOT NULL DEFAULT true`). Der Standardwert `true` erfasst alle
  vorhandenen Konten (AK5) und jedes neu angelegte Konto. Nur die Demo-Konten des Profils `dev` starten mit `false`.
- **Der Wert steht im Token** (Claim `mustChangePassword`) und in der Antwort von Login und `GET /auth/me`. Der
  `AuthFilter` liefert für Tokens mit `true` auf allen Rollen-Routen (`/api/cases…`, `/api/users…`) **403** „Bitte
  zuerst ein eigenes Passwort vergeben.“ Erlaubt bleiben `/api/auth/me` und `/api/auth/change-password`.
- **`POST /api/auth/change-password`** mit `currentPassword` und `newPassword`:
  - neues Passwort mindestens 12 Zeichen, höchstens 72 Bytes (Grenze von bcrypt), anders als das bisherige
  - falsches bisheriges Passwort: **400** (nicht 401, damit die Oberfläche nicht abmeldet) und ein Fehlversuch für die
    Login-Sperre aus ADR 0005
  - Antwort wie beim Login: neues Token und Benutzer
- **`POST /api/users/:id/password`** (nur Admin, nur Fallmanager-Konten): setzt ein neues Startpasswort (≥ 6 Zeichen wie
  beim Anlegen) und `mustChangePassword = true`. Admins ändern ihr eigenes Passwort über `change-password`.
- Die Benutzerliste zeigt `mustChangePassword`, damit Admins sehen, wer das Startpasswort noch hat.

## Betrachtete Alternativen
- **Flag bei jeder Anfrage aus der Datenbank lesen:** verworfen. Das wäre eine zusätzliche Abfrage pro Anfrage, und das
  Verhalten des Filters für Tokens gelöschter Konten würde sich ändern. Nachteil der gewählten Lösung: Ein Zurücksetzen
  durch den Admin wirkt erst beim nächsten Login. Das verlangt AK4 so.
- **Tokens nach dem Wechsel ungültig machen:** verworfen. Dafür bräuchte es eine Sperrliste oder eine Token-Version in
  der Datenbank. Das alte Token behält ohnehin nur die Rechte, die es hatte.
- **Startpasswörter mit Ablaufdatum:** verworfen. Das ist komplexer und erzwingt den Wechsel trotzdem nicht.

## Konsequenzen
- Nach dem Deploy müssen alle Benutzer:innen in Produktion beim nächsten Login ein neues Passwort vergeben, auch Admins.
  Deshalb wurde das Frontend (#13) **vor** dem Backend ausgeliefert.
- Tokens von vor der Einführung haben den Claim nicht und gelten als `false`. Sie laufen höchstens noch 8 Stunden.
- Die API-Antworten von Login, `/auth/me` und `/users` haben ein Feld mehr. Die Vertragstests sind angepasst.
