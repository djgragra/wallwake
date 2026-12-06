# Changelog

## 0.11.1
- Italian interface: translated the sensitivity label and fixed accents (Modalità, è, già).

## 0.11 (first public release)
- Wake the screen on motion (front camera, analysed on the device), report to Home Assistant by webhook.
- Dashboard in WallWake's own WebView; automatic unfreeze when the page stops drawing.
- HTTP command server on the tablet (screen on/off, reload, tuning, status).
- Settings screen with cards; command key and webhook ID generated on first run; "Home Assistant setup" card
  generates the YAML and tests the connection.
- Optional kiosk mode (device owner): locks the tablet to WallWake, becomes the Home app so it starts after a reboot,
  keeps the power menu and has a Restart button.
- English and Italian interface. Guide for lightening an old Android (docs/kiosk-mode.md).
- Based on a private app ("Sentinella") used on an Android 9 tablet.
