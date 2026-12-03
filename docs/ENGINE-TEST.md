# Engine test (2026-12-02, on the frame)

Same scene in each engine: Ken Burns on a full-screen layer, a crossfading second layer, five glass cards
sliding/fading on a 2.4 s loop, a ticking clock. 10 s measured after a 2 s warm-up.

| Engine | FPS | Frames > 20 ms | Worst frame | Memory (PSS) |
|---|---|---|---|---|
| Native views (hardware layers) | 60.0 | 0.0% | 17 ms | 7 MB |
| System WebView (Chromium ~30) | 58.1 | 4.1% | 50 ms | 22 MB |
| GeckoView 68 | 58.9 | 2.7% | 68 ms | 77 MB |

Web numbers are main-thread rAF timing, so real composited output is at best this good.

**Decision:** native shell and native screens. Only native holds 60 fps with zero dropped frames, at a
tenth of GeckoView's memory, and the APK stays small (important at ~150 KB/s Wi-Fi adb).
Benchmark source: `lab/bench/`.
