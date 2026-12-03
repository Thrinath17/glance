# Setting up Glance

Three parts: the **frame app**, the **cloud feed** (Firebase, always on) and the **Mac hub** (Apple data).
Time: about an hour the first time.

## 0. You need
- An Android 4.4+ frame/tablet with adb over Wi-Fi (`adb connect <frame-ip>:5555` works).
- A Mac (macOS 13+) with Xcode command-line tools, Node 22, JDK 21 + Android command-line tools (API 19 platform).
- A Firebase project on the **Blaze** plan (usage stays in the free tier; set a $1 budget alert) and the Firebase CLI.
- Optional: Spotify (Premium for playback control), the steady. workout app's Firebase project, a Samsung Tizen TV, a Fire TV.

## 1. Frame app
```bash
export FRAME=<frame-ip>:5555
scripts/frame.sh                 # build, install, launch (≈80 KB APK)
scripts/get-earth.sh             # download + push the Earth textures (CC BY 4.0, ~6 MB)
adb -s $FRAME shell cmd package set-home-activity dev.glance/.MainActivity 2>/dev/null || true   # or pick Glance when Home is pressed
```

## 2. Cloud feed (works with the Mac off)
```bash
cp .firebaserc.example .firebaserc     # put your project id in it
cp feed/.env.example feed/.env         # your location, Spotify Client ID, optional steady. email
scripts/setup-cloud.sh                 # creates the frame key, deploys functions:glance only, prints URL + key
```
Spotify: create an app at developer.spotify.com with redirect URI `http://127.0.0.1:8787/spotify/callback`
(PKCE, no secret). Sign in once from the Mac hub (step 3, `http://127.0.0.1:8787/spotify/login`), then copy the
`spotifyAuth` entry from `dev/.state.json` to the Firestore document `glance/spotifyAuth` and delete it from the
state file (Spotify rotates refresh tokens, so only one place may use it).

## 3. Mac hub (Reminders, iCloud Calendar, Photos)
```bash
cp dev/.env.example dev/.env           # location; STEADY_PROJECT if you use steady.
dev/mac/build.sh                       # EventKit helper + "Glance Photos" app
node dev/server.js                     # port 8787; macOS asks once for Reminders/Calendar/Photos
```
Keep the Mac awake while plugged in, or accept that Apple data refreshes only when it's awake.

## 4. Point the frame at both
```bash
FEED_URL=https://us-central1-<project>.cloudfunctions.net KEY=<key from step 2> \
HUB_URL=http://<mac-ip>:8787 scripts/configure-frame.sh
```
Optional TVs: add `SAMSUNG_IP=… SAMSUNG_MAC=… FIRETV_IP=…`.

## 5. Optional: iPhone Shortcuts
So Reminders and Calendar also update while the Mac sleeps: `docs/SHORTCUTS.md`.

## Try it without accounts
`node dev/demo.js` serves sample data on port 8790 (key `demo`). Point the frame at it with
`FEED_URL=http://<mac-ip>:8790 KEY=demo HUB_URL=http://<mac-ip>:8790 HUB_KEY=demo scripts/configure-frame.sh`.
