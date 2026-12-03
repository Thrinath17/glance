#!/bin/zsh
# Measure overlay open/close smoothness on the frame. Usage: scripts/perf.sh [overlays...]
D=${FRAME:?set FRAME to your frame, e.g. FRAME=192.168.1.50:5555}; R=${0:A:h}
A(){ adb -s $D shell "$@"; }
list=(${@:-tv music todos agenda}); [ $# -eq 0 ] && list=(tv music todos agenda); for o in $list; do
  for step in "$o" home; do
    A 'dumpsys SurfaceFlinger --latency-clear' >/dev/null
    t0=$(A 'cat /proc/uptime' | awk '{print $1}')
    A "am start -n dev.glance/.MainActivity --es open $step" >/dev/null
    sleep 1.6
    A 'dumpsys SurfaceFlinger --latency "dev.glance/dev.glance.MainActivity"' | python3 $R/fps.py "$([ $step = home ] && echo close || echo open) $o" $t0 1.0
    sleep 1.5
  done
done
