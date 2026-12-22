# Lunchrunner v2 – Konzept

Ziel: Kollegen/Haushalt bestellen mittags über lunchrunner.de; der Lunchrunner kauft alles beim Lieferdienst ein. Die Seite berechnet Preise, zeigt eine Einkaufsliste und pflegt die Produkte über einen geschützten Admin-Bereich.

## 1. Funktionen

### Bestellseite (`/`)
- Produktauswahl aus den aktiven Produkten, mit Bild, Einheit (z. B. "1 Stück", "500 g") und Grundpreis.
- Optionen je Produkt (Einzelauswahl / Mehrfachauswahl mit Aufpreis) – bestehendes Schema bleibt.
- Warenkorb mit Menge, Live-Rechnung (Zwischensumme, Optionen, Gesamt) in EUR.
- Bestellung speichern, ändern, löschen – nur durch das Gerät, das sie angelegt hat.
- Name automatisch erkannt (siehe 2); sonst einmalige Rückfrage.
- Übersicht "Heute bestellt": Liste aller Bestellungen mit Summen.

### Einkaufsliste für den Lunchrunner (`/` Tab "Einkauf" oder `/einkauf`)
- Aggregiert alle heutigen Bestellungen: Produkt × Menge, Optionen, Gesamtsumme.
- Druck-/Kopieransicht für den Einkauf beim Lieferdienst.
- Tagesfilter (heute, Datum wählbar) – Standard ist "heute".

### Admin (`/admin`)
- Login über Keycloak (OIDC, Authorization Code + PKCE).
- Produkte anlegen, bearbeiten, deaktivieren, löschen (löschen nur ohne Bezug zu Bestellungen; sonst deaktivieren).
- Felder: Name, Beschreibung, Bild (Upload, max. 2 MB, JPG/PNG/WebP), Einheit, Preis brutto (EUR), Kategorie, Sortierung, aktiv, Optionen.
- Hinweis: der Lieferdienst hat keine öffentliche Bestell-API. Preise werden manuell gepflegt, es gibt keinen automatischen Preisabgleich.

## 2. Nutzer-Erkennung ohne Konto

Ein Konto für Besteller gibt es nicht. Erkennung in drei Stufen:

1. **Gerät bekannt:** Eine Geräte-UUID liegt im `localStorage`. Mit ihr ist der Name sofort da.
2. **Gerät neu, Netzwerk bekannt:** Beim ersten Besuch wird ein Hash aus IP (mit Server-Salt) und User-Agent gebildet. Passt er zu einem bekannten Namen, fragt die Seite: "Bist du Michael?" – Ja/Nein.
3. **Unbekannt:** Die Seite fragt einmal nach dem Namen und speichert ihn für das Gerät.

Datenschutz: Die IP wird nie im Klartext gespeichert, nur als gesalzener Hash. Die Datenschutzerklärung muss das nennen.

## 3. Architektur

| Baustein | Technik | Hinweis |
|---|---|---|
| Backend | Java 21, Spring Boot 3, Flyway, JPA | bestehender Code wird weitergeführt |
| Datenbank | PostgreSQL 16 | eigener Container im Stack |
| Frontend | statisches HTML/CSS/JS (vanilla), vom Backend ausgeliefert | kein Build-Schritt, mobile first |
| Auth Admin | Keycloak 26 (`auth.barborka.de`), Realm `lunchrunner` | Spring Resource Server prüft JWT, Admin-Rolle `lunchrunner-admin` |
| Live-Update | Polling alle 10 s (statt Socket.IO) | ein Port weniger, kein Sonderpfad im Proxy |
| Uploads | Docker-Volume `/data/uploads`, öffentlich unter `/uploads/...` | Dateinamen = UUID |
| Container | Portainer-Stack `lunchrunner`: `app` + `db` | Port nur auf 127.0.0.1 |
| Proxy/TLS | Plesk-Domain `lunchrunner.de` als nginx-Reverse-Proxy, Let's Encrypt | wie bei den anderen Diensten |

Wegfallen: Clerk (Admin-Login), netty-socketio, Plesk-Post-Deploy-Skript, SSH-Deploy-Workflow.

## 4. Datenmodell (Änderungen)

- `products`: + `image_path TEXT`, + `unit TEXT` (z. B. "Stück", "500 g"), + `sort_order INT`.
- `orders`: unverändert; Items behalten den Preis-Snapshot.
- neu `known_devices`: `device_id UUID PK`, `display_name TEXT`, `ip_hash TEXT`, `ua_hash TEXT`, `first_seen`, `last_seen`.

## 5. API (Kurzfassung)

| Methode | Pfad | Zugriff |
|---|---|---|
| GET | `/api/products` | öffentlich (nur aktive) |
| GET/POST/PUT/DELETE | `/api/orders[/{id}]` | Geräte-ID im Header |
| GET | `/api/orders/summary?date=` | öffentlich (Einkaufsliste) |
| GET | `/api/identity` | öffentlich: liefert bekannten Namen oder Vorschlag |
| PUT | `/api/identity/name` | Geräte-ID; setzt Namen |
| GET/POST/PUT/DELETE | `/api/admin/products[/{id}]` | Rolle `lunchrunner-admin` |
| POST | `/api/admin/products/{id}/image` | Rolle `lunchrunner-admin` |
| GET | `/api/auth/config` | öffentlich: Keycloak-URL, Client-ID |

## 6. Design

- Modern und ruhig: helle Oberfläche, Karten, große Bilder, eine Akzentfarbe, Dark-Mode per `prefers-color-scheme`.
- Ein-Hand-Bedienung am Handy; Hauptaktion ("Bestellung absenden") immer sichtbar.
- Deutsch, Preise mit Komma, keine unnötigen Schritte.

## 7. Sicherheit

- Admin-Endpunkte nur mit gültigem Keycloak-JWT und Rolle; Token-Prüfung im Backend, nicht nur im Browser.
- Geräte-ID-Prüfung bei Bestellungen (wie bisher).
- Upload: Typ per Magic-Bytes prüfen, Größe begrenzen, kein Pfad aus Benutzereingabe.
- Secrets nur über Portainer-Stack-Variablen (DB-Passwort, Salt). Nichts im Repo.
- Impressum und Datenschutz sind Pflicht; Platzhalter, bis Adresse und Angaben feststehen.

## 8. Deployment

1. Push auf `main` → GitHub Action: `mvn test` (Unit + Smoke-Test).
2. Bei Grün: Action ruft den **Portainer-Git-Stack-Webhook** auf.
3. Portainer zieht das Repo und baut die Images neu (`docker compose build`), danach `up -d`.
4. Flyway-Migrationen laufen beim Start.
5. Verifikation durch die Action: `GET /api/health` muss 200 liefern; sonst Fehler im Workflow.

Einmalig nötig: Stack in Portainer anlegen (Repository, Pfad `lunchrunner/docker-compose.yml`, Umgebungsvariablen setzen, Webhook aktivieren). Der Webhook-URL-Wert wird als GitHub-Secret `PORTAINER_WEBHOOK_URL` hinterlegt.

## 9. Infrastruktur-Schritte

- DNS: `lunchrunner.de` und `www` auf `217.154.199.39` (aktuell zeigen sie auf `217.160.0.89`).
- Plesk: Domain existiert bereits; nginx-Vhost mit `location ~ ^/ { proxy_pass http://127.0.0.1:3000; }`; Let's Encrypt.
- Keycloak: Realm `lunchrunner`, Client `lunchrunner-admin` (public, PKCE S256, Redirect `https://lunchrunner.de/admin*`), Rolle `lunchrunner-admin`, Admin-Benutzer.
- Uptime Kuma: HTTP-Monitor für `https://lunchrunner.de/api/health`.

## 10. Umsetzungsschritte

| # | Schritt | Abnahme |
|---|---|---|
| 1 | Konzept | dieses Dokument, freigegeben |
| 2 | Backend: Keycloak statt Clerk, Migration V2, Identity-API, Upload | `mvn test` grün |
| 3 | Frontend: Bestellseite, Einkaufsliste, Admin, neues Design | Browser-Test mit Screenshot |
| 4 | Docker/Stack: Compose ohne Hardcoded-Secrets, Healthcheck | `docker compose up` lokal grün |
| 5 | CI: Action mit Tests und Webhook | Push erzeugt Deploy |
| 6 | Infrastruktur: DNS, Plesk-Proxy, Zertifikat, Keycloak-Realm, Kuma | HTTPS 200, Login klappt |

## 11. Offene Entscheidungen

Siehe Rückfragen im Chat (Keycloak-Realm, DNS, Webhook-Variante, Socket.IO vs. Polling).
