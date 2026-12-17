# Glance

**Turn a cheap Android photo frame into an iPad-style smart display for your bedroom.**

A live Earth, the time, weather, your next meeting, today's workout, Apple Reminders, Spotify, your
favourite photos and a TV remote, on a $70 Dragon Touch frame running Android 4.4. You swipe between
pages like an iPhone, pull down a Control Center from the top-right corner, and it turns into a quiet
clock at night.

<p align="center">
  <img src="docs/screenshots/home-landscape.png" width="720" alt="Home: clock, weather, workout, calendar and reminders over a live Earth">
</p>

| | |
|---|---|
| ![Control Center](docs/screenshots/control-center.png) | ![Reminders](docs/screenshots/reminders.png) |
| **Control Center:** pull down from the top-right corner. Frosted glass tiles like macOS/iPadOS: Wi-Fi, Now Playing, auto brightness, slideshow, rotation lock, screen off, night clock hours, Display and Sound. | **Reminders:** your Apple Reminders, two-way. Tap to complete, add, press and hold to delete. |
| ![steady.](docs/screenshots/steady.png) | ![Calendar](docs/screenshots/calendar.png) |
| **steady.:** today's workout, streak and week from the steady. app. | **Calendar:** today as a timeline, plus tomorrow. |
| ![TV remote](docs/screenshots/tv-remote.png) | ![Night clock](docs/screenshots/night-clock.png) |
| **TV:** Samsung (Tizen) and Fire TV remote over Wi-Fi. | **Night clock:** just the time, 11 PM – 6 AM. |

<p align="center"><img src="docs/screenshots/home-portrait.png" width="300" alt="Home in portrait"><br><em>Every page also has a portrait layout; it rotates in all four directions.</em></p>

*Screenshots are taken on the frame with the built-in demo data (`node dev/demo.js`).*

---

## What it does

| Page | What you see | Where it comes from |
|---|---|---|
| **Home** | Big clock, live Earth lit by the real sun, frosted widgets: weather (hourly, UV, sunrise/sunset), next event, reminders, today's workout or Now Playing | cloud + Mac |
| **News** | *The Daily Glance*: five tabs (Local, Tech, Global politics, Sports, Entertainment), up to five stories each; turns every 3 minutes until paused; tap a story to read the full article. Sports and Entertainment follow chosen topics (`feed/lib/news.js`). Controls sit in the bottom corners, in thumb reach | cloud (public RSS feeds) |
| **Spotify** | Now Playing with real artwork and controls; Playlists, Liked Songs, Albums, Podcasts, Recently played | cloud |
| **steady.** | Today's session, streak, week, adherence, recent sessions | cloud (optional) |
| **Photos** | Your iCloud Photos *Favorites* in a grid and full-screen viewer | Mac (stored on the frame) |
| **Reminders** | Apple Reminders by list, complete / add / delete | Mac, or iPhone Shortcuts |
| **Calendar** | Today's timeline and tomorrow (iCloud + any calendars on your Mac) | Mac, or iPhone Shortcuts |
| **TV** | Samsung Tizen and Fire TV remote | frame (local network) |

Plus:
- **Swipe navigation** with page dots, rubber-band ends, catch-in-flight. Tested with 55 gestures in all four orientations.
- **Control Center:** Wi-Fi status, Now Playing (Spotify), auto brightness, photo slideshow, rotation lock, screen off, the night clock with adjustable hours, and Display / Sound sliders whose icons glow yellow and blue while you drag.
- **Daily rhythm:** the morning paper 7 – 9 AM, favourites slideshow after 5 minutes idle, night clock 11 PM – 6 AM (hours set in Control Center). Photos are always shown whole, never cropped: any shape fits, with a soft blur of the photo filling the edges.
- **Works offline:** the frame keeps the last data and all favourite photos on its own storage.
- **Spoken gym nudge** when it's time to leave, and a knock (two taps on the frame) wakes it.

## How it works

```
            ┌────────────── Firebase (Blaze, free tier) ──────────────┐
            │  glanceFeed  weather · steady. · gym nudge · Spotify     │  always on
            │  glanceSpotify / glanceArt / glanceCommand / glanceIngest│
            └───────────────▲──────────────────────────▲──────────────┘
                            │ every 30 s               │ Shortcuts (optional)
   ┌────────────────┐       │                  ┌───────┴───────┐
   │  Photo frame   │───────┘                  │    iPhone     │
   │  (Android 4.4) │◀──── Wi-Fi ────┐         └───────────────┘
   │  native app    │                │ every 20 s, when awake
   └────────────────┘        ┌───────┴────────┐
                             │   Mac hub      │  Apple Reminders · iCloud Calendar
                             │ node dev/server│  · iCloud Photos (EventKit / PhotoKit)
                             └────────────────┘
```

- **The frame** is a native Java app (minSdk 19, no libraries, ~80 KB). A web engine was measured and rejected:
  only native views held 60 fps on the Mali-400 GPU (`docs/ENGINE-TEST.md`).
- **The cloud feed** does everything that doesn't need an Apple device. The frame can't reach most modern
  APIs itself (Android 4.4's TLS), and tokens should never live on the frame.
- **News** is ranked by how many outlets carry a story, how high they place it and how fresh it is. Only stories whose
  article can be read in full are kept; the text travels with the headline because Android 4.4's browser can't open today's sites.
- **The Mac hub** reads Apple data that only an Apple device can see. While the Mac sleeps, the frame shows the
  last copy, and changes made on the frame wait (or go via iPhone Shortcuts).
- The frame merges both: cloud data always, Apple data from whichever is newest (Mac or iPhone).

## Requirements

| For | You need |
|---|---|
| Everything | An Android 4.4+ frame or tablet with adb over Wi-Fi; a Mac on the same network to build and install |
| Cloud feed | A Firebase project on the Blaze plan (normal use stays inside the free tier) |
| News | Nothing; public RSS feeds. Local news is Dallas–Fort Worth by default: set `GLANCE_LOCAL_FEEDS` in `feed/.env` for your city |
| Weather, UV, sun times | Nothing; Open-Meteo, no key |
| Reminders, Calendar, Photos | A Mac signed in to your Apple ID with iCloud Reminders/Calendar/Photos; awake for live updates |
| Spotify | A Spotify developer app (free); **Premium** to control playback; Spotify open on your phone |
| steady. | Optional; the Firebase project that holds your steady. data |
| TVs | Optional; Samsung Tizen ("Power on with mobile" on) and/or Fire TV (ADB debugging on) |

## Get started

Full guide: **[docs/SETUP.md](docs/SETUP.md)**. In short:

```bash
export FRAME=192.168.1.50:5555            # your frame
scripts/frame.sh                          # build + install the app
scripts/get-earth.sh                      # Earth textures
node dev/demo.js                          # try it with demo data …
FEED_URL=http://<mac-ip>:8790 KEY=demo HUB_URL=http://<mac-ip>:8790 HUB_KEY=demo scripts/configure-frame.sh
```

Then for real data: `scripts/setup-cloud.sh` (cloud), `dev/mac/build.sh` + `node dev/server.js` (Mac hub),
and `scripts/configure-frame.sh` with your URLs and key. Optional iPhone sync: [docs/SHORTCUTS.md](docs/SHORTCUTS.md).

## Repository

| Path | What |
|---|---|
| `app/` | The frame app (Java, Android API 19) |
| `feed/` | Cloud feed (Firebase Functions, codebase `glance`) + tests (`cd feed && npm test`) |
| `dev/` | Mac hub (`server.js`), Apple helpers (`mac/`), demo feed (`demo.js`) |
| `scripts/` | Build/install, configure, cloud setup, gesture and performance tests |
| `frame-setup/` | Optional root boot script for the frame |
| `docs/` | Setup, design rules, frame notes, Shortcuts, engine benchmark, screenshots |
| `lab/bench/` | The engine benchmark app (native vs WebView vs GeckoView) |
| `skills/idea-to-app/` | The Claude Code skill used to plan and build this project |

## How it was built

Glance was designed and built with [Claude Code](https://claude.com/claude-code), following the
**idea-to-app** skill included in [`skills/idea-to-app`](skills/idea-to-app): idea → plan → design rules →
build → test on the real device → ship, with a living state file and decisions log. To use it, copy the folder
to `~/.claude/skills/`.

## Credits and license

- Earth textures: [Solar System Scope](https://www.solarsystemscope.com/textures/) (CC BY 4.0), based on NASA imagery; downloaded by `scripts/get-earth.sh`, not bundled.
- Font: [Inter](https://rsms.me/inter/) (SIL Open Font License, `app/app/src/main/assets/fonts/LICENSE.txt`).
- Weather: [Open-Meteo](https://open-meteo.com/) (CC BY 4.0).
- Not affiliated with Apple, Spotify, Samsung, Amazon or Dragon Touch. Product names are their owners' trademarks.

Code: [MIT](LICENSE).
