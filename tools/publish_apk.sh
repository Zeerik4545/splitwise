#!/bin/sh
# Builds the release APK, publishes it at https://splitwise-app.tahirniacci009.workers.dev/splitwise.apk (a Cloudflare
# Worker serving static files: free, no bandwidth cap) and keeps a dated copy in ~/Downloads. The pages on
# splitwise-9d8c08.web.app link there until the app is on Google Play. Needs `npx wrangler login` (run from relay/) once.
set -e
cd "$(dirname "$0")/.."
./gradlew -q :app:assembleRelease
apk=app/build/outputs/apk/release/app-release.apk
# ponytail: Workers static assets serve files up to 25 MiB; past that, move the APK to R2 (or turn on R8 to shrink it).
[ "$(wc -c < "$apk")" -lt 26214400 ] || { echo "APK is over Cloudflare's 25 MiB per-file limit" >&2; exit 1; }
out=$(mktemp -d)
cp "$apk" "$out/splitwise.apk"
printf '/splitwise.apk\n  Content-Type: application/vnd.android.package-archive\n  Content-Disposition: attachment; filename="Splitwise.apk"\n  Cache-Control: no-cache\n' > "$out/_headers"
printf '<!doctype html><meta http-equiv="refresh" content="0;url=https://splitwise-9d8c08.web.app">\n' > "$out/index.html"
# From the APK's folder: in relay/ wrangler would pick up the relay's own config.
wrangler="$PWD/relay/node_modules/.bin/wrangler"
(cd "$out" && "$wrangler" deploy --name splitwise-app --assets . --compatibility-date 2026-10-01)
cp "$apk" "$HOME/Downloads/Splitwise-$(date +%F).apk"
rm -r "$out"
