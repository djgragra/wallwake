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
                // 0x10 = LOCK_TASK_FEATURE_GLOBAL_ACTIONS: il tasto power mostra Spegni/Riavvia
                d.setLockTaskFeatures(a, enable ? 0x10 : 0);
            }
            setAsHome(c, enable);
            d.setStatusBarDisabled(a, enable);
            d.setKeyguardDisabled(a, enable);
            return true;
        } catch (Exception e) {
            Log.w(TAG, "kiosk apply", e);
            return false;
        }
    }

    /**
     * In modalita kiosk WallWake diventa la schermata Home del tablet (fissa, la sceglie il device owner):
     * dopo un riavvio e Android stesso a aprirla, senza dipendere dal broadcast di avvio (che alcune ROM,
     * come il Duraspeed di MediaTek, bloccano alle app non in lista).
     */
    private static void setAsHome(Context c, boolean on) {
        final android.content.pm.PackageManager pm = c.getPackageManager();
        final ComponentName alias = new ComponentName(c, "io.github.djgragra.wallwake.HomeAlias");
        pm.setComponentEnabledSetting(alias, on
                        ? android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                        : android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                android.content.pm.PackageManager.DONT_KILL_APP);
        final DevicePolicyManager d = dpm(c);
        final ComponentName a = admin(c);
        if (on) {
            final android.content.IntentFilter f = new android.content.IntentFilter(android.content.Intent.ACTION_MAIN);
            f.addCategory(android.content.Intent.CATEGORY_HOME);
            f.addCategory(android.content.Intent.CATEGORY_DEFAULT);
            d.addPersistentPreferredActivity(a, f, alias);
        } else {
            d.clearPackagePersistentPreferredActivities(a, c.getPackageName());
        }
    }

    /** riavvia il tablet (solo device owner) */
    static boolean reboot(Context c) {
        if (!isOwner(c)) {
            return false;
        }
        try {
            dpm(c).reboot(admin(c));
            return true;
        } catch (Exception e) {
            Log.w(TAG, "reboot", e);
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
