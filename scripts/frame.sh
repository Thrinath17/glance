#!/bin/zsh
# Build Glance, install it on the frame and (optionally) take a screenshot.
#   scripts/frame.sh            build + install + launch
#   scripts/frame.sh shot NAME  screenshot to private/shots/NAME.png
#   scripts/frame.sh phase P    force a phase (morning|day|gym|evening|night|auto)
#   scripts/frame.sh open X     open an overlay (music|tv|todos|agenda|photos|home)
#   scripts/frame.sh earth      push the Earth textures (once per frame)
set -e
ROOT=${0:A:h:h}
D=${FRAME:?set FRAME to your frame, e.g. FRAME=192.168.1.50:5555}
export JAVA_HOME=/opt/homebrew/opt/openjdk@21 ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
adb connect $D >/dev/null 2>&1 || true
case "$1" in
  shot) mkdir -p $ROOT/private/shots; adb -s $D shell screencap -p /sdcard/s.png; adb -s $D pull /sdcard/s.png $ROOT/private/shots/${2:-shot}.png >/dev/null; echo $ROOT/private/shots/${2:-shot}.png ;;
  phase) adb -s $D shell am start -n dev.glance/.MainActivity --es phase $2 >/dev/null ;;
  open) adb -s $D shell am start -n dev.glance/.MainActivity --es open $2 >/dev/null ;;
  earth) adb -s $D shell mkdir -p /sdcard/Android/data/dev.glance/files/earth
     adb -s $D push $ROOT/frame-setup/earth/day.jpg $ROOT/frame-setup/earth/night.jpg $ROOT/frame-setup/earth/clouds.jpg /sdcard/Android/data/dev.glance/files/earth/ ;;
  *) (cd $ROOT/app && ./gradlew -q assembleDebug 2>&1 | grep -E "error:|FAILED" || true)
     adb -s $D install -r $ROOT/app/app/build/outputs/apk/debug/app-debug.apk | tail -1
     adb -s $D shell am start -n dev.glance/.MainActivity >/dev/null ;;
esac
