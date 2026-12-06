package io.github.djgragra.wallwake;

import android.app.ActivityManager;
import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Context;
import android.os.Build;
import android.util.Log;

/**
 * Modalita' kiosk: possibile solo se WallWake e' "device owner" (si imposta una volta da PC con adb,
 * vedi docs/kiosk-mode.md). Blocca il tablet su WallWake (nessun tasto Home/Recenti, barra di stato
 * disattivata, nessuna schermata di blocco) e si toglie in ogni momento: basta spegnerla qui o
 * "Rilascia device owner". Senza device owner non fa nulla.
 */
final class KioskMode {
    private static final String TAG = "WallWake";

    private KioskMode() {
    }

    static ComponentName admin(Context c) {
        return new ComponentName(c, AdminReceiver.class);
    }

    static DevicePolicyManager dpm(Context c) {
        return (DevicePolicyManager) c.getSystemService(Context.DEVICE_POLICY_SERVICE);
    }

    static boolean isOwner(Context c) {
        return dpm(c).isDeviceOwnerApp(c.getPackageName());
    }

    /** applica (o toglie) le restrizioni; vero se il device owner c'era e la chiamata e' riuscita */
    static boolean apply(Context c, boolean enable) {
        if (!isOwner(c)) {
            return false;
        }
        final DevicePolicyManager d = dpm(c);
        final ComponentName a = admin(c);
        try {
            d.setLockTaskPackages(a, enable ? new String[]{c.getPackageName()} : new String[0]);
            if (Build.VERSION.SDK_INT >= 28) {
                d.setLockTaskFeatures(a, 0);
            }
            d.setStatusBarDisabled(a, enable);
            d.setKeyguardDisabled(a, enable);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "kiosk apply", e);
            return false;
        }
    }

    /** blocca l'attivita' sul tablet se la modalita' e' accesa e non e' gia' bloccata */
    static void lockIfWanted(Activity a, boolean wanted) {
        if (!wanted || !isOwner(a)) {
            return;
        }
        final ActivityManager am = (ActivityManager) a.getSystemService(Context.ACTIVITY_SERVICE);
        if (am.getLockTaskModeState() != ActivityManager.LOCK_TASK_MODE_NONE) {
            return;
        }
        try {
            a.startLockTask();
        } catch (Exception e) {
            Log.w(TAG, "startLockTask", e);
        }
    }

    /** toglie tutto e rinuncia al ruolo di device owner */
    @SuppressWarnings("deprecation")
    static boolean release(Context c) {
        if (!isOwner(c)) {
            return false;
        }
        apply(c, false);
        try {
            dpm(c).clearDeviceOwnerApp(c.getPackageName());
            return true;
        } catch (Exception e) {
            Log.w(TAG, "clearDeviceOwnerApp", e);
            return false;
        }
    }
}
