#!/usr/bin/env bash
# Test-Version fuer den Besitzer: test-release.sh <version> <test-adresse>  (Mod-Jars in jars/)
# Kommt auf einen eigenen Server mit eigenem Speicher; am echten Server und an der Webseite aendert sich nichts.
set -euo pipefail
version=$1; site=$2; root=$(pwd)
case "$site" in https://*-test.*) ;; *) echo "::error::$site ist nicht der Test-Server"; exit 1;; esac
pub="$root/friend-server/public"
rm -rf "$pub" dist; mkdir -p "$pub" dist
bash ci/launcher-src.sh "$version" "$site"
cd launcher
go test ./...
CGO_ENABLED=0 GOOS=windows GOARCH=amd64 go build -trimpath -ldflags="-s -w -H=windowsgui" -o "$root/dist/JenoXxClient.exe" .
size=$(stat -c %s "$root/dist/JenoXxClient.exe")
[ "$size" -le $((25 * 1024 * 1024)) ] || { echo "Launcher ist zu gross fuer Cloudflare (hoechstens 25 MiB)"; exit 1; }
go run ./tools/release publish "$pub" "$site" "$version" "$(printf '%s\n' "${NOTES:-}" | head -n1)" "$root/dist/JenoXxClient.exe" "$root/jars"
cd "$root"
cp -r website/. "$pub/"
mods=$(node ci/site-mods.js "$root" "$pub")
sed -i "s/__MOD_COUNT__/$mods/g" "$pub/index.html"
# Suchmaschinen sollen den Test-Server nicht zeigen
printf '/*\n  X-Robots-Tag: noindex, nofollow\n' >> "$pub/_headers"
printf 'User-agent: *\nDisallow: /\n' > "$pub/robots.txt"
node ci/test-config.js friend-server/wrangler.toml friend-server/wrangler-test.toml
cd friend-server
npx --yes wrangler@4 deploy --config wrangler-test.toml ${DISCORD_APP:+--var DISCORD_APP_ID:$DISCORD_APP} ${DRY_RUN:+--dry-run --outdir "$root/dist/worker"}
echo "Test-Version $version: $site"
