package io.github.djgragra.wallwake;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;

/**
 * Schermata scura che copre la dashboard per un attimo e si chiude: la dashboard passa in secondo piano e
 * torna davanti, cosi' Android ricrea la sua superficie di disegno senza ricaricare la pagina.
 */
public class RipristinoActivity extends Activity {

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD);
        getWindow().setBackgroundDrawable(new ColorDrawable(Color.parseColor("#0e1013")));
        new Handler(Looper.getMainLooper()).postDelayed(() -> {
            finish();
            overridePendingTransition(0, 0);
        }, 1500);
    }

    @Override
    public void onBackPressed() {
        // si chiude da sola
    }
}
