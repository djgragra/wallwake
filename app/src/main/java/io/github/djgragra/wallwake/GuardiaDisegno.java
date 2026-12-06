package io.github.djgragra.wallwake;

import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Dopo ogni accensione dello schermo controlla che la dashboard disegni davvero: sul tablet la schermata
 * puo' restare ferma sull'ultima immagine mentre la pagina e' viva (timer e collegamento all'HA
 * funzionano) e ricaricare la pagina non basta. Se e' ferma prova in ordine, ricontrollando ogni volta:
 * 1) ricreare la superficie della schermata (senza ricaricare), 2) ricreare schermata e WebView,
 * 3) passare dall'app Companion e tornare. Tutti i metodi vanno chiamati dal thread principale.
 */
final class GuardiaDisegno {
    /** cosa serve dal servizio */
    interface Host {
        boolean schermoAcceso();

        void tieniAcceso();

        void mostraDashboard();

        /** false se l'app Companion non c'e' */
        boolean mostraCompanion();
    }

    private static final int DURATA_MS = 3000;
    /** fotogrammi in DURATA_MS sotto i quali il disegno e' fermo (fermo: 1-2, sano: oltre 100) */
    private static final int SOGLIA = 10;
    /** la pagina deve essere caricata da almeno tanto, per non misurare durante il caricamento */
    private static final long ATTESA_PAGINA_MS = 30000;
    private static final long PAUSA_TRA_SBLOCCHI_MS = 120000;
    private static final int ULTIMO_LIVELLO = 3;

    private final Handler main;
    private final Prefs prefs;
    private final Host host;

    private boolean occupata;
    private long ultimoSblocco = -PAUSA_TRA_SBLOCCHI_MS;
    /** valori diversi da quelli normali solo durante una prova chiesta da remoto */
    private int soglia = SOGLIA;
    private boolean prova;

    private final Runnable controllo = this::controlla;

    GuardiaDisegno(Handler main, Prefs prefs, Host host) {
        this.main = main;
        this.prefs = prefs;
        this.host = host;
    }

    void programma(long ms) {
        main.removeCallbacks(controllo);
        main.postDelayed(controllo, ms);
    }

    void ferma() {
        main.removeCallbacksAndMessages(this);
        main.removeCallbacks(controllo);
    }

    /** comando /disegno: misura subito; con una soglia alta finge il blocco e fa partire gli sblocchi */
    void provaDisegno(int sogliaProva) {
        if (occupata) {
            return;
        }
        final DashboardActivity d = dashboardDavanti();
        if (d == null) {
            Status.sblocco = "prova non possibile: dashboard non davanti";
            return;
        }
        occupata = true;
        d.misuraDisegno(DURATA_MS, n -> {
            registra(n);
            occupata = false;
            if (sogliaProva > 0 && n >= 0 && n < sogliaProva) {
                prova = true;
                soglia = sogliaProva;
                sblocca(1, ULTIMO_LIVELLO);
            }
        });
    }

    /** comando /sblocca: un livello preciso (1-3) oppure, con 0, la sequenza che si ferma al primo riuscito */
    void sbloccaDaRemoto(int livello) {
        if (occupata) {
            return;
        }
        prova = true;
        if (livello >= 1 && livello <= ULTIMO_LIVELLO) {
            sblocca(livello, livello);
        } else {
            sblocca(1, ULTIMO_LIVELLO);
        }
    }

    // ------------------------------------------------------------------ controllo automatico

    private void controlla() {
        if (occupata || !prefs.autoSblocco() || !host.schermoAcceso()) {
            return;
        }
        final DashboardActivity d = dashboardDavanti();
        if (d == null) {
            return;
        }
        if (!d.paginaPronta(ATTESA_PAGINA_MS)) {
            programma(10000);
            return;
        }
        occupata = true;
        d.misuraDisegno(DURATA_MS, first -> {
            registra(first);
            if (first < 0 || first >= soglia) {
                occupata = false;
                return;
            }
            // seconda misura: una sola lenta non basta
            dopo(2000, () -> {
                final DashboardActivity again = dashboardDavanti();
                if (again == null || !host.schermoAcceso()) {
                    occupata = false;
                    return;
                }
                again.misuraDisegno(DURATA_MS, second -> {
                    registra(second);
                    occupata = false;
                    // schermo spento durante la misura: il disegno si ferma per forza, non conta
                    if (second < 0 || second >= soglia || !host.schermoAcceso()) {
                        return;
                    }
                    final long mancano = PAUSA_TRA_SBLOCCHI_MS - (SystemClock.elapsedRealtime() - ultimoSblocco);
                    if (mancano > 0) {
                        // troppo vicino allo sblocco precedente: ricontrolla appena possibile
                        programma(mancano);
                        return;
                    }
                    prefs.contaBlocco();
                    sblocca(1, ULTIMO_LIVELLO);
                });
            });
        });
    }

    // ------------------------------------------------------------------ sblocco

    private void sblocca(int livello, int massimo) {
        occupata = true;
        if (!prova) {
            ultimoSblocco = SystemClock.elapsedRealtime();
        }
        host.tieniAcceso();
        Status.sblocco = "livello " + livello + " in corso";
        Log.i(MotionService.TAG, "disegno fermo: sblocco livello " + livello);
        final DashboardActivity d = DashboardActivity.instance;
        long attesa = 10000;
        if (livello == 1) {
            if (d != null) {
                d.ricreaSuperficie();
            }
        } else if (livello == 2) {
            if (d != null) {
                d.finish();
            }
            dopo(1000, host::mostraDashboard);
            attesa = 45000;
        } else {
            if (host.mostraCompanion()) {
                // il ritorno alla dashboard avviene comunque, anche se nel frattempo lo schermo si spegne
                dopo(25000, () -> {
                    final DashboardActivity back = DashboardActivity.instance;
                    if (back != null) {
                        back.reload();
                    }
                    host.mostraDashboard();
                });
                attesa = 70000;
            } else {
                dopo(1000, host::mostraDashboard);
            }
        }
        final long tra = attesa;
        dopo(tra, () -> verifica(livello, massimo, 3, false));
    }

    /** "seconda" = e' gia' la seconda misura: una sola lenta subito dopo lo sblocco non basta per salire */
    private void verifica(int livello, int massimo, int tentativi, boolean seconda) {
        if (!host.schermoAcceso()) {
            fine("interrotto al livello " + livello + ": schermo spento", false);
            return;
        }
        final DashboardActivity d = dashboardDavanti();
        if (d == null || !d.paginaPronta(0)) {
            if (tentativi > 0) {
                host.tieniAcceso();
                dopo(10000, () -> verifica(livello, massimo, tentativi - 1, seconda));
            } else {
                fine("livello " + livello + ": dashboard non verificabile", false);
            }
            return;
        }
        d.misuraDisegno(DURATA_MS, n -> {
            registra(n);
            if (!host.schermoAcceso()) {
                fine("interrotto al livello " + livello + ": schermo spento", false);
            } else if (n >= soglia) {
                fine("sbloccato al livello " + livello, true);
            } else if (!seconda) {
                host.tieniAcceso();
                dopo(5000, () -> verifica(livello, massimo, tentativi, true));
            } else if (livello < massimo) {
                sblocca(livello + 1, massimo);
            } else {
                fine("non riuscito (livello " + livello + ")", false);
            }
        });
    }

    private void fine(String esito, boolean riuscito) {
        final String testo = (prova ? "prova: " : "") + esito + " il "
                + new SimpleDateFormat("dd/MM HH:mm:ss", Locale.ITALY).format(new Date());
        Status.sblocco = testo;
        Log.i(MotionService.TAG, testo);
        if (!prova) {
            prefs.registraSblocco(testo, riuscito);
        }
        prova = false;
        soglia = SOGLIA;
        occupata = false;
    }

    // ------------------------------------------------------------------ utilita'

    private DashboardActivity dashboardDavanti() {
        if ("companion".equals(prefs.viewer())) {
            return null;
        }
        final DashboardActivity d = DashboardActivity.instance;
        return d != null && d.davanti ? d : null;
    }

    private static void registra(int fotogrammi) {
        Status.disegno = fotogrammi;
        Status.disegnoAt = System.currentTimeMillis();
    }

    private void dopo(long ms, Runnable r) {
        main.postAtTime(r, this, SystemClock.uptimeMillis() + ms);
    }
}
