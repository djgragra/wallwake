package io.github.djgragra.wallwake;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** All'avvio del tablet (o dopo un aggiornamento dell'app) riavvia il servizio. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        final Prefs prefs = new Prefs(context);
        if (!prefs.serviceWanted()) {
            return;
        }
        final String action = intent.getAction();
        final boolean boot = Intent.ACTION_BOOT_COMPLETED.equals(action);
        if (!boot && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        final Intent start = new Intent(context, MotionService.class)
                .setAction(MotionService.ACTION_START)
                .putExtra(MotionService.EXTRA_BOOT, boot);
        context.startForegroundService(start);
    }
}
