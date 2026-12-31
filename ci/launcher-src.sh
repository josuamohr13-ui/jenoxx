#!/usr/bin/env bash
# launcher-src.sh <version> <adresse>: legt Mod, Quellcode, Version und Update-Adresse in den Launcher (vor go build).
set -euo pipefail
version=$1; site=$2; main_mc=${MAIN_MC:-1.21.4}; root=$(pwd)
cd launcher
rm -f payload/*.jar
cp "$root/jars/jenoxx-client-$main_mc.jar" "payload/jenoxx-client-$version.jar"
printf '# Adresse des JenoXx Friend Servers (wird beim Veroeffentlichen gesetzt)\n%s\n' "$site" \
  > "$root/client-mod/src/main/resources/assets/jenoxxclient/friend_server.txt"
rm -rf modsrc && mkdir modsrc && touch modsrc/.keep
cp "$root"/client-mod/{build.gradle,gradle.properties,settings.gradle} modsrc/
cp -r "$root/client-mod/src" modsrc/src
# Bilder, Toene und Schriften stecken schon in der eingebauten Jar (launcher/build.go holt sie von dort)
find modsrc/src/main/resources/assets/jenoxxclient -type f \( -name "*.png" -o -name "*.ogg" -o -name "*.ttf" \) -delete
sed -i.bak "s/^mod_version=.*/mod_version=$version/" modsrc/gradle.properties && rm modsrc/gradle.properties.bak
# Als ZIP: Go legt eingebettete Dateien sonst unkomprimiert in die EXE
rm -f src.zip
(cd modsrc && zip -q -X -D -r ../src.zip . -x .keep)
rm -rf modsrc && mkdir modsrc && mv src.zip modsrc/src.zip
echo "$version" > version.txt
go run ./tools/release prepare "$site"
