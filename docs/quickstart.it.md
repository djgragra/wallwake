# Da un tablet vuoto a un pannello da parete: 5 passi

[English](quickstart.md)

Servono: Home Assistant, un tablet Android (8.0 o successivo) sulla stessa rete e circa 15 minuti.

## 1. Crea un utente e una dashboard in Home Assistant

- **Impostazioni > Persone > Utenti > Aggiungi utente**: crea un utente `Pannello` (non amministratore).
  Il tablet resterà collegato con questo utente, quindi non potrà modificare la tua configurazione.
- **Impostazioni > Dashboard > Aggiungi dashboard > Nuova dashboard da zero**, chiamala `Tablet`.
  Come punto di partenza usa [`homeassistant/example-dashboard.yaml`](../homeassistant/example-dashboard.yaml):
  apri la dashboard, menu a tre puntini > Modifica dashboard > menu a tre puntini > Editor di configurazione
  grezzo, incolla il contenuto e cambia gli id delle entità con i tuoi. Annota l'indirizzo della dashboard,
  per esempio `/dashboard-tablet/home`.

## 2. Installa WallWake sul tablet

Scarica l'APK dall'[ultima release](https://github.com/djgragra/wallwake/releases/latest) con il browser del
tablet, aprilo e consenti l'installazione da quella fonte. Oppure da un computer con il debug USB attivo:
`adb install -r wallwake-<versione>.apk`.

## 3. Collega l'app a Home Assistant

Apri WallWake e concedi il permesso della fotocamera (serve solo a rilevare il movimento: nessuna immagine
viene salvata o inviata).

1. Scrivi l'indirizzo di Home Assistant (`http://homeassistant.local:8123`, oppure il suo IP).
2. In **Dashboard** scrivi il percorso del passo 1 (`/dashboard-tablet/home`).
3. Tocca **Prova la connessione a Home Assistant**.
4. Tocca **Apri la dashboard** e accedi come `Pannello` dentro la pagina. L'accesso viene ricordato.

## 4. Aggiungi la parte lato Home Assistant (sensore di movimento e comandi)

In WallWake: **Configurazione di Home Assistant > Copia il YAML per Home Assistant**. In Home Assistant crea il
file `packages/wallwake.yaml` (se non hai la cartella `packages`, aggiungi
`homeassistant: packages: !include_dir_named packages` in `configuration.yaml`) e incolla. Controlla la
configurazione e riavvia. Poi nell'app tocca **Invia un movimento di prova**: `binary_sensor.tablet_motion`
deve accendersi per 30 secondi.

Ora hai un sensore di movimento e le azioni `rest_command.wallwake_screen_on`, `wallwake_screen_off`,
`wallwake_reload` da usare nelle automazioni.

## 5. Finisci sul tablet

- Tocca **Salva e avvia**, poi in **Strumenti**: **Escludi dal risparmio batteria** e **Attiva
  amministratore** (serve solo a spegnere lo schermo da Home Assistant).
- Spegni lo schermo e agita la mano davanti al tablet: deve svegliarsi sulla dashboard.
- Facoltativo: la [modalità kiosk](kiosk-mode.it.md) blocca il tablet sulla dashboard e la riapre dopo un riavvio.

## Consigli per un display da parete pulito

- Nel profilo Home Assistant dell'utente `Pannello` imposta **Barra laterale > Nascondi sempre la barra
  laterale**. L'impostazione vale per singolo browser: falla una volta dentro la WebView di WallWake.
- Dai al tablet un IP fisso nel router, tienilo in carica e abbassa la luminosità.
- Non esporre su internet la porta dei comandi (8765).

## Se qualcosa non va

| Problema | Cosa controllare |
|---|---|
| La dashboard resta bianca | Indirizzo o percorso sbagliati (usa **Prova la connessione**); `http` o `https`; il tablet è sulla stessa rete |
| Dopo il login vedi "Error while loading page profile" | Normale per un utente non amministratore: tocca **Ferma** e poi **Salva e avvia** e **Apri la dashboard** (oppure `/reload` dai comandi) |
| Non si sveglia al movimento | Permesso fotocamera; **Escludi dal risparmio batteria**; la scheda Stato dice che il servizio è attivo; aumenta la sensibilità |
| Il movimento si vede nell'app ma non in Home Assistant | `packages/wallwake.yaml` caricato dopo un riavvio; esegui **Invia un movimento di prova** e guarda `binary_sensor.tablet_motion` |
| Lo schermo non si spegne | **Attiva amministratore** in Strumenti |
| Dopo un riavvio non parte niente | Tocca **Salva e avvia** una volta; usa la modalità kiosk così Android apre WallWake da solo |
| Il Wi-Fi non si ricollega dopo un riavvio | Controlla il router; in Wi-Fi > Avanzate imposta "Mantieni il Wi-Fi attivo in stop" su Sempre |
