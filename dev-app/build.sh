#!/usr/bin/env bash
# Baut "Dev JenoXx.exe".   bash dev-app/build.sh <ziel.exe>
set -euo pipefail
cd "$(dirname "$0")"; out=$(realpath -m "$1"); b=$(mktemp -d)
cp main.go ../launcher/{window_windows,openurl_windows,shortcut_windows}.go "$b/"; cp ../launcher/assets/icon.ico "$b/"
printf 'module dev-jenoxx\n\ngo 1.22\n' > "$b/go.mod"
printf 'package main\n\nvar windowClosed = make(chan bool)\n' > "$b/closed.go"
# Ende des Fensters = Ende des Programms
sed -i 's/^\(\t\tprocPostQuitMessage.Call(0)\)\r\?$/\1\n\t\tclose(windowClosed)/' "$b/window_windows.go"
mkdir "$b/syso"; sed 's/"JenoXx Client Launcher for Minecraft"/"Dev JenoXx: team dashboard"/; s/product     = "JenoXx Client"/product     = "Dev JenoXx"/; s/"JenoXxClient.exe"/"DevJenoXx.exe"/; s/"JenoXxClient"/"DevJenoXx"/; s/JenoXx.Client.Launcher/JenoXx.Dev/; s/JenoXx Client Launcher for Minecraft/Dev JenoXx/' ../launcher/tools/syso/main.go > "$b/syso/main.go"
cd "$b"; go run ./syso icon.ico rsrc_windows_amd64.syso; rm -r syso
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath -ldflags="-s -w -H=windowsgui" -o "$out" .
rm -rf "$b"; ls -la "$out"
