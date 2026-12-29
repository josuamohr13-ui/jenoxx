#!/usr/bin/env bash
# Baut den Launcher, erzeugt die Update-Dateien und laedt alles zu Cloudflare hoch.
# release.sh <version> <adresse>   (Notizen in $NOTES, Mod-Jars in jars/)
set -euo pipefail
version=$1; site=$2; main_mc=${MAIN_MC:-1.21.4}
channel=$(jq -r 'if .channel == "stable" then "stable" else "beta" end' release-config.json 2>/dev/null || echo beta)
root=$(pwd)
NOTES=$(printf '%s\n' "${NOTES:-}" | head -n1 | sed 's/\[skip ci\]//I; s/^[[:space:]]*//; s/[[:space:]]*$//')
pub="$root/friend-server/public"
rm -rf "$pub" dist; mkdir -p "$pub" dist

# Launcher: eingebaute Mod + Quellcode + Version
cd launcher
rm -f payload/*.jar
cp "$root/jars/jenoxx-client-$main_mc.jar" "payload/jenoxx-client-$version.jar"
printf '# Adresse des JenoXx Friend Servers (wird beim Veroeffentlichen gesetzt)\n%s\n' "$site" \
  > "$root/client-mod/src/main/resources/assets/jenoxxclient/friend_server.txt"
rm -rf modsrc && mkdir modsrc && touch modsrc/.keep
cp "$root"/client-mod/{build.gradle,gradle.properties,settings.gradle} modsrc/
cp -r "$root/client-mod/src" modsrc/src
# Vorschaubilder stecken schon in der eingebauten Jar (launcher/build.go holt sie von dort)
rm -rf modsrc/src/main/resources/assets/jenoxxclient/textures/cosmetic_thumbs
sed -i "s/^mod_version=.*/mod_version=$version/" modsrc/gradle.properties
echo "$version" > version.txt
go run ./tools/release prepare "$site"
go test ./...
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath -ldflags="-s -w -H=windowsgui" -o "$root/dist/JenoXxClient.exe" .
size=$(stat -c %s "$root/dist/JenoXxClient.exe")
echo "Launcher: $((size / 1024)) KiB"
[ "$size" -le $((25 * 1024 * 1024)) ] || { echo "Launcher ist zu gross fuer Cloudflare (hoechstens 25 MiB)"; exit 1; }
go run ./tools/release publish "$pub" "$site" "$version" "${NOTES:-}" "$root/dist/JenoXxClient.exe" "$root/jars"
cd "$root"
bash ci/setup-file.sh "$site" "$version" "$root/dist/JenoXxClient.exe" "$pub"

# Webseite dazu und alles hochladen
cp -r website/. "$pub/"
# Mod-Liste und Anzahl fuer die Webseite: alle Module, die im Mod-Menue erscheinen
mods=$(node "$root/ci/site-mods.js" "$root" "$pub")
sed -i "s/__MOD_COUNT__/$mods/g" "$pub/index.html"
echo "Mods auf der Webseite: $mods"
sed -i "s/__DATE__/$(date -u +%F)/g" "$pub/sitemap.xml"
cd friend-server
if [ -n "${DRY_RUN:-}" ]; then npx --yes wrangler@4 deploy --dry-run --outdir "$root/dist/worker"; else npx --yes wrangler@4 deploy; fi

# Schluessel fuer Shop (Stripe), Discord und CurseForge aus den GitHub-Secrets an den Worker geben.
# Nur gesetzte Werte; sie landen nie im Code, in der EXE oder im Log.
if [ -z "${DRY_RUN:-}" ]; then
  node "$root/ci/secrets.js" "$root/dist/secrets.json"
  if [ "$(cat "$root/dist/secrets.json")" != "{}" ]; then
    npx --yes wrangler@4 secret bulk "$root/dist/secrets.json"
  fi
  rm -f "$root/dist/secrets.json"
  # Discord-Bot einrichten (friend-server/src/discord.js); ohne Schluessel passiert nichts
  for i in 1 2 3; do
    sleep 6
    bot=$(curl -s -m 40 "$site/discord/setup?json" || true)
    case "$bot" in *ready*|*no_token*|*invite*|*bad_token*) break;; esac
  done
  echo "Discord-Bot: $bot"
  # Suchmaschinen (Bing, DuckDuckGo, Yandex ...) sagen, dass es Neues gibt. Der Schluessel ist oeffentlich. Google liest sitemap.xml.
  key=$(cat "$root/website/indexnow.txt")
  for p in / /shop; do
    curl -s -m 20 -o /dev/null -w "IndexNow $p: %{http_code}\n" "https://api.indexnow.org/indexnow?url=$site$p&key=$key&keyLocation=$site/indexnow.txt" || true
  done
fi

{
  echo "## JenoXx $version ist online"
  echo
  echo "- Webseite: $site/"
  echo "- Download: $site/setup/JenoXxClient.exe"
  echo "- Was ist neu: ${NOTES:-(keine Notiz)}"
  echo
  echo "Spieler bekommen das Update beim naechsten Start des Launchers."
} >> "${GITHUB_STEP_SUMMARY:-/dev/null}"
