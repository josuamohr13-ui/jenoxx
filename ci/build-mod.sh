#!/usr/bin/env bash
# Baut die JenoXx-Mod fuer eine Minecraft-Version: build-mod.sh <mc> <version> <adresse>
set -euo pipefail
mc=$1; version=$2; site=$3; main_mc=${MAIN_MC:-1.21.4}
dir="client-mod-versions/$mc"; [ "$mc" = "$main_mc" ] && dir="client-mod"
[ -d "$dir" ] || { echo "::error::Ordner $dir fehlt"; exit 1; }
printf '# Adresse des JenoXx Friend Servers (wird beim Veroeffentlichen gesetzt)\n%s\n' "$site" \
  > "$dir/src/main/resources/assets/jenoxxclient/friend_server.txt"
mkdir -p out
( cd "$dir" && chmod +x gradlew && ${GRADLE:-./gradlew} build -x test --no-daemon --stacktrace -Pmod_version="$version" )
cp "$dir/build/libs/jenoxx-client-$version.jar" "out/jenoxx-client-$mc.jar"
echo "Fertig: out/jenoxx-client-$mc.jar"
