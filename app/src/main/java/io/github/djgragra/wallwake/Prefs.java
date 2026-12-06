package io.github.djgragra.wallwake;

import android.content.Context;
import android.content.SharedPreferences;

/** Impostazioni salvate sul tablet. */
final class Prefs {
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("wallwake", Context.MODE_PRIVATE);
    }

    String haUrl() {
        return sp.getString("haUrl", "");
    }

    /** ID del webhook: generato al primo uso (lo si copia in Home Assistant) */
    String webhookId() {
        String v = sp.getString("webhookId", "");
        if (v.isEmpty()) {
            v = "wallwake-" + random(20);
            sp.edit().putString("webhookId", v).apply();
        }
        return v;
    }

    /** chiave dei comandi: generata al primo uso */
    String key() {
        String v = sp.getString("key", "");
        if (v.isEmpty()) {
            v = random(24);
            sp.edit().putString("key", v).apply();
        }
        return v;
    }

    private static String random(int n) {
        final String abc = "abcdefghijkmnpqrstuvwxyz23456789";
        final java.security.SecureRandom r = new java.security.SecureRandom();
        final StringBuilder b = new StringBuilder();
        for (int i = 0; i < n; i++) {
            b.append(abc.charAt(r.nextInt(abc.length())));
        }
        return b.toString();
    }

    int port() {
        return sp.getInt("port", 8765);
    }

    int sensitivity() {
        return sp.getInt("sens", 50);
    }

    void setSensitivity(int v) {
        sp.edit().putInt("sens", v).apply();
    }

    /** soglia di cella minima con poca luce (1..10) */
    int sogliaBuio() {
        return sp.getInt("sogliaBuio", MotionDetector.SOGLIA_BUIO);
    }

    void setSogliaBuio(int v) {
        sp.edit().putInt("sogliaBuio", v).apply();
    }

    /** compensazione dell'esposizione della camera, in passi (0 = nessuna) */
    int esposizione() {
        return sp.getInt("esposizione", 0);
    }

    void setEsposizione(int v) {
        sp.edit().putInt("esposizione", v).apply();
    }

    /** intervallo di fotogrammi al secondo "min-max", oppure "auto" */
    String fps() {
        return sp.getString("fps", "auto");
    }

    void setFps(String v) {
        sp.edit().putString("fps", v).apply();
    }

    int wakeSec() {
        return sp.getInt("wakeSec", 60);
    }

    int cooldownSec() {
        return sp.getInt("cooldownSec", 5);
    }

    /** all'avvio del tablet: avvia il servizio e lancia l'app HA */
    boolean bootStart() {
        return sp.getBoolean("bootStart", true);
    }

    boolean motionEnabled() {
        return sp.getBoolean("motion", true);
    }

    /** true = camera accesa anche a schermo acceso (di default si ferma: non serve e pesa sul tablet) */
    boolean cameraAlways() {
        return sp.getBoolean("always", false);
    }

    /** dopo una sveglia (movimento o comando dell'HA) porta davanti l'app HA, se no resta il desktop di Android */
    boolean launchOnWake() {
        return sp.getBoolean("launchOnWake", true);
    }

    /** cosa mostrare dopo una sveglia/avvio: "dashboard" (WebView di WallWake) o "companion" (app HA Companion) */
    String viewer() {
        return sp.getString("viewer", "dashboard");
    }

    void setViewer(String v) {
        sp.edit().putString("viewer", v).apply();
    }

    /** percorso (es. /lovelace/0, /dashboard-tablet/home) oppure URL completo della dashboard; vuoto = pagina iniziale di HA */
    String dashboardPath() {
        return sp.getString("dashboardPath", "");
    }

    String viewerUrl() {
        final String p = dashboardPath().trim();
        if (p.startsWith("http://") || p.startsWith("https://")) {
            return p;
        }
        if (p.isEmpty()) {
            return haUrl();
        }
        return haUrl() + (p.startsWith("/") ? p : "/" + p);
    }

    /** modalita' kiosk (serve il device owner) */
    boolean kioskMode() {
        return sp.getBoolean("kioskMode", false);
    }

    void setKioskMode(boolean v) {
        sp.edit().putBoolean("kioskMode", v).apply();
    }

    /** il servizio deve girare (impostato da "Salva e avvia", tolto da "Ferma") */
    boolean serviceWanted() {
        return sp.getBoolean("wanted", false);
    }

    void setServiceWanted(boolean v) {
        sp.edit().putBoolean("wanted", v).apply();
    }

    void setMotionEnabled(boolean v) {
        sp.edit().putBoolean("motion", v).apply();
    }

    /** controlla dopo ogni accensione che la dashboard disegni e, se e' ferma, la sblocca */
    boolean autoSblocco() {
        return sp.getBoolean("autoSblocco", true);
    }

    void setAutoSblocco(boolean v) {
        sp.edit().putBoolean("autoSblocco", v).apply();
    }

    /** contatori veri (le prove non contano), conservati tra un riavvio e l'altro */
    int blocchi() {
        return sp.getInt("blocchi", 0);
    }

    int sblocchi() {
        return sp.getInt("sblocchi", 0);
    }

    String ultimoSblocco() {
        return sp.getString("ultimoSblocco", "-");
    }

    void contaBlocco() {
        sp.edit().putInt("blocchi", blocchi() + 1).apply();
    }

    void registraSblocco(String esito, boolean riuscito) {
        sp.edit().putInt("sblocchi", sblocchi() + (riuscito ? 1 : 0)).putString("ultimoSblocco", esito).apply();
    }

    void save(String url, String hook, String key, int port, int sens, int wakeSec, int cooldownSec,
              boolean bootStart, boolean motion, boolean always, boolean launchOnWake, String viewer, String dashboardPath) {
        sp.edit()
                .putString("haUrl", url)
                .putString("webhookId", hook)
                .putString("key", key)
                .putInt("port", port)
                .putInt("sens", sens)
                .putInt("wakeSec", wakeSec)
                .putInt("cooldownSec", cooldownSec)
                .putBoolean("bootStart", bootStart)
                .putBoolean("motion", motion)
                .putBoolean("always", always)
                .putBoolean("launchOnWake", launchOnWake)
                .putString("viewer", viewer)
                .putString("dashboardPath", dashboardPath)
                .apply();
    }
}
