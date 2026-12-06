# Modalità kiosk e alleggerimento di un tablet vecchio

[English](kiosk-mode.md)

Due passi facoltativi che fanno comportare un tablet lento come un pannello dedicato. Entrambi sono
**reversibili**, richiedono una volta un computer con `adb` e nessuno dei due sostituisce Android.

> **Provato su un tablet** (Yotopt K107, Android 9, MediaTek): `set-device-owner`, blocco, persistenza dopo il
> riavvio (WallWake parte all'avvio come app Home), pulsante Riavvia e rilascio del device owner hanno
> funzionato. Su altri dispositivi non è verificato: alcune ROM dei produttori rifiutano `set-device-owner`.
> Leggi prima "Annullare" e segnalaci com'è andata sul tuo tablet.

## 1. Modalità kiosk (device owner)

Quando WallWake è **device owner**:

- blocca il tablet su WallWake: niente Home, Recenti, tendina delle notifiche, schermata di blocco;
- sopravvive ai riavvii (WallWake parte all'avvio e si blocca di nuovo quando mostra la dashboard);
- nessuno può uscire dalla dashboard per sbaglio.

### Prerequisiti

- Debug USB attivo (Impostazioni > Opzioni sviluppatore), tablet collegato a un computer con `adb`.
- **Nessun account sul tablet.** Android rifiuta `set-device-owner` se esiste un account Google (o altro).
  Rimuovili in Impostazioni > Account; potrai riaggiungerli dopo. L'app Home Assistant Companion non
  richiede un account.
- Nessun utente secondario (Impostazioni > Utenti).

### Passi

1. Installa WallWake e aprilo una volta (così l'app esiste e ha il permesso della fotocamera).
2. Sul computer:

   ```bash
   adb shell dpm set-device-owner io.github.djgragra.wallwake/.AdminReceiver
   ```

   Risposta attesa: `Success: Device owner set to package ...`.
3. Apri WallWake > **Modalità kiosk** > spunta la casella > **Applica modalità kiosk**.
4. Mostra la dashboard (o riavvia): il tablet ora è bloccato su WallWake.

### Tornare alle impostazioni

Tocca **5 volte entro 3 secondi l'angolo in alto a sinistra** della dashboard. Le impostazioni si aprono sopra
la dashboard. Togli la spunta e premi Applica per sbloccare.

### Annullare

- Nell'app: **Rilascia device owner (annulla tutto)**. Barra di stato, schermata di blocco e blocco tornano
  normali e WallWake smette di essere device owner. Fallo **prima di disinstallare** l'app.
- Se l'app non si apre più: un ripristino di fabbrica rimuove sempre il device owner.
- Se `set-device-owner` dà "already some accounts", rimuovi gli account e riprova; con "not allowed ... users",
  elimina gli utenti extra.
- Per aggiornare con una build firmata diversamente (per esempio da debug a release) serve disinstallare:
  rilascia prima il device owner, e dopo l'installazione riassegnalo e reinserisci le impostazioni.

## 2. Alleggerire Android

Un tablet vecchio è spesso lento per le app preinstallate e i servizi in background. Disattivarli libera RAM e
CPU. Non si cancella nulla; ogni passo si annulla.

```bash
adb shell pm list packages -3        # app installate da te
adb shell pm list packages -s        # app di sistema (il superfluo del produttore è qui)

adb shell pm disable-user --user 0 <pacchetto>   # spegne un'app
adb shell pm enable <pacchetto>                   # la riaccende
```

**Non disattivare mai**: il launcher, `com.android.systemui`, Impostazioni, la tastiera, l'installer dei
pacchetti, i servizi Google Play (`com.google.android.gms`) se usi l'app Companion e **il provider della
WebView**: WallWake ne ha bisogno. Su molti tablet è `com.google.android.webview`, su altri (Android 9 con un
Chrome recente) è **Chrome stesso**. Controlla quale prima di disattivare qualcosa:

```bash
adb shell dumpsys webviewupdate | grep -i "current webview package"
```

Nel dubbio lascia stare. Buoni candidati: browser, musica, video, galleria, email, "app store" e aggiornatori
del produttore. Disattivane uno alla volta e verifica che il tablet si comporti bene.

Accelerazioni a costo zero (anche queste reversibili; rimetti `1` o `1.0`):

```bash
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
```

Misurato su un tablet Android 9 da 4 GB: disattivando circa 30 app preinstallate (app Google come Ricerca,
Messaggi, YouTube e Maps, il Play Store, l'updater e gli strumenti di test del produttore) la RAM disponibile è
passata da 1,6 GB a 2,1 GB. La CPU era già quasi a riposo: non aspettarti miracoli, la lentezza di un tablet
vecchio dipende soprattutto dal motore del browser, non da Android.

Inoltre: IP fisso, luminosità bassa, tablet in carica e, in Impostazioni > Wi-Fi > Avanzate, "Mantieni il
Wi-Fi attivo in stop" su Sempre.

## Perché non un sistema operativo a parte

Un OS separato richiede un bootloader sbloccato e driver specifici del dispositivo (GPU, Wi-Fi, fotocamera),
quindi va portato modello per modello. Questi due passi danno gran parte del beneficio su qualsiasi tablet con
il firmware originale.
