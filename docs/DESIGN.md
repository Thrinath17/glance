# Glance design rules

Glance is a bedroom display read from across the room. Every screen answers "what matters right now" in one look, then gets out of the way. These rules are the single source for the frame app (`app/`). Tokens live in `app/src/main/java/dev/glance/ui/Theme.java`; nothing else writes a raw colour, size or duration.

## 1. Principles
1. **One look.** The most important line on a screen is readable from 3 m: ≥ 44 px, high contrast.
2. **Calm by default, alive on purpose.** Ambient motion is slow (20–60 s loops). Fast motion only answers a touch.
3. **Dark first.** A bedroom at night is dark: true black backgrounds, light type, no white panels ever.
4. **Context, not apps.** The home screen changes with the time of day (phase); overlays are one tap away and close themselves.
5. **Zero chores.** No settings on the frame, no sign-in, no error dialogs. Problems show as one quiet dot.

## 2. Canvas
1280 × 800 px landscape, 160 dpi (1 dp = 1 px). Outer margin 56. 8 px grid. Two columns on home: left 600 (time, date, weather), right 520 (context cards), 48 gutter.

## 3. Colour
| Token | Value | Use |
|---|---|---|
| `BG` | #050608 | Base background |
| `TEXT` | #F4F3F7 | Primary text |
| `TEXT_2` | TEXT @ 62% | Secondary text, labels |
| `TEXT_3` | TEXT @ 38% | Tertiary, hints, inactive icons |
| `GLASS` | white @ 7% | Card fill |
| `GLASS_EDGE` | white @ 10%, 1 px | Card border (top edge brighter @ 16%: the "glass" highlight) |
| `GLASS_PRESSED` | white @ 12% | Pressed card |
| `SCRIM` | #000 @ 72% | Behind overlays |
| `NIGHT` | #FF9A4D | Night clock (warm amber, never blue light at night) |
| `GOOD` / `WARN` | #4BE38A / #FFB547 | Done states / overdue, late |

**Backdrop: live Earth.** No gradients. A photoreal globe (Blue Marble day, Black Marble city lights,
clouds) over a sparse starfield, lit by the real sun for the current time, rendered every 5 minutes
(`EarthRenderer`). It sits lower right, partly off-screen, with the home location in view. Night
hides it entirely (pure black, bedroom). Preview other times: `adb shell am start -n dev.glance/.MainActivity --es earthHours 13`.

Cards are **dark glass**: a 55% smoked base (`GLASS_BASE`) + 6% white + the 1 px edge, so white type stays
readable over the bright day side.

**Phase accents** (labels, rings, ticks; the backdrop no longer changes with phase):

| Phase | Blob A | Blob B | Accent |
|---|---|---|---|
| morning | #FF8A5C | #7A5CFF | #FFB08A |
| day | #2E8BFF | #22D3B6 | #6CC4FF |
| gym | #FF4D2E | #FFB02E | #FF7A45 |
| evening | #8A4DFF | #FF4D8D | #C59BFF |
| night | #3A1C08 | #120A04 | #FF9A4D |

(The A/B colours are legacy from the gradient backdrop and unused.)

## 4. Type (Roboto, built into the frame)
| Token | Face | Size | Use |
|---|---|---|---|
| `CLOCK` | sans-serif-thin | 208 | Home clock |
| `DISPLAY` | sans-serif-light | 56 | Overlay titles, gym hero |
| `TITLE` | sans-serif-light | 34 | Card main line |
| `BODY` | sans-serif | 22 | Card body |
| `LABEL` | sans-serif-medium | 14, caps, +0.12 em | Card eyebrows |
| `META` | sans-serif | 18 | Times, artists, small meta |
Minimum size on any screen: 14. Numbers that tick use tabular figures (Roboto default lining).

## 5. Shape
Card radius 28 · button radius 999 (pills/circles) · art radius 20 · dock radius 999. Borders 1 px only.

## 6. Motion
| Token | Value | Use |
|---|---|---|
| `EASE` | cubic-bezier(0.2, 0.8, 0.2, 1) | Everything that enters or answers touch |
| `EASE_INOUT` | cubic-bezier(0.45, 0, 0.25, 1) | Ambient drift, crossfades |
| `T_PRESS` | 120 ms | Press scale 0.97 |
| `T_FAST` | 240 ms | Digit roll, small fades |
| `T_BASE` | 420 ms | Card enter/exit, overlay open |
| `T_SLOW` | 900 ms | Phase change crossfade |
| `STAGGER` | 60 ms | Between cards entering |

Rules:
- Animate only `alpha`, `translation`, `scale`, `rotation`. Never width/height/layout.
- Use a hardware layer for the duration of an animation (`withLayer()`), then drop it.
- Enter = fade 0→1 + rise 24 px. Exit = fade + sink 12 px, 70% of enter time.
- Overlays open with scrim fade + panel scale 0.96→1; close in reverse.
- Clock minutes roll vertically (old digit up and out, new digit in from below).
- No blur at runtime (Mali-400). Album-art backgrounds are pre-blurred once per track by downscaling.
- Target: 60 fps; never below 45 fps on the frame (checked with the frame benchmark).

## 7. Home by phase
| Phase | When | Right column (top → bottom) |
|---|---|---|
| morning | quiet end → +2.5 h | Gym today · Next event · To-dos |
| day | until 17:00 | Next event (countdown) · To-dos · Now playing* |
| gym | gym time −45 min → +60 min, training day, not arrived | Gym hero · Now playing* |
| evening | 17:00 → quiet start | Now playing* · To-dos · Tomorrow |
| night | quiet hours | Clock only, `NIGHT` colour, backlight minimum |
*only when something is playing.

## 8. Bedroom behaviour
- **Night mode, 21:00–06:30:** the whole interface (home, dock, overlays) renders red on true black through one
  colour-matrix layer paint (`Theme.redPaint`): brightness → red, translucent text made more opaque so secondary
  lines stay legible. The Earth is hidden, backlight dims to 10%. Views that carry the filter never use
  `withLayer()` (it would drop the layer paint). Preview: `adb shell am start -n dev.glance/.MainActivity --es red on` (`auto` to undo).
- Quiet hours (22:30–06:30): no sound, red home stays, minimum backlight. Room dark (light sensor < 3 lux) for 30 s → backlight off. A touch wakes for 15 s.
- Sunrise: 30 min before wake time, backlight ramps from minimum to day level with the morning palette.
- Spoken nudges (gym, to-dos) only outside quiet hours, at most once per 30 min.

## 9. Overlays
Music, TV, To-dos, Agenda. Full screen over `SCRIM`, close with the ✕ (top right, 64 px target), a tap on the scrim, or after 30 s idle. All touch targets ≥ 64 px.

## 10. Dock
A pill bottom-centre (Home · Music · TV · Photos) that rises on any touch of the home screen and hides after 6 s.

## 11. News (The Daily Glance)
- A dark newspaper: `PAPER` #0F0E0C, warm ink #F2EDE3, one accent #E9B872 for sources and the timer line. Headlines and
  article text in the built-in serif; everything else Inter. Hairline rules separate stories; no cards.
- One lead (picture, 31 px headline, 2–4 lines) and four briefs (20 px headline up to 2 lines, summary 2–3 lines).
- Held in two hands, so nothing to tap sits at the top: tabs run along the bottom, and the corners hold previous (left), pause
  and next (right). In an article the corners are Back and Next story.
- Sports and Entertainment label each story with its topic.
- The line over the active tab fills over 3 minutes, then the next tab opens. Pause stops it until Resume or the next morning;
  choosing a tab restarts the 3 minutes; reading an article holds it.
- 7–9 AM News is the resting page: it opens by itself after 20 s without a touch, and other pages return to it after 90 s. The
  slideshow waits until 9. An open article is left alone for 10 minutes. With no fresh news the frame behaves as usual.
