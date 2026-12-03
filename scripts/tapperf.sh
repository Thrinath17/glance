#!/bin/zsh
# Real-touch transition test on the frame (needs the day phase with music playing).
D=${FRAME:?set FRAME to your frame, e.g. FRAME=192.168.1.50:5555}; R=${0:A:h}
A(){ adb -s $D shell "$@"; }
step() { A 'dumpsys SurfaceFlinger --latency-clear' >/dev/null; A "input tap $2 $3"; sleep 1.4
  A 'dumpsys SurfaceFlinger --latency "dev.glance/dev.glance.MainActivity"' | python3 $R/transition.py "$1"; sleep 1.5; }
A "input tap 640 400"; sleep 7.5
step "open music (card)" 930 560
step "close music (x)  " 1208 72
A "input tap 640 400"; sleep 0.8
step "open tv (dock)   " 640 724
step "close tv (x)     " 1208 72
