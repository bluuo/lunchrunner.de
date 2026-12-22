# Lunchrunner

Mittagessen-Bestellung für den REWE Lieferservice. Bestellen, Preise rechnen, Einkaufsliste für den Lunchrunner, Produktpflege im Admin-Bereich.

- **Bestellseite** (`/`): Name wird über Gerät und Netzwerk erkannt, sonst einmal abgefragt. Sortiment mit Bildern, Einheiten, Optionen und Live-Preis. Bestellung ändern oder löschen bis Annahmeschluss.
- **Einkaufsliste**: alle Bestellungen eines Tages zusammengefasst, druckbar und als Text kopierbar.
- **Admin** (`/admin`): Anmeldung über Keycloak (Realm `lunchrunner`, Rolle `lunchrunner-admin`). Produkte, Einstellungen, Rückmeldungen.
- **Rückmeldungen**: Produktwünsche und Preisabweichungen.

Konzept: `docs/KONZEPT.md`.

## Aufbau

```
lunchrunner/
├─ backend/           Spring Boot 3 (Java 21), Flyway, PostgreSQL, Keycloak-JWT
│  ├─ Dockerfile
│  └─ src/            Code und Tests
├─ frontend/          statisches HTML/CSS/JS (wird ins Jar eingepackt)
├─ docker-compose.yml Portainer-Stack: db + app
└─ .env.example       benötigte Stack-Variablen
```

## Lokal testen

```bash
mvn -f backend/pom.xml test      # Unit-Tests: Preise, Bestellfenster, Einkaufsliste, Namen, Bilder
```

## Deployment

1. Push auf `main` startet die GitHub-Action: Tests, dann Webhook an Portainer, dann Health-Check auf `https://lunchrunner.de/api/health`. Die Datei liegt unter `ci/github-actions-deploy.yml` und muss nach `.github/workflows/deploy.yml` verschoben werden (siehe unten).
2. Portainer baut das Image aus dem Git-Repo neu und startet den Stack. Flyway migriert die Datenbank beim Start.

### Einmalig: GitHub-Action aktivieren

Der Token der Automatisierung darf keine Workflow-Dateien schreiben (fehlender Scope `workflow`). Deshalb:

1. Datei `ci/github-actions-deploy.yml` nach `.github/workflows/deploy.yml` im Repo-Root verschieben (GitHub-Weboberfläche: Add file → Create new file).
2. Secret `PORTAINER_WEBHOOK_URL` anlegen.

### Einmalig in Portainer

1. **Stacks → Add stack → Repository**, Repository-URL `https://github.com/bluuo/lunchrunner.de`, Branch `main`, Compose-Pfad `lunchrunner/docker-compose.yml`.
2. **Environment variables**: `LR_DB_PASSWORD` und `LR_IP_SALT` setzen (Werte aus `.env.example` als Vorlage, nicht ins Repo).
3. **Automatic updates → Webhook** aktivieren. Die URL unter `PORTAINER_WEBHOOK_URL` als Secret in GitHub hinterlegen (Repo → Settings → Secrets → Actions).

### Reverse-Proxy (Plesk)

`lunchrunner.de` proxyt auf `127.0.0.1:3010` (Variable `LR_PORT`, Standard 3010, weil 3000 von Rallly belegt ist). Der Location-Block lautet `location ~ ^/ { proxy_pass http://127.0.0.1:3010; }`.

## Keycloak

Realm `lunchrunner` auf `auth.barborka.de`, Client `lunchrunner-admin` (öffentlich, PKCE S256, Redirect `https://lunchrunner.de/admin*`), Realm-Rolle `lunchrunner-admin`. Admin-Benutzer gehört der Rolle an. Das Backend prüft Signatur, Issuer und Rolle jedes Admin-Requests.

## Datenschutz

Die IP-Adresse wird nie gespeichert, nur gesalzen gehasht. Die Gerätekennung liegt im Browser. Details in `frontend/datenschutz.html`.

## Offene Platzhalter

`frontend/impressum.html` und `frontend/datenschutz.html` enthalten markierte Platzhalter (Straße, PLZ, Löschfrist).

<!-- Deploy-Test 10:34:24 -->
