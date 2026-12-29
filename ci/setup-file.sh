#!/usr/bin/env bash
# setup-file.sh <adresse> <version> <neue exe> <public-ordner>
# Datei fuer den Download auf der Webseite. Sie bleibt ueber viele Releases Byte fuer Byte gleich, damit Windows
# (SmartScreen) und Virenscanner sie kennenlernen: Eine Datei, die bei jedem Update neu und unbekannt ist, wird immer
# wieder gemeldet. Der Launcher darin aktualisiert sich beim ersten Start selbst.
# Neue Datei veroeffentlichen: Zahl in ci/setup-rev.txt erhoehen.
set -euo pipefail
site=$1; version=$2; exe=$3; out=$4/setup
rev=$(tr -dc 0-9 < "$(dirname "$0")/setup-rev.txt")
mkdir -p "$out"; tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
get() { node -p 'JSON.parse(require("fs").readFileSync(0,"utf8"))[process.argv[1]]' "$1" < "$tmp/setup.json"; }
code=$(curl -sS -m 30 --retry ${SETUP_RETRY:-4} --retry-all-errors -o "$tmp/setup.json" -w '%{http_code}' "$site/setup/setup.json?t=$RANDOM") || code=000
case "$code" in
  200) old=$(get rev);;
  404) old=0;;
  *) echo "Setup: Server antwortet nicht ($code)"; exit 1;;
esac
if [ "$old" = "$rev" ]; then
  curl -fsS -m 180 --retry 4 --retry-all-errors -o "$out/JenoXxClient.exe" "$site/setup/JenoXxClient.exe"
  want=$(get sha256); got=$(sha256sum "$out/JenoXxClient.exe" | cut -d' ' -f1)
  [ "$want" = "$got" ] || { echo "Setup: Pruefsumme stimmt nicht"; exit 1; }
  cp "$tmp/setup.json" "$out/setup.json"
  echo "Setup: unveraendert (Datei $rev, $got)"
else
  cp "$exe" "$out/JenoXxClient.exe"
  node -e 'const [rev,version,sha256,size]=process.argv.slice(1);console.log(JSON.stringify({rev:+rev,version,sha256,size:+size}))' \
    "$rev" "$version" "$(sha256sum "$exe" | cut -d' ' -f1)" "$(stat -c %s "$exe")" > "$out/setup.json"
  echo "Setup: neue Datei $rev aus $version"
fi
