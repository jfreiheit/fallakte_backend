# Regressions-Checkliste (Frontend gegen Backend)

Prüft von Hand, ob alle Funktionen der Oberfläche mit dem Backend zusammenspielen. Die automatischen Vertragstests
decken die API ab, diese Liste das **echte Frontend**. Pflicht vor und nach einer Backend-Umstellung (#28, AK7) und nach
größeren Änderungen an der API.

**In Produktion nie mit echten Fällen oder echten Konten testen.** Die Admin-Person legt zuerst ein Testkonto
`test.regression` an (Schritt 1). Alle Fallschritte laufen mit diesem Konto, am Ende wird alles wieder entfernt
(Schritte 11 und 12). Das Ergebnis mit Datum, Backend-Commit und Prüfer:in als Kommentar in der Story festhalten.

## Admin

1. **Benutzerverwaltung**
   - [ ] Anmelden als Admin → Benutzerverwaltung statt Fallübersicht
   - [ ] Liste zeigt alle Fallmanager:innen mit Anzahl der Fälle
   - [ ] Benutzer `test.regression` anlegen (Passwort ≥ 6 Zeichen) → erscheint mit 0 Fällen und dem Hinweis
     „Startpasswort“
   - [ ] Abmelden

## Fallmanager:in (als `test.regression`)

2. **Anmelden**
   - [ ] Falsches Passwort → rote Meldung „Ungültiger Benutzername oder Passwort.“
   - [ ] Richtiges Startpasswort → Seite „Passwort ändern“, nichts anderes erreichbar (ADR 0009)
   - [ ] Neues Passwort mit 11 Zeichen → Meldung „mindestens 12 Zeichen“; gleiches wie bisher → Meldung „unterscheiden“
   - [ ] Neues Passwort mit ≥ 12 Zeichen → leere Fallübersicht; Abmelden und mit dem neuen Passwort wieder anmelden
   - [ ] Benutzermenü → „Passwort ändern“ mit falschem bisherigem Passwort → Meldung, weiterhin angemeldet
   - [ ] Seite neu laden (F5) → weiterhin angemeldet
3. **Neuer Fall** („+ Neuer BEM-Fall“)
   - [ ] Ohne Vor-/Nachname → Hinweis „Bitte Vorname und Nachname angeben.“, nichts angelegt
   - [ ] Fall „Test Regression“ mit Unternehmen, Branche, Funktion, E-Mail und zwei Interessenvertretungen → erscheint
     mit Status „Offen“ und „gerade eben“
4. **Fallübersicht**: Suche nach „Regression“, Filter nach Unternehmen und Status grenzen die Liste ein
   - [ ] erledigt
5. **Profil bearbeiten**
   - [ ] Vorname, Unternehmen, E-Mail und eine weitere Interessenvertretung ändern → nach Neuladen weiterhin geändert
6. **Formulare** (z. B. Informationsgespräch)
   - [ ] Zwei Felder ausfüllen, speichern („Gespeichert.“) → nach Neuladen erneut öffnen: Inhalte sind da
7. **Dokumente** (im geöffneten Formular unten)
   - [ ] PDF und Word (.docx) hochladen → beide in der Liste
   - [ ] Dateiname mit Umlauten (z. B. „Ärztlicher Bericht.pdf“) bleibt korrekt
   - [ ] Herunterladen → Datei öffnet sich, Name stimmt
   - [ ] Textdatei (.txt) → Meldung „Nur Word- (.doc, .docx) und PDF-Dateien sind erlaubt.“
   - [ ] **Beide** Dokumente löschen (Sicherheitsabfrage) → Liste leer
8. **Status und Planung (Termine)**
   - [ ] Termin hinzufügen → erscheint mit Datum und „Geplant“
   - [ ] Datum, Status („Durchgeführt“) und Notiz ändern → nach Neuladen korrekt
   - [ ] Termin löschen (Sicherheitsabfrage) → verschwindet
9. **KFZA-Fragebogen**
   - [ ] Alle Fragen beantworten, eigene Belastung beschreiben → „Zu den Ergebnissen“ → „Ergebnisse speichern“
     („Ergebnisse gespeichert.“) → erscheint in der Fallakte
10. **Vorlagen**
    - [ ] Vorlagen-Seite öffnet sich, eine Vorlage (z. B. Informationsgespräch) lässt sich öffnen
11. **Abschließen und wieder öffnen** (jfreiheit/fallakte_backend#87)
    - [ ] „Profil bearbeiten“ → BEM-Status „Abgeschlossen“ → speichern (ohne Rückfrage) → Fallakte zeigt
      „Abgeschlossen – nur zum Lesen“, kein Stift, keine Termin-Knöpfe; Kachel/Filter „Abgeschlossen“ zählt 1
    - [ ] Informationsgespräch öffnen → Inhalt sichtbar, Felder gesperrt, kein „Speichern“, kein Hochladen/Löschen; Download geht
    - [ ] KFZA öffnen → Auswertung nur lesend, keine Knöpfe
    - [ ] Ganz unten „Fall wieder öffnen …“ → Rückfrage bestätigen → Status „Aktiv“, wieder bearbeitbar
12. **Testfall löschen** (seit jfreiheit/fallakte_frontend#26 über die Oberfläche)
    - [ ] Testfall öffnen → ganz unten „Fall löschen …“ → Abfrage nennt den Namen und die mitgelöschten Daten → „Abbrechen“ → Fall bleibt
    - [ ] Erneut „Fall löschen …“ → „Endgültig löschen“ → Fallakte schließt sich, Fallübersicht wieder leer,
      Kacheln und Status-Filter zeigen 0 (jfreiheit/fallakte_frontend#24)
    - [ ] Abmelden → Anmeldeseite; Zurück-Taste des Browsers zeigt keine Fälle

## Admin

13. **Aufräumen**
    - [ ] Als Admin `test.regression` löschen → verschwindet aus der Liste

## Mobil

14. - [ ] Smartphone-Ansicht (oder schmales Browserfenster): Anmelden, Fall öffnen, Formular öffnen

## Bekannte Fehler im Frontend (nicht Teil der Prüfung)

Beim Durchlauf am 2026-12-18 gefunden, sie bestehen mit Express und Spring gleichermaßen:

- Die Zahlen in den Kacheln („8 Gesamt, 3 Aktiv …“) und im Status-Filter sind fest im HTML eingetragen und passen nicht zu den eigenen Fällen.
- KFZA, „Weitere Belastungen“: Die Bewertung 1 bis 5 lässt sich nicht setzen, gespeichert wird `value: null`.
- Fälle lassen sich in der Oberfläche nicht löschen (die API kann es).
- Das Backend löscht beim Löschen eines Falls die Datenbankeinträge, aber nicht die Dateien im Upload-Ordner.

## Durchläufe

| Datum | Backend | Umgebung | Ergebnis |
|---|---|---|---|
| 2026-12-18 | Spring (Branch #28) | lokal, Profil `dev`, Angular-Dev-Server | Schritte 2–11 im Browser ok (mit Seed-Konto `maria.koch` statt Testkonto); Admin (1, 12) nur über die API geprüft (Browser-Automatisierung gestört); Mobil (13) nicht geprüft |
| 2026-12-18 | Spring (`9efee4e`), direkt nach der Umstellung | Produktion gaw, Testkonto `test.regression` | alle Schritte ok, Testkonto und Testfall wieder entfernt |
