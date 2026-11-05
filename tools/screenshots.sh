#!/usr/bin/env bash
# Captures every main screen x variant on the connected emulator and builds docs/screenshots/<date>/index.html.
# Usage: tools/screenshots.sh [date-label]   (default: today, YYYY-MM-DD)
set -euo pipefail
cd "$(dirname "$0")/.."

DATE="${1:-$(date +%F)}"
OUT="docs/screenshots/$DATE"
LOCK=/private/tmp/claude-501/splitwise-emulator.lock
PKG=app.oweorbit.android
REMOTE="/sdcard/Android/data/$PKG/files/screenshots"
# VARIANTS, TITLE and NOTE: tools/screenshots_ios.sh reuses the gallery (SKIP_RUN=1) with its own.
read -r -a VARIANTS <<< "${VARIANTS:-light dark rtl font200 w320}"
TITLE="${TITLE:-Splitwise screenshots}"
NOTE="${NOTE:-Variants: light, dark, rtl (right-to-left), font200 (font scale 2.0), w320 (320dp width). Click to enlarge.}"

if [ "${SKIP_RUN:-0}" != 1 ]; then  # SKIP_RUN=1: only rebuild the gallery from an existing folder
mkdir -p "$(dirname "$LOCK")"
until mkdir "$LOCK" 2>/dev/null; do echo "emulator busy ($(cat "$LOCK/owner" 2>/dev/null)); waiting 30s"; sleep 30; done
echo screenshots > "$LOCK/owner"
trap 'rm -rf "$LOCK"' EXIT

adb shell rm -rf "$REMOTE"
# leaveApksInstalled keeps the app (and its external files dir) alive after the run so we can pull.
./gradlew :app:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.package=com.example.splitwise.screenshots \
  -Pandroid.testInstrumentationRunnerArguments.screenshots=true \
  -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true

rm -rf "$OUT"; mkdir -p "$OUT"
adb pull "$REMOTE/." "$OUT/" >/dev/null
rm -rf "$LOCK"; trap - EXIT   # emulator no longer needed
fi

# Keep the committed gallery small: convert to 540px-wide JPEG when over 15 MB (macOS sips). SHRINK=0 to skip.
if [ "${SHRINK:-1}" = 1 ] && [ "$(du -sk "$OUT" | cut -f1)" -gt 15000 ] && command -v sips >/dev/null; then
  sips -s format jpeg -s formatOptions 70 --resampleWidth 540 "$OUT"/*.png --out "$OUT" >/dev/null && rm -f "$OUT"/*.png
fi

# ---- gallery: rows = screens, columns = variants ----
{
  cat <<HTML
<!doctype html><html><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>$TITLE</title>
<style>
body{font:14px system-ui,sans-serif;margin:16px;background:#f4f4f4;color:#111}
table{border-collapse:collapse}th,td{border:1px solid #ccc;padding:6px;vertical-align:top;background:#fff}
th{position:sticky;top:0;background:#eee;z-index:1}td.n{font-weight:600;white-space:nowrap}
img{width:180px;display:block;cursor:zoom-in}td.miss{color:#b00;text-align:center}
#big{display:none;position:fixed;inset:0;background:#000d;overflow:auto;cursor:zoom-out;z-index:9}
#big img{width:auto;max-width:none;margin:16px auto;cursor:zoom-out}
</style></head><body><h1>$TITLE</h1>
<p>$NOTE</p>
<table><tr><th>screen</th>
HTML
  for v in "${VARIANTS[@]}"; do echo "<th>$v</th>"; done; echo "</tr>"
  ls "$OUT" | sed -nE 's/^(.*)__[a-z0-9]+\.(png|jpg)$/\1/p' | sort -u | while read -r s; do
    echo "<tr><td class=n>$s</td>"
    for v in "${VARIANTS[@]}"; do
      f="${s}__${v}.png"; [ -f "$OUT/$f" ] || f="${s}__${v}.jpg"
      if [ -f "$OUT/$f" ]; then echo "<td><img loading=lazy src=\"$f\" alt=\"$f\"></td>"; else echo "<td class=miss>missing</td>"; fi
    done
    echo "</tr>"
  done
  cat <<'HTML'
</table><div id="big"><img></div>
<script>
const big=document.getElementById('big'),bi=big.querySelector('img');
document.querySelectorAll('td img').forEach(i=>i.onclick=()=>{bi.src=i.src;big.style.display='block'});
big.onclick=()=>big.style.display='none';
</script></body></html>
HTML
} > "$OUT/index.html"

echo "$(ls "$OUT" | grep -cE "png|jpg" | tr -d ' ') screenshots, $(du -sh "$OUT" | cut -f1) -> $OUT/index.html"
[ -f "$OUT/failures.txt" ] && { echo "Steps that failed (variant, step, reason):"; cat "$OUT/failures.txt"; } || true
