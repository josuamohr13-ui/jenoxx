#!/usr/bin/env bash
# unix-launcher.sh linux|mac: Launcher fuer Linux (tar.gz) oder Mac (zip mit der App) nach systems/.
# Der Mac-Teil laeuft nur auf einem Mac (Symbol und Signatur). Vorher ci/launcher-src.sh ausfuehren.
set -euo pipefail
root=$(pwd); version=$(cat launcher/version.txt); out="$root/systems"; mkdir -p "$out"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
build() { ( cd launcher && CGO_ENABLED=0 GOOS=$1 GOARCH=$2 go build -trimpath -ldflags="-s -w" -o "$3" . ); }
if [ "$1" = linux ]; then
  build linux amd64 "$tmp/JenoXxClient"
  chmod 755 "$tmp/JenoXxClient"
  tar -C "$tmp" -czf "$out/linux-amd64.tar.gz" JenoXxClient
  ls -l "$out"; exit
fi
mkdir "$tmp/i.iconset"
for s in 16 32 128 256; do
  sips -z $s $s launcher/ui/icon.png --out "$tmp/i.iconset/icon_${s}x$s.png" > /dev/null
  sips -z $((s*2)) $((s*2)) launcher/ui/icon.png --out "$tmp/i.iconset/icon_${s}x$s@2x.png" > /dev/null
done
iconutil -c icns "$tmp/i.iconset" -o "$tmp/icon.icns"
for arch in arm64 amd64; do
  app="$tmp/$arch/JenoXx Client.app"; mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
  build darwin $arch "$app/Contents/MacOS/JenoXxClient"
  cp "$tmp/icon.icns" "$app/Contents/Resources/icon.icns"
  # LSUIElement: Das Fenster gehoert dem Browser, ein eigenes Dock-Symbol wuerde nur huepfen.
  cat > "$app/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>JenoXx Client</string>
<key>CFBundleDisplayName</key><string>JenoXx Client</string>
<key>CFBundleIdentifier</key><string>dev.jenoxx.client</string>
<key>CFBundleExecutable</key><string>JenoXxClient</string>
<key>CFBundleIconFile</key><string>icon</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>${version%%-*}</string>
<key>CFBundleVersion</key><string>${version##*.}</string>
<key>LSMinimumSystemVersion</key><string>11.0</string>
<key>LSUIElement</key><true/>
<key>NSMicrophoneUsageDescription</key><string>Fuer Sprach-Chat im Spiel</string>
</dict></plist>
PLIST
  codesign --force --sign - "$app"   # ohne Apple-Konto: gueltig, aber "nicht verifizierter Entwickler"
  codesign --verify --strict "$app"
  ditto -c -k --keepParent "$app" "$out/darwin-$arch.zip"
done
ls -l "$out"
