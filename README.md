# WallWake

**English** · [Italiano](README.it.md)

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

## Screenshots

<p>
<img src="docs/screenshots/01-welcome.png" width="48%"> <img src="docs/screenshots/02-connect.png" width="48%">
<img src="docs/screenshots/03-setup.png" width="48%"> <img src="docs/screenshots/04-motion.png" width="48%">
</p>

## Quick start (5 steps)

Full guide with troubleshooting: [`docs/quickstart.md`](docs/quickstart.md) ([italiano](docs/quickstart.it.md)).

1. Install the APK from the [Releases](../../releases) page on the tablet and open WallWake (grant camera).
2. Type your Home Assistant address (e.g. `http://homeassistant.local:8123`). A webhook ID and command key are generated for you.
3. Tap **Copy Home Assistant YAML**, paste it into `packages/wallwake.yaml` in Home Assistant, restart HA.
4. Build a dashboard in HA for the tablet ([`homeassistant/example-dashboard.yaml`](homeassistant/example-dashboard.yaml) is a starting point) and put its path in WallWake.
5. Tap **Save and start**, then **Open the dashboard** and log in once.

## Home Assistant side

In the app, **Home Assistant setup > Copy Home Assistant YAML** generates the file with your key and webhook;
paste it as `packages/wallwake.yaml` and restart. (A template with placeholders is in
[`homeassistant/wallwake.yaml`](homeassistant/wallwake.yaml).) You get
`binary_sensor.tablet_motion`, and `rest_command.wallwake_screen_on|screen_off|reload|status`.

## Lock it down (optional)

[`docs/kiosk-mode.md`](docs/kiosk-mode.md) ([italiano](docs/kiosk-mode.it.md)) explains how to make WallWake the device owner so the tablet
stays locked on the dashboard (reversible), and how to disable background bloat on an old Android.

## Tuning the camera remotely

`/tune?sens=1..100&dark_threshold=1..10&exposure=N&fps=min-max|auto` changes detection without
reinstalling; `/status` shows light level, noise, last and maximum score. See
[`docs/api.md`](docs/api.md) for all endpoints and [`docs/notes-it.md`](docs/notes-it.md) (Italian) for how it works.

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

What the app can do and where it connects:

- Permissions: camera, network, start at boot, keep awake. No microphone, location, contacts or storage.
- No third-party libraries, no analytics, no accounts. The app talks to the Home Assistant address you type;
  the WebView loads the dashboard you choose.
- Camera frames are analysed on the tablet and never stored or sent.

Limits you should know about:

- The command server listens on every network interface of the tablet, over plain HTTP, protected by a random
  24-character key (header `X-WallWake-Key`, or `?key=`). Anyone who can sniff your LAN can read the key.
  **Do not expose the port to the internet**; on a shared or guest network, don't use it.
- The server handles one request at a time and does not rate-limit: a device on your LAN can keep it busy.
- The dashboard WebView allows mixed content and plain HTTP (needed for a local Home Assistant), and links
  open inside it. Use a non-admin Home Assistant user for the tablet.

These notes come from an AI-assisted reading of the network-facing code (December 2026), not from an
independent audit. WallWake is written with the help of Claude and tested on real hardware. Found a problem?
Please open an issue.

## Android developer verification (2027)

Google is introducing developer verification for apps installed on certified Android devices. It does not yet
apply to APKs downloaded from here in most countries; global rollout is announced for 2027. Apps from
unregistered developers will still be installable with ADB or through Android's "advanced flow" (a one-time
setup with a one-day wait). See [Google's page](https://developer.android.com/developer-verification) for the
current rules.

## Language

The app is in English and Italian (follows the system language).

## Support the project

WallWake is free. If it saves you a tablet, you can chip in at [ko-fi.com/onairgarage](https://ko-fi.com/onairgarage).

## License

MIT, see [LICENSE](LICENSE).
