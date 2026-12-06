# Kiosk mode and lightening an old tablet

Two optional steps that make a slow tablet behave like a dedicated panel. Both are **reversible**, need
a computer with `adb` once, and neither replaces Android.

> **Tested on one tablet** (Yotopt K107, Android 9, MediaTek): `set-device-owner`, locking, restart
> persistence (WallWake starts at boot as the Home app), the Restart button, and releasing device owner
> all worked. Other devices are unverified: vendor ROMs can refuse `set-device-owner`. Read "Undo" first,
> and please report what happens on your tablet.

## 1. Kiosk mode (device owner)

What it does once WallWake is the **device owner**:

- locks the tablet to WallWake: no Home, no Recents, no notification shade, no lock screen;
- survives reboots (WallWake starts at boot and locks again when the dashboard is shown);
- nobody can leave the dashboard by accident.

### Prerequisites

- USB debugging on (Settings > Developer options), tablet connected to a computer with `adb`.
- **No accounts on the tablet.** Android refuses `set-device-owner` while a Google (or any) account
  exists. Remove them in Settings > Accounts; you can add them back afterwards. The Home Assistant
  Companion app does not need an account.
- No secondary users (Settings > Users).

### Steps

1. Install WallWake and open it once (so the app exists and holds the camera permission).
2. On the computer:

   ```bash
   adb shell dpm set-device-owner io.github.djgragra.wallwake/.AdminReceiver
   ```

   Expected: `Success: Device owner set to package ...`.
3. Open WallWake > **Kiosk mode** > tick the box > **Apply kiosk mode**.
4. Show the dashboard (or reboot): the tablet is now locked to WallWake.

### Getting back to the settings

Tap **5 times within 3 seconds in the top-left corner** of the dashboard. The settings open on top of
the dashboard. Untick the box and Apply to unlock.

### Undo

- In the app: **Release device owner (undo everything)**. Status bar, lock screen and the lock go back to
  normal and WallWake stops being device owner. Do this **before uninstalling** the app.
- If the app no longer opens: a factory reset always removes device owner.
- If `set-device-owner` fails with "already some accounts", remove the accounts and retry; with
  "not allowed ... users", delete the extra users.

## 2. Lighten Android (debloat)

An old tablet is often slow because of preinstalled apps and services running in the background.
Disabling them frees RAM and CPU. Nothing is deleted; each step can be undone.

```bash
adb shell pm list packages -3        # apps you installed
adb shell pm list packages -s        # system apps (manufacturer bloat is here)

adb shell pm disable-user --user 0 <package>   # turn an app off
adb shell pm enable <package>                   # turn it back on
```

**Never disable**: the launcher, `com.android.systemui`, the Settings app, the keyboard, the package
installer, Google Play services (`com.google.android.gms`) if you use the HA Companion app, and **the
WebView provider**: WallWake needs it. On many tablets that is `com.google.android.webview`, but on some
(Android 9 with a recent Chrome) it is **Chrome itself**. Check which one before disabling anything:

```bash
adb shell dumpsys webviewupdate | grep -i "current webview package"
```
When unsure, leave it. Good candidates are the manufacturer's browser, music, video, gallery, email,
"app store" and update agents. Disable one at a time and check the tablet still behaves.

Cheap speed-ups (also reversible; set back to `1` or `1.0`):

```bash
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
```

Measured on one Android 9 tablet with 4 GB: disabling about 30 preinstalled apps (Google apps such
as Search, Messages, YouTube and Maps, the Play Store, and the maker's updater and test tools) raised
available RAM from 1.6 GB to 2.1 GB. CPU was already nearly idle, so do not expect miracles: the
slowness of an old tablet is mostly the browser engine, not Android.

Also: keep the tablet on a fixed IP, set the dashboard brightness low, keep it on the charger, and in
Settings > Wi-Fi > Advanced set "Keep Wi-Fi on during sleep" to Always.

## Why not a custom operating system

A separate OS needs an unlocked bootloader and device-specific drivers (GPU, Wi-Fi, camera), so it has to be
ported model by model. These two steps get most of the benefit on any tablet with the stock firmware.
