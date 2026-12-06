package io.github.djgragra.wallwake;

/** Stato condiviso tra servizio e schermata (stesso processo). */
final class Status {
    static volatile boolean running;
    static volatile String camera = "spenta";
    static volatile float lastScore;
    /** punteggio piu' alto dall'ultimo azzeramento (/status?azzera=1) */
    static volatile float scoreMax;
    /** cosa vede la camera: luminanza media, disturbo e soglia di cella dell'ultimo confronto */
    static volatile float luce;
    static volatile float rumore;
    static volatile float sogliaCella;
    /** impostazioni della camera in uso e quelle che offre */
    static volatile String fps = "-";
    static volatile String fpsDisponibili = "-";
    static volatile int esposizione;
    static volatile String esposizioneLimiti = "-";
    static volatile long lastMotion;
    static volatile long frames;
    /** SystemClock.elapsedRealtime() dell'ultimo fotogramma ricevuto */
    static volatile long lastFrameAt;
    static volatile String lastWebhook = "-";
    static volatile String serverInfo = "-";
    /** dashboard nella WebView: caricamenti completi della pagina (ogni ricarica = schermata di attesa) e ultimo stato */
    static volatile int pageLoads;
    static volatile String page = "mai aperta";
    /** ultima misura del disegno (fotogrammi in 3 s, -1 = non misurato) e quando */
    static volatile int disegno = -1;
    static volatile long disegnoAt;
    /** sblocco in corso o ultimo eseguito da questo avvio (comprese le prove) */
    static volatile String sblocco = "-";

    private Status() {
    }
}
