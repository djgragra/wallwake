# HTTP API on the tablet

WallWake runs a small HTTP server on the tablet (default port 8765). Home Assistant uses it, and so can you.
Every call except `/ping` needs the command key, either as a header `X-WallWake-Key: <key>` (preferred)
or as `?key=<key>`. Responses are JSON. Keep the port inside your LAN.

| Call | What it does |
|---|---|
| `/ping` | `{"ok":true}` (no key needed) |
| `/status` | State: version, camera, motion scores, light level, dashboard page state, screen, counters. `?reset=1` resets `score_max` |
| `/screen_on?sec=60` | Wakes the screen for `sec` seconds and brings the dashboard to the front (`&ha=0` to skip that) |
| `/screen_off` | Turns the screen off (needs device admin) |
| `/motion?enabled=0\|1` | Turns motion detection off or on |
| `/launch_ha` | Brings the dashboard (or the Companion app) to the front |
| `/viewer?mode=dashboard\|companion` | What to show: WallWake's WebView or the Home Assistant Companion app |
| `/reload` | Reloads the dashboard |
| `/tune?sens=1..100&dark_threshold=1..10&exposure=N&fps=min-max\|auto` | Tunes detection without reinstalling (only the parameters you give) |
| `/draw`, `/draw?threshold=N` | Measures how many frames the dashboard draws (result in `/status` as `draw_frames`); a high threshold fakes a freeze to test the unfreeze steps |
| `/unfreeze?level=1\|2\|3` | Runs one unfreeze step, or the whole sequence without `level` |
| `/auto_unfreeze?enabled=0\|1` | Turns the automatic unfreeze on or off |

## Frozen-dashboard unfreeze

On some old WebViews the page keeps running but stops drawing. About 8 seconds after each screen-on WallWake
counts the frames the page draws (`requestAnimationFrame`, 3 s: a healthy page draws about 150-200, a frozen one
1-2). If twice in a row it is below 10 it tries, checking after each step: 1) cover the dashboard for 1.5 s to
recreate the drawing surface; 2) close and reopen the screen with a new WebView; 3) switch to the Companion app
for 25 s and back. `status` reports `freezes`, `unfreezes`, `last_unfreeze`.

## Motion webhook

On movement the app POSTs `{"event":"motion","score":0.13}` to `<HA>/api/webhook/<webhook id>`.
