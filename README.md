# WallWake

**Turn an old Android tablet into a wall panel for Home Assistant that wakes up when you walk by.**

WallWake is a small, ordinary Android app (no root, no custom ROM, Android 8.0+). It does what
wall-tablet setups usually need and old, slow tablets usually get wrong:

- **Wakes the screen on motion**, using the front camera. Analysis runs on the device: no image is
  stored or sent anywhere, only a luminance difference is computed.
- **Shows your dashboard full screen** in its own WebView, and keeps it alive with the screen off, so
  waking up does not reload the page.
- **Heals a frozen dashboard.** On some old WebViews the page keeps running but stops drawing.
  WallWake notices (frame counting after each wake-up) and unfreezes it by itself.
- **Reports to Home Assistant** (motion webhook) and **takes commands from it** (screen on/off, reload,
  status) over a small HTTP server on the tablet.
- **Starts by itself** when the tablet boots.

Built and tested on a Yotopt tablet with Android 9. It is not a Fully Kiosk clone and it does not
replace Android: it is a single APK.

> Status: early. Tested on one tablet so far. Reports from other devices are very welcome (open an issue).

## Install

1. Download the APK from the Releases page (or build it, see below) and install it on the tablet.
2. Open WallWake and grant the camera permission.
3. Fill in:
   - **Home Assistant URL**, e.g. `http://192.168.1.10:8123`
   - **Dashboard path or URL**, e.g. `/lovelace/0` (empty = HA home). Log in once inside the WebView.
   - **Webhook ID** and **command key**: random strings you choose (see Home Assistant side).
4. Tap **Save and start**, then **Exclude from battery saving** and **Enable device admin**
   (admin is only needed to switch the screen off from HA).

## Home Assistant side

Copy [`homeassistant/wallwake.yaml`](homeassistant/wallwake.yaml) into your `packages/` folder (or merge it
into your configuration), replace the three placeholders and restart. You get
`binary_sensor.tablet_motion`, and `rest_command.wallwake_screen_on|screen_off|reload|status`.

## Lock it down (optional)

[`docs/kiosk-mode.md`](docs/kiosk-mode.md) explains how to make WallWake the device owner so the tablet
stays locked on the dashboard (reversible), and how to disable background bloat on an old Android.

## Tuning the camera remotely

`/regola?sens=1..100&soglia_buio=1..10&esposizione=N&fps=min-max|auto` changes detection without
reinstalling; `/status` shows light level, noise, last and maximum score. See
[`docs/notes-it.md`](docs/notes-it.md) (Italian, detailed) for all endpoints and the unfreeze procedure.

## Build

Android Studio (SDK 34, JDK 17), then:

```bash
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
tools/prova.sh   # motion-detector test on synthetic frames, plain Java
```

Target SDK is 28 on purpose: it avoids newer restrictions on starting activities from the background,
which a wake-on-motion panel needs. This means distribution is by APK, not Google Play.

## Security notes

- The command server listens on your LAN over plain HTTP and is protected by a shared key in the
  query string. Do not expose it to the internet.
- No image leaves the device.

## Language

The app is in English and Italian (follows the system language).

## License

MIT, see [LICENSE](LICENSE).
