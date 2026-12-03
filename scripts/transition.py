#!/usr/bin/env python3
"""Analyse one tap-driven transition from `dumpsys SurfaceFlinger --latency` (stdin). argv[1] = label.
Splits frames into runs at idle gaps (>100 ms) and reports the first run that is a transition
(>= 8 frames, median interval < 25 ms, so the 30 fps ambient drift is skipped)."""
import sys
label = sys.argv[1]
rows = [l.split() for l in sys.stdin.read().strip().splitlines()[1:]]
ts = sorted(int(r[1]) / 1e6 for r in rows if len(r) == 3 and r[1] != '0' and int(r[1]) < 2**62)
d = [b - a for a, b in zip(ts, ts[1:])]
runs, cur, prev = [], [], None
for x in d:
    if x > 100:
        if cur: runs.append((prev, cur))
        cur, prev = [], x
    else:
        cur.append(x)
if cur: runs.append((prev, cur))
pick = next(((g, r) for g, r in runs if len(r) >= 8 and sorted(r)[len(r) // 2] < 25), None)
if not pick:
    print(f"{label}: no transition found (runs: {[len(r) for _, r in runs]})"); sys.exit()
g, run = pick
run = run[:26]
lat = f"{g:.0f} ms" if g else "n/a"
print(f"{label}: tap-to-motion gap {lat}, {len(run)} frames at {1000*len(run)/sum(run):.0f} fps, worst {max(run):.0f} ms, {sum(1 for x in run if x > 20)} over 20 ms")
