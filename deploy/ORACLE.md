# Closed Beta auf Oracle Cloud Free hosten

Diese Anleitung bringt Battle of the Universe kostenlos ins Internet: auf eine *Always Free*-VM
bei Oracle Cloud, mit HTTPS über Caddy und einer kostenlosen DuckDNS-Adresse. Am Ende läuft die
Closed Beta unter `https://<name>.duckdns.org`, nur mit den Konten aus der `.env`.

**Zeitbedarf:** etwa 1 bis 1,5 Stunden, davon ~10 Minuten Wartezeit beim ersten Build.
**Kosten:** 0 €. Oracle verlangt zur Identitätsprüfung eine Kreditkarte, belastet sie aber nicht,
solange du innerhalb der Always-Free-Grenzen bleibst.

Überblick:

```
Browser ──HTTPS──▶ Caddy (VM, Port 443) ──▶ nginx/Frontend (127.0.0.1:8081) ──/api──▶ Backend ──▶ Postgres
```

Befehle mit `$` laufen **auf deinem PC**, Befehle mit `ubuntu$` **auf der VM**.

---

## 1. Oracle-Konto anlegen

1. Auf <https://signup.cloud.oracle.com> registrieren.
2. **Home Region mit Bedacht wählen.** Sie lässt sich später nicht mehr ändern, und Always-Free-VMs
   gibt es nur dort. Für Deutschland passt **Germany Central (Frankfurt)**.
3. Kreditkarte zur Prüfung angeben. Es kann einige Minuten dauern, bis das Konto freigeschaltet ist.

> **Tipp – Konto auf „Pay As You Go“ umstellen** (*Billing & Cost Management → Upgrade and Manage
> Payment*): Always-Free-Ressourcen bleiben kostenlos. Oracle fordert dann aber keine VMs mehr
> zurück, die 7 Tage lang kaum ausgelastet waren. Bei einer kleinen Beta mit zwei Spielern kann
> das sonst passieren (siehe [Fehlerbehebung](#fehlerbehebung)). Optional, aber empfohlen. Wenn du
> umstellst, lege unter *Budgets* zur Sicherheit ein Budget von 1 € mit E-Mail-Warnung an.

## 2. SSH-Schlüssel erzeugen (falls du noch keinen hast)

```sh
$ ssh-keygen -t ed25519 -f ~/.ssh/oracle_botu -C "botu-beta"
$ cat ~/.ssh/oracle_botu.pub      # diesen Inhalt brauchst du gleich
```

## 3. VM per Terraform-Stack erstellen

Die VM samt Netzwerk beschreibt der Terraform-Stack in [`oracle/main.tf`](oracle/main.tf). Oracles
*Resource Manager* führt ihn direkt in der Konsole aus, du musst lokal nichts installieren. Der Stack legt an:

- ein eigenes Netzwerk (VCN, Subnetz, Internet-Gateway) mit **Ports 22, 80 und 443 offen**,
- die VM `botu-beta`: `VM.Standard.A1.Flex` (Ampere), **2 OCPUs, 12 GB RAM**, das neueste
  **Canonical Ubuntu 24.04**, mit **öffentlicher IP** und deinem SSH-Schlüssel,
- ein cloud-init-Skript, das beim ersten Start die VM-Firewall öffnet, Updates einspielt und
  Docker installiert (siehe Schritt 4 und 5).

Vorgehen:

1. Den Stack als Zip packen (oder den Repo-Ordner später direkt als *Folder* hochladen):
   ```sh
   $ cd BattleOfTheUniverse/deploy/oracle && zip ~/botu-stack.zip main.tf
   ```
2. In der Oracle-Konsole: *☰ → Developer Services → Resource Manager → Stacks → Create stack*.
   *My configuration* → *.Zip file* → `botu-stack.zip` hochladen. Name z. B. `botu-beta`,
   Compartment: dein Root-Compartment (Standard). *Next*.
3. Variablen ausfüllen:

   | Variable | Wert |
   |---|---|
   | `ssh_public_key` | Inhalt von `~/.ssh/oracle_botu.pub` (eine Zeile, beginnt mit `ssh-ed25519`) |
   | `availability_domain_number` | `1` (bei „Out of capacity“ später `2` oder `3`) |
   | `ocpus` / `memory_in_gbs` | `2` / `12` so lassen (Always Free erlaubt zusammen bis 4 / 24) |
   | `compartment_ocid` | vorausgefüllt, so lassen |

4. *Next* → **Run apply** ankreuzen → *Create*. Nach 2–3 Minuten steht der Job auf
   **Succeeded**. Unter *Job details → Outputs* stehen `public_ip` (im Folgenden `<IP>`) und der
   fertige `ssh`-Befehl.

> **„Out of capacity for shape VM.Standard.A1.Flex“?** Das kommt bei Ampere häufig vor. Im Stack
> *Edit → Edit stack → Next*, `availability_domain_number` auf `2` oder `3` setzen, speichern und
> *Apply* erneut ausführen. Klappt keine, ein paar Stunden später nochmal *Apply* starten.
> Was schon angelegt wurde (Netzwerk), bleibt stehen und wird wiederverwendet.

Später ändern oder entfernen: Nach Änderungen an `main.tf` neu zippen, unter *Edit stack* hochladen,
dann *Apply*. *Destroy* löscht VM **und alle Spielstände** darauf. Ein neueres Ubuntu-Image oder
ein geändertes cloud-init-Skript bauen die bestehende VM bewusst **nicht** neu.

## 4. Ports 80 und 443: schon offen

Bei Oracle blockieren **zwei** Firewalls, beide erledigt der Stack:

- **Security List** (Oracle-Konsole): der Stack legt die Regeln für 22, 80 und 443 an.
- **iptables in der VM**: Oracles Ubuntu-Image blockt alles außer SSH. cloud-init fügt beim ersten
  Start `ACCEPT`-Regeln für 80/443 vor der `REJECT`-Regel ein und speichert sie dauerhaft.

Prüfen kannst du das nach Schritt 5 mit `sudo iptables -L INPUT --line-numbers`: die
`ACCEPT`-Zeilen für `dpt:http`/`dpt:https` müssen über
`REJECT … reject-with icmp-host-prohibited` stehen.

## 5. Erster Login: auf cloud-init warten

cloud-init braucht nach dem Start der VM noch etwa 5 Minuten (Updates, Docker). Verbinden und warten,
bis es fertig ist:

```sh
$ ssh -i ~/.ssh/oracle_botu ubuntu@<IP>
ubuntu$ cloud-init status --wait          # wartet bis "status: done"
ubuntu$ exit
$ ssh -i ~/.ssh/oracle_botu ubuntu@<IP>   # neu einloggen, damit die docker-Gruppe greift
ubuntu$ docker run --rm hello-world       # Test
```

Meldet `cloud-init status` `error`, zeigt `sudo tail -50 /var/log/cloud-init-output.log` den
Grund. Die Schritte lassen sich dann von Hand nachholen:

```sh
ubuntu$ sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 80 -j ACCEPT
ubuntu$ sudo iptables -I INPUT 6 -m state --state NEW -p tcp --dport 443 -j ACCEPT
ubuntu$ sudo netfilter-persistent save
ubuntu$ curl -fsSL https://get.docker.com | sudo sh
ubuntu$ sudo usermod -aG docker ubuntu
```

Sicherheitsupdates spielt Ubuntu danach über `unattended-upgrades` automatisch ein. Liegt
`/var/run/reboot-required` vor (neuer Kernel): `sudo reboot`, dann neu verbinden.

## 6. Kostenlose Adresse bei DuckDNS

1. Auf <https://www.duckdns.org> anmelden (z. B. mit GitHub oder Google).
2. Eine Subdomain anlegen, z. B. `botu-beta`. Das ergibt `botu-beta.duckdns.org`.
3. Bei *current ip* die `<IP>` der VM eintragen und *update ip* klicken.

Prüfen (auf deinem PC): `nslookup botu-beta.duckdns.org` muss `<IP>` liefern.

Die öffentliche IP einer Oracle-Instanz bleibt gleich, solange die Instanz existiert. Neustarts
sind kein Problem. Nur wenn du die Instanz löschst und neu anlegst (z. B. *Destroy* + *Apply* des
Stacks), musst du die IP bei DuckDNS aktualisieren.

## 7. Spiel holen und konfigurieren

```sh
ubuntu$ git clone https://github.com/Kglrnd/BattleOfTheUniverse.git
ubuntu$ cd BattleOfTheUniverse
ubuntu$ git checkout v0.1.0-beta.3
ubuntu$ cp .env.example .env
ubuntu$ chmod 600 .env
ubuntu$ openssl rand -base64 24     # Datenbank-Passwort erzeugen
ubuntu$ nano .env
```

In der `.env` anpassen:

| Variable | Wert |
|---|---|
| `DB_PASSWORD` | das generierte Passwort |
| `GAME_PUBLIC_URL` | `https://botu-beta.duckdns.org` |
| `CORS_ALLOWED_ORIGINS` | `https://botu-beta.duckdns.org` |
| `GAME_SPEED`, `GAME_UNIVERSE_GALAXIES`, `GAME_BOOTSTRAP_REGISTRATION_CLOSED` | so lassen (1000 / 2 / true) |
| `GAME_BOOTSTRAP_ACCOUNTS_0_EMAIL` | E-Mail für **Bloody** (Admin) |
| `GAME_BOOTSTRAP_ACCOUNTS_1_EMAIL` | E-Mail für **deadlysilence** |

Die E-Mail-Adressen werden nirgends angeschrieben, sie müssen nur gültig aussehen und
unterschiedlich sein. Passwörter stehen **nicht** in der `.env`: Jedes Konto bekommt beim ersten
Start einen **Einladungslink** (einmal benutzbar, 24 Stunden gültig), über den sein Besitzer das
Passwort selbst festlegt (mindestens 10 Zeichen).

## 8. Starten

```sh
ubuntu$ docker compose up -d --build        # erster Build: ~5-10 Minuten
ubuntu$ docker compose ps                   # alle drei Dienste "healthy"/"running"?
ubuntu$ docker compose logs backend | grep -E "AccountBootstrap|Started|ERROR"
```

Erwartet:

```
... AccountBootstrap : Self-registration closed (game.bootstrap.registration-closed)
... AccountBootstrap : Created bootstrap account 'Bloody' (ADMIN)
... AccountBootstrap : Created bootstrap account 'deadlysilence' (PLAYER)
... AccountBootstrap : Invite link for 'Bloody' (valid until …): https://botu-beta.duckdns.org/invite/…
```

Die Einladungslinks holst du so aus dem Log: `docker compose logs backend | grep "Invite link"`.
Bloodys Link öffnest du selbst (nach Schritt 9). Ist er abgelaufen, setze in der `.env`
`GAME_BOOTSTRAP_INVITE_ON_STARTUP=Bloody`, starte mit `docker compose up -d` neu, nimm den neuen
Link aus dem Log und entferne die Zeile wieder.

Lokaler Test auf der VM: `curl -s http://127.0.0.1:8081/api/version` liefert
`{"version":"0.1.0-beta.3",…}`.

Die Container starten nach einem Neustart der VM von selbst wieder (`restart: unless-stopped`).

## 9. HTTPS mit Caddy

Caddy aus dem offiziellen Paket-Repository installieren:

```sh
ubuntu$ sudo apt install -y debian-keyring debian-archive-keyring apt-transport-https curl
ubuntu$ curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | sudo gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
ubuntu$ curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | sudo tee /etc/apt/sources.list.d/caddy-stable.list
ubuntu$ sudo apt update && sudo apt install -y caddy
```

Konfiguration aus der Vorlage übernehmen und die Domain ersetzen:

```sh
ubuntu$ sudo cp deploy/Caddyfile.example /etc/caddy/Caddyfile
ubuntu$ sudo sed -i 's/beta.example.org/botu-beta.duckdns.org/' /etc/caddy/Caddyfile
ubuntu$ sudo systemctl reload caddy
ubuntu$ sudo journalctl -u caddy --since "2 min ago" | grep -i -E "certificate obtained|error"
```

Der `basic_auth`-Block in der Vorlage kann auskommentiert bleiben, weil die Registrierung
geschlossen ist und nur die zwei Konten existieren.

Jetzt Bloodys Einladungslink aus Schritt 8 im Browser öffnen, Passwort festlegen – fertig. 🎉

## 10. Tägliches Backup

```sh
ubuntu$ chmod +x ~/BattleOfTheUniverse/deploy/backup.sh
ubuntu$ ~/BattleOfTheUniverse/deploy/backup.sh          # einmal manuell testen
ubuntu$ ls -lh ~/backups
ubuntu$ crontab -e
```

In der crontab diese Zeile ergänzen (jede Nacht um 3:15 Uhr, 14 Tage aufbewahren):

```
15 3 * * * /home/ubuntu/BattleOfTheUniverse/deploy/backup.sh >> /home/ubuntu/backups/backup.log 2>&1
```

Das Backup liegt auf derselben VM. Gegen einen Ausfall der VM selbst hilft das nicht. Für eine
Beta reicht es meist, ab und zu eine Kopie auf den eigenen PC zu holen:

```sh
$ scp -i ~/.ssh/oracle_botu "ubuntu@<IP>:backups/botu-*.sql.gz" ~/botu-backups/
```

Wie man ein Backup zurückspielt, steht oben in `deploy/backup.sh`.

## 11. Tester einladen

Schick deadlysilence:

- die Adresse `https://botu-beta.duckdns.org`
- seinen **Einladungslink** (über einen privaten Kanal). Den aus dem Log oder, falls der abgelaufen
  ist, einen neuen: als Bloody unter *Admin → Benutzer → Einladungslink*. Darüber setzt
  deadlysilence sein Passwort selbst, danach gilt der Link nicht mehr.
- den Hinweis auf die **gelbe Sprechblase unten rechts**: darüber gehen Fehler und Ideen direkt an
  Bloody, die Antwort kommt als Nachricht im Spiel

## 12. Neue Version einspielen

Für jede neue Beta (z. B. `v0.1.0-beta.3`):

```sh
ubuntu$ cd ~/BattleOfTheUniverse
ubuntu$ ./deploy/backup.sh                      # vorher sichern
ubuntu$ git fetch --tags
ubuntu$ git checkout v0.1.0-beta.3
ubuntu$ diff .env.example .env                  # neue Einstellungen in .env.example?
ubuntu$ docker compose up -d --build
ubuntu$ docker image prune -f                   # alte Images aufräumen
```

Datenbankänderungen spielt Liquibase beim Start automatisch ein. Spielstände bleiben erhalten.

## Fehlerbehebung

| Problem | Ursache / Lösung |
|---|---|
| Stack-Job schlägt fehl: „Out of capacity“ | Andere Availability Domain, siehe Schritt 3. |
| Seite lädt nicht, Timeout | Ports nicht offen. **Beide** Stellen aus Schritt 4 prüfen (cloud-init fertig? Schritt 5). Test vom PC: `curl -I http://botu-beta.duckdns.org` sollte eine Antwort von Caddy liefern. |
| Caddy bekommt kein Zertifikat | DNS zeigt nicht auf die VM (`nslookup`), oder Port 80 ist zu (Let's Encrypt prüft über Port 80). |
| `502 Bad Gateway` | Die Container laufen nicht oder starten noch. `docker compose ps` und `docker compose logs backend --tail 100` ansehen. |
| Einladungslink „ungültig oder abgelaufen“ | Links gelten 24 h und nur einmal. Neuen erzeugen: Admin → Benutzer → Einladungslink (für Bloody selbst: `GAME_BOOTSTRAP_INVITE_ON_STARTUP`, siehe Schritt 8). |
| Login: „Zu viele fehlgeschlagene Versuche“ | Nach 5 Fehlversuchen ist der Name 15 Minuten gesperrt. Abwarten oder `docker compose restart backend`. |
| VM ist plötzlich gestoppt/weg | Oracle hat eine unausgelastete Always-Free-VM zurückgefordert. Abhilfe: Konto auf Pay As You Go umstellen (Schritt 1). Mit Backup auf dem PC lässt sich alles schnell neu aufsetzen. |
| Speicher voll | `docker system df`, dann `docker image prune -a -f`. Backups in `~/backups` werden nach 14 Tagen automatisch gelöscht. |

Nützliche Befehle:

```sh
ubuntu$ docker compose logs -f backend          # Live-Log (Strg+C beendet)
ubuntu$ docker compose restart backend
ubuntu$ docker compose down                     # alles stoppen (Daten bleiben in den Volumes)
```

> **Achtung:** `docker compose down -v` löscht auch die Volumes, also **alle Spielstände**. Nur
> benutzen, wenn du die Beta wirklich komplett zurücksetzen willst.
