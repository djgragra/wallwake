# From an empty tablet to a wall panel: 5 steps

You need: Home Assistant, an Android tablet (Android 8.0 or later) on the same network, and about 15 minutes.

## 1. Make a user and a dashboard in Home Assistant

- **Settings > People > Users > Add user**: create a user called `Panel` (not an administrator). The tablet
  will stay logged in as this user, so it cannot change your configuration.
- **Settings > Dashboards > Add dashboard > New dashboard from scratch**, name it `Tablet`.
  Start from [`homeassistant/example-dashboard.yaml`](../homeassistant/example-dashboard.yaml): open the
  dashboard, three-dot menu > Edit dashboard > three-dot menu > Raw configuration editor, paste it and
  change the entity ids. Note the dashboard's address, for example `/dashboard-tablet/home`.

## 2. Install WallWake on the tablet

Download the APK from the [latest release](https://github.com/djgragra/wallwake/releases/latest) in the
tablet's browser, open it and allow installs from that source. Or from a computer with USB debugging:
`adb install -r wallwake-<version>.apk`.

## 3. Connect the app to Home Assistant

Open WallWake and grant the camera permission (it is used only to detect movement; no image is saved or sent).

1. Type your Home Assistant address (`http://homeassistant.local:8123`, or its IP).
2. Under **Dashboard**, type the path from step 1 (`/dashboard-tablet/home`).
3. Tap **Test connection to Home Assistant**.
4. Tap **Open the dashboard** and log in as `Panel` inside it. The login is remembered.

## 4. Add the Home Assistant side (movement sensor and commands)

In WallWake, **Home Assistant setup > Copy Home Assistant YAML**. In Home Assistant, create the file
`packages/wallwake.yaml` (if you have no `packages` folder, add
`homeassistant: packages: !include_dir_named packages` to `configuration.yaml`) and paste. Check the
configuration and restart. Then in the app tap **Send a test motion**: `binary_sensor.tablet_motion`
should turn on for 30 seconds.

You now have a motion sensor and the actions `rest_command.wallwake_screen_on`, `wallwake_screen_off`,
`wallwake_reload` to use in automations.

## 5. Finish on the tablet

- Tap **Save and start**, then in **Tools**: **Exclude from battery saving** and **Enable device admin**
  (admin is only used to turn the screen off from Home Assistant).
- Switch the screen off and wave at the tablet: it should wake on the dashboard.
- Optional: [kiosk mode](kiosk-mode.md) locks the tablet to the dashboard and reopens it after a reboot.

## Tips for a clean wall display

- In your Home Assistant profile (the `Panel` user), set **Sidebar > Always hide the sidebar**. The setting
  is stored per browser, so do it once in WallWake's WebView.
- Give the tablet a fixed IP in your router, keep it on the charger and lower the brightness.
- Do not put the command port (8765) on the internet.

## Troubleshooting

| Problem | What to check |
|---|---|
| The dashboard stays white | Address or path wrong (use **Test connection**); `http` vs `https`; the tablet is on the same network |
| It never wakes on movement | Camera permission; **Exclude from battery saving**; the status card says the service is running; increase sensitivity |
| Motion shows in the app but not in Home Assistant | `packages/wallwake.yaml` loaded after a restart; run **Send a test motion** and look at `binary_sensor.tablet_motion` |
| Screen does not turn off | **Enable device admin** in Tools |
| After a reboot nothing starts | Tap **Save and start** once; use kiosk mode so Android opens WallWake itself |
