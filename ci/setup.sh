#!/usr/bin/env bash
# Ermittelt Version, Webseiten-Adresse (Cloudflare) und die Liste der Minecraft-Versionen.
set -euo pipefail
out() { echo "$1=$2" >> "$GITHUB_OUTPUT"; }
fail() { echo "::error::$1"; printf '### Einrichtung fehlt\n\n%s\n' "$1" >> "$GITHUB_STEP_SUMMARY"; exit 1; }

# Version: launcher/version.txt (z. B. 1.0.0-beta) + laufende Nummer -> 1.0.0-beta.7
base=$(head -n1 launcher/version.txt | tr -d '\r[:space:]')
base=$(echo "$base" | sed -E 's/(-[A-Za-z]+)\.[0-9]+$/\1/')   # alte Form 1.0.0-beta.1 -> 1.0.0-beta
[ -n "$base" ] || base="1.0.0-beta"
version="$base.$GITHUB_RUN_NUMBER"
out version "$version"

# Minecraft-Versionen: client-mod (Hauptversion) + alle Ordner in client-mod-versions
main_mc=$(grep -E '^minecraft_version=' client-mod/gradle.properties | cut -d= -f2 | tr -d '\r[:space:]')
list=$( { echo "$main_mc"; ls client-mod-versions 2>/dev/null; } | sort -u -V | jq -R . | jq -sc .)
out mcs "$list"
out main_mc "$main_mc"

# Cloudflare
[ -n "${CLOUDFLARE_API_TOKEN:-}" ] || fail "Das GitHub-Secret CLOUDFLARE_API_TOKEN fehlt. Siehe ANLEITUNG.txt, Schritt 1."
api() { curl -sS -H "Authorization: Bearer $CLOUDFLARE_API_TOKEN" -H "Content-Type: application/json" "https://api.cloudflare.com/client/v4$@"; }
acc="${CLOUDFLARE_ACCOUNT_ID:-}"
if [ -z "$acc" ]; then
  acc=$(api /accounts | jq -r '.result[0].id // empty')
fi
[ -n "$acc" ] || fail "Mit dem Cloudflare-Token wurde kein Konto gefunden. Token mit der Vorlage \"Edit Cloudflare Workers\" neu erstellen."
out account "$acc"

if [ -n "${SITE_URL:-}" ]; then
  site="${SITE_URL%/}"
else
  sub=$(api "/accounts/$acc/workers/subdomain" | jq -r '.result.subdomain // empty')
  if [ -z "$sub" ]; then
    # Noch keine workers.dev-Adresse: einmalig anlegen
    owner=$(echo "${GITHUB_REPOSITORY_OWNER:-jenoxx}" | tr 'A-Z' 'a-z' | tr -c 'a-z0-9\n' '-' | sed 's/^-*//; s/-*$//')
    for name in "$owner" "$owner-jenoxx" "jenoxx-$owner-$RANDOM"; do
      sub=$(api "/accounts/$acc/workers/subdomain" -X PUT --data "{\"subdomain\":\"$name\"}" | jq -r '.result.subdomain // empty')
      [ -n "$sub" ] && break
    done
  fi
  [ -n "$sub" ] || fail "Keine workers.dev-Adresse. Bei Cloudflare einmal \"Workers & Pages\" oeffnen und dort eine Subdomain waehlen."
  # Gewuenschte Subdomain (Adresse https://client.jenoxx-client.workers.dev). Ist sie belegt, bleibt die bisherige.
  want="${WORKERS_SUBDOMAIN:-jenoxx-client}"
  if [ "$sub" != "$want" ]; then
    resp=$(api "/accounts/$acc/workers/subdomain" -X PUT --data "{\"subdomain\":\"$want\"}")
    new=$(echo "$resp" | jq -r '.result.subdomain // empty')
    if [ "$new" = "$want" ]; then
      echo "workers.dev-Subdomain geaendert: $sub -> $want"
      sub="$want"
    else
      echo "Cloudflare: $(echo "$resp" | jq -c '.errors // empty')"
      echo "::warning::Subdomain \"$want\" nicht verfuegbar - Adresse bleibt bei $sub.workers.dev"
      printf '### Hinweis\n\nDie Subdomain "%s" ist nicht verfuegbar, die Adresse bleibt %s.workers.dev.\n' "$want" "$sub" >> "$GITHUB_STEP_SUMMARY"
    fi
  fi
  worker=$(grep -E '^name *= *"' friend-server/wrangler.toml | head -n1 | sed -E 's/^name *= *"([^"]+)".*/\1/')
  site="https://${worker:-client}.$sub.workers.dev"
fi
out site "$site"
echo "Version $version, Adresse $site, Minecraft $list"
