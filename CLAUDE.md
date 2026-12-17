# Glance — project rules

Bedroom smart display on a Dragon Touch photo frame (Android 4.4, API 19). Read `.claude/app-plan.md`
(local, not in git) first if present, then `docs/DESIGN.md` before any UI change and `docs/FRAME.md` before touching the device.

## Layout
- `app/` native Android app (Java, minSdk 19, no AndroidX, no Compose). Build+install: `scripts/frame.sh`.
- `feed/` Firebase Functions, codebase **glance**, deployed into your Firebase project. Tests: `cd feed && npm test`.
- `dev/server.js` Mac hub for Apple data only: Reminders, iCloud Calendar, Photos (port 8787, key `dev-key`).
- Cloud: `feed/` deployed as codebase glance (`scripts/setup-cloud.sh`). Frame prefs: feedUrl/key = cloud, hubUrl/hubKey = Mac.
- `frame-setup/` files pushed to the frame's /system. `private/` backups and screenshots (git-ignored).

## Rules
- Deploy and commit only when the user says so. Deploy = `scripts/setup-cloud.sh` (functions:glance only).
- Secrets never go in git: feed/.env, dev/.env, dev/.state.json, dev/.cloud-key, .firebaserc, private/ are ignored.
- **Never deploy Firestore rules, hosting or other functions from this repo**: it may share a project with another app.
- Tokens never live on the frame. The frame talks to the feed (Google hosts only; Spotify art goes via `glanceArt`).
- Animate only alpha/translation/scale; hardware layers during animation; check with `scripts/tapperf.sh` (≥ 55 fps).
- Views laid out while GONE must not depend on wrap_content width (see ClockView.setCentered).
- Wi-Fi adb is ~150 KB/s: keep the APK small (it is ~80 KB).
- Test with the dev feed; never write to real Reminders/Spotify/TVs in tests: automated taps run with `--es safe on`
  and must end with `--es safe off --es red auto --es orient land` then `--es orient sensor`.
- Tests: `python3 scripts/swipetest.py <frame> land|port|rland|rport` (55 gestures), `scripts/tapperf.sh`, `scripts/transition.py`.
- News: try it without deploying via `node dev/demo.js`; `--es news on|off|auto` forces the 7–9 AM window (end tests with `auto`).
- Layout code: pages implement `layout(w, h)` for both orientations; never assume 1280×800.
