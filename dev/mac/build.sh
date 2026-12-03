#!/bin/zsh
# Builds the Mac hub's helpers: eventkit (Reminders + Calendar), mapsnap (unused now, kept), and the
# "Glance Photos" app (iCloud Photos favourites). Photos access only works from an app bundle that declares
# NSPhotoLibraryUsageDescription; a bare command-line tool is denied silently. macOS asks you once.
set -e
cd ${0:A:h}
swiftc -O eventkit.swift -o eventkit
swiftc -O mapsnap.swift -o mapsnap
swiftc -O photos.swift -o photos
A="Glance Photos.app"; rm -rf "$A"; mkdir -p "$A/Contents/MacOS"; cp photos "$A/Contents/MacOS/glance-photos"
cat > "$A/Contents/Info.plist" <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
  <key>CFBundleIdentifier</key><string>dev.glance.photos</string>
  <key>CFBundleName</key><string>Glance Photos</string>
  <key>CFBundleExecutable</key><string>glance-photos</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleVersion</key><string>1</string>
  <key>LSMinimumSystemVersion</key><string>13.0</string>
  <key>LSUIElement</key><true/>
  <key>NSPhotoLibraryUsageDescription</key><string>Glance shows your favourite photos on your frame.</string>
</dict></plist>
PLIST
codesign --force --deep -s - "$A"
echo "Built eventkit, mapsnap, Glance Photos.app"
