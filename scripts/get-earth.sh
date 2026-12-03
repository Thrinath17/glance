#!/bin/zsh
# Downloads the Earth textures (Solar System Scope, CC BY 4.0, based on NASA imagery), scales them to
# 4096×2048 with sips (macOS) and pushes them to the frame (FRAME=…). They're not in the repo (6 MB).
set -e
ROOT=${0:A:h:h}; E=$ROOT/frame-setup/earth; T=$(mktemp -d); mkdir -p $E
for f in 8k_earth_daymap:day 8k_earth_nightmap:night 8k_earth_clouds:clouds; do
  curl -fsSL -o $T/${f%%:*}.jpg https://www.solarsystemscope.com/textures/download/${f%%:*}.jpg
  sips -z 2048 4096 -s format jpeg -s formatOptions 86 $T/${f%%:*}.jpg --out $E/${f#*:}.jpg >/dev/null
done
rm -rf $T; ls -la $E
[ -n "$FRAME" ] && $ROOT/scripts/frame.sh earth || echo "Set FRAME and run: scripts/frame.sh earth"
