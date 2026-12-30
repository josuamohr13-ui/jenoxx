#!/usr/bin/env bash
# unix-launcher.sh linux|mac: Launcher fuer Linux (AppImage, tar.gz) oder Mac (DMG, zip mit der App) nach systems/.
# tar.gz und zip braucht auch das Selbst-Update. Der Mac-Teil laeuft nur auf einem Mac (Symbol, Signatur, DMG).
# Vorher ci/launcher-src.sh ausfuehren.
set -euo pipefail
root=$(pwd); version=$(cat launcher/version.txt); out="$root/systems"; mkdir -p "$out"
tmp=$(mktemp -d); trap 'rm -rf "$tmp"; rm -f "$root/launcher/payload/jenoxx-window"' EXIT
build() { ( cd launcher && CGO_ENABLED=0 GOOS=$1 GOARCH=$2 go build -trimpath -ldflags="-s -w" -o "$3" . ); }

if [ "$1" = linux ]; then
  # Eigenes Fenster (native/window_linux.c), steckt im Launcher. Ohne laeuft er im Browser-Fenster.
  for i in 1 2 3; do { sudo apt-get update -qq && sudo apt-get install -y -qq --no-install-recommends libgtk-3-dev libwebkit2gtk-4.1-dev squashfs-tools; } > /dev/null && break; sleep 10; done
  gcc -O2 -s -o launcher/payload/jenoxx-window launcher/native/window_linux.c $(pkg-config --cflags --libs gtk+-3.0 webkit2gtk-4.1)
  glibc=$(objdump -T launcher/payload/jenoxx-window | grep -o 'GLIBC_[0-9.]*' | sort -uV | tail -1)
  echo "Fenster: $(stat -c %s launcher/payload/jenoxx-window) Bytes, braucht $glibc"
  build linux amd64 "$tmp/JenoXxClient"
  chmod 755 "$tmp/JenoXxClient"
  tar -C "$tmp" -czf "$out/linux-amd64.tar.gz" JenoXxClient

  # AppImage = Startprogramm von AppImage.org (feste Fassung, geprueft) + gepackter Ordner
  d="$tmp/AppDir"; mkdir -p "$d/usr/bin"
  cp "$tmp/JenoXxClient" "$d/usr/bin/"; ln -s usr/bin/JenoXxClient "$d/AppRun"
  cp launcher/ui/icon.png "$d/jenoxx-client.png"; ln -s jenoxx-client.png "$d/.DirIcon"
  cat > "$d/jenoxx-client.desktop" <<DESKTOP
[Desktop Entry]
Type=Application
Name=JenoXx Client
Comment=Minecraft Launcher
Exec=JenoXxClient %u
Icon=jenoxx-client
Terminal=false
StartupWMClass=jenoxx-client
Categories=Game;
MimeType=x-scheme-handler/jenoxx;
X-AppImage-Version=$version
DESKTOP
  curl -fsSL --retry 4 -o "$tmp/runtime" https://github.com/AppImage/type2-runtime/releases/download/20251108/runtime-x86_64
  echo "2fca8b443c92510f1483a883f60061ad09b46b978b2631c807cd873a47ec260d  $tmp/runtime" | sha256sum -c -
  mksquashfs "$d" "$tmp/app.sq" -root-owned -noappend -quiet -no-progress -comp zstd -Xcompression-level 19 -b 1M
  cat "$tmp/runtime" "$tmp/app.sq" > "$out/linux-amd64.AppImage"; chmod 755 "$out/linux-amd64.AppImage"
  ls -l "$out"; exit
fi

mkdir "$tmp/i.iconset"
for s in 16 32 128 256; do
  sips -z $s $s launcher/ui/icon.png --out "$tmp/i.iconset/icon_${s}x$s.png" > /dev/null
  sips -z $((s*2)) $((s*2)) launcher/ui/icon.png --out "$tmp/i.iconset/icon_${s}x$s@2x.png" > /dev/null
done
iconutil -c icns "$tmp/i.iconset" -o "$tmp/icon.icns"
tiffutil -cathidpicheck launcher/native/dmg.png launcher/native/dmg@2x.png -out "$tmp/bg.tiff" > /dev/null

for arch in arm64 amd64; do
  app="$tmp/$arch/JenoXx Client.app"; mkdir -p "$app/Contents/MacOS" "$app/Contents/Resources"
  build darwin $arch "$app/Contents/MacOS/JenoXxClient"
  # Die App selbst: Fenster, Dock und Menue. Sie startet den Launcher daneben.
  clang -fobjc-arc -O2 -Wall -mmacosx-version-min=11.0 -arch ${arch/amd64/x86_64} -framework Cocoa -framework WebKit \
    -o "$app/Contents/MacOS/JenoXx" launcher/native/app_mac.m
  cp "$tmp/icon.icns" "$app/Contents/Resources/icon.icns"
  cat > "$app/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>CFBundleName</key><string>JenoXx Client</string>
<key>CFBundleDisplayName</key><string>JenoXx Client</string>
<key>CFBundleIdentifier</key><string>dev.jenoxx.client</string>
<key>CFBundleExecutable</key><string>JenoXx</string>
<key>CFBundleIconFile</key><string>icon</string>
<key>CFBundlePackageType</key><string>APPL</string>
<key>CFBundleShortVersionString</key><string>${version%%-*}</string>
<key>CFBundleVersion</key><string>${version##*.}</string>
<key>LSMinimumSystemVersion</key><string>11.0</string>
<key>LSApplicationCategoryType</key><string>public.app-category.games</string>
<key>NSHighResolutionCapable</key><true/>
<key>CFBundleURLTypes</key><array><dict>
<key>CFBundleURLName</key><string>JenoXx Client</string>
<key>CFBundleURLSchemes</key><array><string>jenoxx</string></array>
</dict></array>
<key>NSAppTransportSecurity</key><dict><key>NSAllowsLocalNetworking</key><true/><key>NSAllowsArbitraryLoadsInWebContent</key><true/></dict>
<key>NSMicrophoneUsageDescription</key><string>Für Sprach-Chat im Spiel. For voice chat in the game.</string>
<key>NSAppleEventsUsageDescription</key><string>Damit das Musik-Overlay zeigt, was gerade läuft. So the music overlay can show what is playing.</string>
</dict></plist>
PLIST
  codesign --force --sign - "$app/Contents/MacOS/JenoXxClient"
  codesign --force --sign - "$app"   # ohne Apple-Konto: gueltig, aber "nicht verifizierter Entwickler"
  codesign --verify --strict "$app"
  ditto -c -k --keepParent "$app" "$out/darwin-$arch.zip"

  # DMG: App und Ordner Programme nebeneinander, mit Hintergrundbild
  vol="JenoXx Client"; src="$tmp/dmg-$arch"; mkdir -p "$src/.background"
  cp -R "$app" "$src/"; ln -s /Applications "$src/Applications"; cp "$tmp/bg.tiff" "$src/.background/bg.tiff"
  hdiutil create -quiet -volname "$vol" -srcfolder "$src" -fs HFS+ -format UDRW -size $(( $(du -sm "$src" | cut -f1) + 12 ))m "$tmp/$arch.dmg"
  hdiutil attach -quiet -readwrite -noverify -noautoopen "$tmp/$arch.dmg"
  # Finder ordnet das Fenster an. Klappt das einmal nicht, geht das DMG trotzdem, nur schlichter.
  perl -e 'alarm 60; exec @ARGV' osascript > /dev/null <<'FINDER' || echo "DMG $arch: ohne Anordnung"
tell application "Finder"
  tell disk "JenoXx Client"
    open
    set w to container window
    set current view of w to icon view
    set toolbar visible of w to false
    set statusbar visible of w to false
    set bounds of w to {200, 140, 860, 588}
    set o to icon view options of w
    set arrangement of o to not arranged
    set icon size of o to 112
    set text size of o to 13
    set background picture of o to file ".background:bg.tiff"
    set position of item "JenoXx Client.app" of w to {176, 196}
    set position of item "Applications" of w to {484, 196}
    update without registering applications
    delay 2
    close
  end tell
end tell
FINDER
  sync; sleep 1
  [ -f "/Volumes/$vol/.DS_Store" ] && echo "DMG $arch: Anordnung gespeichert"
  # Der Finder haelt das Laufwerk manchmal noch kurz fest
  for i in 1 2 3 4 5; do hdiutil detach -quiet "/Volumes/$vol" $([ $i -gt 3 ] && echo -force) && break; sleep 2; done
  # Das Abbild selbst bleibt manchmal gesperrt, eine Kopie davon nicht. Zur Not ein schlichtes DMG ohne Anordnung.
  cp "$tmp/$arch.dmg" "$tmp/$arch-fertig.dmg"
  for i in 1 2 3 4; do hdiutil convert "$tmp/$arch-fertig.dmg" -format ULMO -ov -o "$out/darwin-$arch.dmg" > /dev/null && break; sleep 3; done
  [ -s "$out/darwin-$arch.dmg" ] || { echo "DMG $arch: schlicht"; hdiutil create -quiet -volname "$vol" -srcfolder "$src" -fs HFS+ -format ULMO -ov "$out/darwin-$arch.dmg"; }
  hdiutil verify -quiet "$out/darwin-$arch.dmg"
done
ls -l "$out"
