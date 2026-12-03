#!/bin/zsh
# Point the frame at your cloud feed and Mac hub, and (optionally) your TVs. Run once after installing.
#   FRAME=192.168.1.50:5555 FEED_URL=https://us-central1-<project>.cloudfunctions.net KEY=<cloud key> \
#   HUB_URL=http://<mac-ip>:8787 [HUB_KEY=dev-key] [SAMSUNG_IP=… SAMSUNG_MAC=… FIRETV_IP=…] scripts/configure-frame.sh
set -e
: ${FRAME:?set FRAME, e.g. 192.168.1.50:5555}
args=()
for pair in feedUrl:FEED_URL key:KEY hubUrl:HUB_URL hubKey:HUB_KEY samsungIp:SAMSUNG_IP samsungMac:SAMSUNG_MAC fireTvIp:FIRETV_IP; do
  k=${pair%%:*}; v=${(P)${pair#*:}}
  [ -n "$v" ] && args+=(--es $k "$v")
done
adb connect $FRAME >/dev/null 2>&1 || true
adb -s $FRAME shell am broadcast -a dev.glance.CONFIG -n dev.glance/.ConfigReceiver "${args[@]}"
adb -s $FRAME shell am force-stop dev.glance
adb -s $FRAME shell am start -n dev.glance/.MainActivity >/dev/null
echo "Frame configured."
