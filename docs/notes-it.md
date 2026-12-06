# WallWake: note tecniche (italiano)

> Le chiamate HTTP e i campi di `/status` sono stati rinominati in inglese: vedi [api.md](api.md), che e' la documentazione aggiornata.

Dettagli di funzionamento, comandi HTTP e procedura di sblocco. Per l'installazione vedi il README.

## Cosa fa
- **Servizio in primo piano** (notifica "WallWake attiva"): camera frontale a circa 320x240 e 5-15 fps,
  analisi ogni 400 ms (`MotionDetector`: differenza di fotogrammi su griglia 32x24, variazione globale di
  luminosita' tolta con la mediana, due analisi consecutive sopra soglia = movimento).
- **Poca luce (0.10)**: sotto 70 di luminanza media la differenza minima per cella scende da 10 fino a
  `soglia_buio` (3), in proporzione al disturbo misurato; la camera sceglie l'intervallo di fotogrammi con
  il minimo piu' basso tra quelli fino a 15. Al buio completo non vede.
- **Movimento** -> sveglia lo schermo (`FULL_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP`) per N secondi e fa `POST`
  a `<URL HA>/api/webhook/<id>` con `{"event":"motion","score":0.13}` (in HA: `binary_sensor.tablet_movimento`).
- **Server HTTP** sul tablet (porta 8765, serve la chiave `?key=`): `/ping`, `/status`, `/screen_on?sec=60`,
  `/screen_off` (serve "amministratore del dispositivo"), `/motion?enabled=0|1`, `/launch_ha`
  (comandi dello sblocco del disegno più sotto).
- **All'avvio del tablet**: riavvia il servizio e, se l'opzione e' attiva, porta davanti la dashboard dopo 20 s.
- **Dashboard (0.7)**: WebView a schermo intero con la dashboard scelta, o in alternativa l'app Companion (impostazione "Cosa mostrare"). Resta viva con lo schermo spento; si ricarica da sola solo se la WebView muore o la pagina non si carica. `/viewer?mode=dashboard|companion` cambia vista da remoto, `/reload` la ricarica, `/status` dice `viewer`, `page`, `page_loads`.

## Taratura della camera (0.10)
Senza reinstallare: `/tune?sens=1..100&dark_threshold=1..10&exposure=N&fps=min-max|auto` (solo i
parametri indicati; `soglia_buio=10` = come la 0.9). `/status` dice `luce` (0-255), `rumore`, `soglia_cella`,
`last_score`, `score_max` (azzerabile con `?azzera=1`), `soglia`, `sensibilita`, `fps`, `fps_disponibili`,
`esposizione`, `esposizione_limiti`, `schermo`, `camera_sempre`. La sensibilita' cambiata da remoto va
riletta riaprendo l'app: "Salva e avvia" salva il valore del cursore.

## Sblocco del disegno (0.9)
Sul tablet (Android 9) la dashboard può restare ferma sull'ultima immagine anche se la pagina è viva
(timer e collegamento all'HA funzionano) e ricaricarla non basta. `GuardiaDisegno`, circa 8 s dopo ogni
accensione dello schermo, conta i fotogrammi della pagina (`requestAnimationFrame`, 3 s; fermo: 1-2,
sano: oltre 100). Se per due volte sono meno di 10 prova in ordine, ricontrollando ogni volta:
1. copre la dashboard per 1,5 s (`RipristinoActivity`) per ricreare la superficie, senza ricaricare;
2. chiude e riapre la schermata con una WebView nuova (ricarica la pagina);
3. passa all'app Companion per 25 s e torna (rimedio verificato a mano il 29/11).

Comandi (con la chiave): `/draw` misura subito (esito in `/status`), `/draw?threshold=100000` finge il
blocco e prova la sequenza, `/unfreeze?level=1|2|3` esegue un solo passo (senza livello: la sequenza),
`/auto_unfreeze?enabled=0|1`. In `/status`: `disegno` (fotogrammi, -1 = non misurato), `disegno_ms_ago`,
`blocchi` e `sblocchi` (veri, conservati tra i riavvii), `sblocco` (ultimo da questo avvio, prove
comprese), `ultimo_sblocco`.

## Lato HA
Vedi `homeassistant/wallwake.yaml`: webhook -> `binary_sensor.tablet_motion`, comandi `rest_command.wallwake_*`,
ricarica della dashboard dopo l'avvio dell'HA.
`rest_command` si ricarica da Strumenti per sviluppatori (servizio `rest_command.reload`).

## Compilare
Serve Android Studio (SDK 34 + JDK 17). Dal Mac:

```bash
cd tablet-wallwake
./gradlew assembleDebug
# APK: app/build/outputs/apk/debug/app-debug.apk
tools/prova.sh   # prova la logica di rilevamento su fotogrammi sintetici (solo Java)
```

Target SDK 28 (Android 9, il tablet): niente restrizioni piu' recenti sull'avvio di attivita' dal background.

## Installare e impostare
1. Copiare l'APK sul tablet (`adb install -r app-debug.apk`, oppure scaricarlo dal browser del tablet
   consentendo "origini sconosciute").
2. Aprire WallWake: concedere il permesso camera, compilare URL dell'HA, ID del webhook e chiave
   (gli stessi valori scritti nel pacchetto HA), "Salva e avvia".
3. "Escludi dal risparmio batteria" e "Attiva amministratore" (serve per spegnere lo schermo da HA).
4. Prova: muoversi davanti al tablet; "Prova sveglia tra 10 secondi" con lo schermo spento.

## Limiti noti
- Su Android 9 la camera in background funziona solo con il servizio in primo piano (c'e' la notifica).
- Spegnere lo schermo senza "amministratore" non e' possibile: resta il timeout di Android.
- Nessuna immagine viene salvata o inviata: l'analisi e' locale, si usa solo la luminanza.
