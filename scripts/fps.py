#!/usr/bin/env python3
"""Frame pacing of the Glance window during one transition.
stdin: `dumpsys SurfaceFlinger --latency <window>`; argv: label, t0 (device uptime s at the tap), window s."""
import sys
label, t0, win = sys.argv[1], float(sys.argv[2]), float(sys.argv[3]) if len(sys.argv) > 3 else 0.6
rows = [l.split() for l in sys.stdin.read().strip().splitlines()[1:]]
ts = sorted(int(r[1]) / 1e9 for r in rows if len(r) == 3 and r[1] != '0' and int(r[1]) < 2**62)
ts = [t for t in ts if t0 <= t <= t0 + win]
d = [(b - a) * 1000 for a, b in zip(ts, ts[1:])]
if not d: print(f"{label}: no frames in window"); sys.exit()
first = (ts[0] - t0) * 1000
print(f"{label}: {len(ts)} frames in {win*1000:.0f} ms (first after {first:.0f} ms), worst {max(d):.0f} ms, {sum(1 for x in d if x > 20)} over 20 ms, {1000*len(d)/sum(d):.0f} fps")
