# WallWake

[English](README.md) · **Italiano**

**Trasforma un vecchio tablet Android in un pannello da parete per Home Assistant che si accende quando passi.**

WallWake è una piccola app Android normale (niente root, niente ROM modificata, Android 8.0+). Fa quello che
serve a un tablet da parete e che i vecchi tablet lenti di solito sbagliano:

- **Sveglia lo schermo al movimento** con la fotocamera frontale. L'analisi avviene sul dispositivo: nessuna
  immagine viene salvata o inviata, si calcola solo la differenza di luminosità.
- **Mostra la dashboard a schermo intero** in una WebView propria e la tiene viva a schermo spento, così al
  risveglio la pagina non si ricarica.
- **Ripara una dashboard bloccata.** Su alcune vecchie WebView la pagina continua a girare ma smette di
  disegnare: WallWake se ne accorge (conta i fotogrammi dopo ogni risveglio) e la sblocca da sola.
- **Avvisa Home Assistant** (webhook di movimento) e **ne riceve comandi** (schermo acceso/spento, ricarica,
  stato) con un piccolo server HTTP sul tablet.
- **Parte da solo** all'accensione del tablet.

Costruita e provata su un tablet Yotopt con Android 9. Non è un clone di Fully Kiosk e non sostituisce Android:
è un solo APK.

> Stato: iniziale. Provata finora su un solo tablet. Le segnalazioni da altri dispositivi sono benvenute
> (apri una issue).

## Schermate

<p>
<img src="docs/screenshots/01-welcome.png" width="48%"> <img src="docs/screenshots/02-connect.png" width="48%">
<img src="docs/screenshots/03-setup.png" width="48%"> <img src="docs/screenshots/04-motion.png" width="48%">
</p>

L'app segue la lingua del sistema (le schermate sopra sono in inglese).

## Guida rapida (5 passi)

Guida completa con risoluzione dei problemi: [`docs/quickstart.it.md`](docs/quickstart.it.md).

1. Installa l'APK dalla pagina [Releases](../../releases) sul tablet e apri WallWake (concedi la fotocamera).
2. Scrivi l'indirizzo di Home Assistant (es. `http://homeassistant.local:8123`). ID del webhook e chiave dei
   comandi vengono generati da soli.
3. Tocca **Copia il YAML per Home Assistant**, incollalo in `packages/wallwake.yaml` in Home Assistant e riavvia.
4. Crea in HA una dashboard per il tablet ([`homeassistant/example-dashboard.yaml`](homeassistant/example-dashboard.yaml)
   è un punto di partenza) e metti il suo percorso in WallWake.
5. Tocca **Salva e avvia**, poi **Apri la dashboard** e accedi una volta.

## Lato Home Assistant

Nell'app, **Configurazione di Home Assistant > Copia il YAML** genera il file con la tua chiave e il tuo
webhook; incollalo come `packages/wallwake.yaml` e riavvia. Ottieni `binary_sensor.tablet_motion` e
`rest_command.wallwake_screen_on|screen_off|reload|status`.

## Bloccare il tablet (facoltativo)

[`docs/kiosk-mode.it.md`](docs/kiosk-mode.it.md) spiega come rendere WallWake device owner per tenere il tablet
bloccato sulla dashboard (reversibile) e come disattivare il superfluo su un Android vecchio.

## Tarare la fotocamera da remoto

`/tune?sens=1..100&dark_threshold=1..10&exposure=N&fps=min-max|auto` cambia il rilevamento senza reinstallare;
`/status` mostra luce, rumore, punteggio ultimo e massimo. Tutti i comandi in [`docs/api.md`](docs/api.md)
(inglese), funzionamento in [`docs/notes-it.md`](docs/notes-it.md).

## Sicurezza

- Il server dei comandi ascolta sulla tua LAN in HTTP semplice ed è protetto da una chiave condivisa. Non
  esporlo su internet.
- Nessuna immagine esce dal dispositivo.

## Compilare

Android Studio (SDK 34, JDK 17), poi `./gradlew assembleDebug`. La distribuzione è via APK, non Google Play
(target SDK 28 voluto, per evitare le restrizioni sull'avvio di attività in background).

## Sostieni il progetto

WallWake è gratuita. Se ti salva un tablet puoi contribuire su [ko-fi.com/onairgarage](https://ko-fi.com/onairgarage).

## Licenza

MIT, vedi [LICENSE](LICENSE).
