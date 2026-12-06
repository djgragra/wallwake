package io.github.djgragra.wallwake;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.function.IntConsumer;

/**
 * Mostra la dashboard (la dashboard scelta nelle impostazioni) in una WebView propria, a tutto schermo.
 * Non si chiude mai (back = manda in secondo piano): con lo schermo spento resta viva e alla sveglia
 * non ricarica nulla. Se la WebView muore o la pagina non si carica, ricarica da sola.
 */
public class DashboardActivity extends Activity {
    static volatile DashboardActivity instance;

    private final Handler main = new Handler(Looper.getMainLooper());
    private WebView web;
    private String loadedUrl = "";
    private final Runnable retry = this::loadPage;
    /** true tra onResume e onPause */
    volatile boolean davanti;
    /** SystemClock.elapsedRealtime() di fine caricamento della pagina, 0 mentre carica */
    private long prontaDa;

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        instance = this;
        // si accende sopra la schermata di blocco e riaccende lo schermo quando viene portata davanti
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.parseColor("#0e1013")));
        makeWebView();
        // aperta come Home dopo un riavvio: assicura che il servizio (camera, comandi) giri
        final Prefs boot = new Prefs(this);
        if ((boot.serviceWanted() || boot.kioskMode()) && !Status.running) {
            startForegroundService(new Intent(this, MotionService.class)
                    .setAction(MotionService.ACTION_START).putExtra(MotionService.EXTRA_BOOT, false));
        }
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void makeWebView() {
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0e1013"));
        final WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setCacheMode(WebSettings.LOAD_DEFAULT);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                Status.page = "loaded";
                if (prontaDa == 0) {
                    prontaDa = SystemClock.elapsedRealtime();
                }
                scheduleConnectionChecks();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) {
                    Status.page = "error: " + error.getDescription();
                    main.removeCallbacks(retry);
                    main.postDelayed(retry, 10000);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // il processo della WebView e' morto: ricrea tutto
                Status.page = "WebView restarted";
                main.post(() -> {
                    final ViewGroup parent = (ViewGroup) view.getParent();
                    if (parent != null) {
                        parent.removeView(view);
                    }
                    view.destroy();
                    loadedUrl = "";
                    makeWebView();
                });
                return true;
            }
        });
        setContentView(web);
        loadPage();
    }

    private int reloadsForDisconnect;
    private final Runnable connCheck = this::checkConnected;
    private final int[] checkDelaysMs = {15000, 40000, 90000, 180000};

    /**
     * A volte la pagina si apre prima che Home Assistant sia raggiungibile (dopo un avvio, rete lenta): le
     * schede restano senza stati (punto esclamativo). Dopo il caricamento controlla alcune volte che la pagina
     * sia collegata e abbia gli stati; se no la ricarica (al massimo 3 volte per avvio).
     */
    private void scheduleConnectionChecks() {
        for (final int delay : checkDelaysMs) {
            main.postDelayed(connCheck, delay);
        }
    }

    private void checkConnected() {
        if (web == null || !"loaded".equals(Status.page) || reloadsForDisconnect >= 3 || !davanti) {
            return;
        }
        final String js = "(function(){try{var h=document.querySelector('home-assistant');"
                + "return !!(h&&h.hass&&h.hass.connected&&Object.keys(h.hass.states||{}).length>0);}"
                + "catch(e){return false;}})()";
        web.evaluateJavascript(js, v -> {
            if ("false".equals(v) && reloadsForDisconnect < 3) {
                reloadsForDisconnect++;
                Status.page = "reloading (not connected)";
                loadPage();
            }
        });
    }

    private void loadPage() {
        final String url = new Prefs(this).viewerUrl();
        loadedUrl = url;
        prontaDa = 0;
        main.removeCallbacks(connCheck);
        Status.pageLoads++;
        Status.page = "loading";
        web.loadUrl(url);
    }

    /** ricarica forzata (comando /reload) */
    void reload() {
        main.post(this::loadPage);
    }

    /** pagina caricata senza errori da almeno ms millisecondi */
    boolean paginaPronta(long ms) {
        return "loaded".equals(Status.page) && prontaDa != 0
                && SystemClock.elapsedRealtime() - prontaDa >= ms;
    }

    /**
     * Conta quanti fotogrammi disegna davvero la pagina in "ms" millisecondi (requestAnimationFrame);
     * risponde -1 se la misura non e' riuscita. Va chiamato dal thread principale.
     */
    void misuraDisegno(int ms, IntConsumer risposta) {
        final WebView misurata = web;
        final boolean[] risposto = {false};
        // se la pagina non risponde del tutto, la misura vale -1 invece di restare in sospeso
        final Runnable scadenza = () -> {
            if (!risposto[0]) {
                risposto[0] = true;
                risposta.accept(-1);
            }
        };
        main.postDelayed(scadenza, ms + 6000);
        misurata.evaluateJavascript("(function(){var s=window.__wallwake={n:0};var t=Date.now();"
                + "(function f(){s.n++;if(Date.now()-t<" + ms + ")requestAnimationFrame(f);})();})()", null);
        main.postDelayed(() -> {
            if (instance != this || web != misurata || !davanti) {
                main.removeCallbacks(scadenza);
                scadenza.run();
                return;
            }
            misurata.evaluateJavascript("window.__wallwake?window.__wallwake.n:-1", v -> {
                if (risposto[0]) {
                    return;
                }
                risposto[0] = true;
                main.removeCallbacks(scadenza);
                int n = -1;
                try {
                    n = Integer.parseInt(v);
                } catch (NumberFormatException ignored) {
                }
                risposta.accept(n);
            });
        }, ms + 300);
    }

    /** copre la dashboard per un attimo: la superficie di disegno viene ricreata, la pagina resta */
    void ricreaSuperficie() {
        startActivity(new Intent(this, RipristinoActivity.class));
        overridePendingTransition(0, 0);
    }

    @Override
    protected void onPause() {
        davanti = false;
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        davanti = true;
        hideBars();
        KioskMode.lockIfWanted(this, new Prefs(this).kioskMode());
        web.onResume();
        web.resumeTimers();
        // se nel frattempo e' cambiata la pagina scelta nelle impostazioni, la ricarica; altrimenti NIENTE ricarica
        if (!new Prefs(this).viewerUrl().equals(loadedUrl)) {
            loadPage();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) {
            hideBars();
        }
    }

    @SuppressWarnings("deprecation")
    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private int angoloTocchi;
    private long angoloDa;

    /** 5 tocchi in 3 secondi nell'angolo in alto a sinistra aprono le impostazioni (anche in modalita' kiosk) */
    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN) {
            final float lato = 96 * getResources().getDisplayMetrics().density;
            if (e.getX() < lato && e.getY() < lato) {
                final long now = SystemClock.elapsedRealtime();
                angoloTocchi = now - angoloDa > 3000 ? 1 : angoloTocchi + 1;
                angoloDa = now;
                if (angoloTocchi >= 5) {
                    angoloTocchi = 0;
                    startActivity(new Intent(this, MainActivity.class));
                    return true;
                }
            }
        }
        return super.dispatchTouchEvent(e);
    }

    @Override
    public void onBackPressed() {
        moveTaskToBack(true);
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacks(retry);
        if (instance == this) {
            instance = null;
        }
        if (web != null) {
            web.destroy();
        }
        super.onDestroy();
    }
}
