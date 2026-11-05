#!/usr/bin/env bash
# The iOS twin of tools/screenshots.sh: runs the iosAppUITests tour (iosApp/iosAppUITests/ScreenshotTests.swift) on a
# booted simulator once per variant and builds docs/screenshots/ios-<date>/index.html.
# Needs: the Firebase emulators (`firebase emulators:start --only auth,firestore`), xcodegen, a booted simulator.
# Usage: tools/screenshots_ios.sh [date-label]   (default: today, YYYY-MM-DD)
#   SIM=<udid> (default: the booted one)  SEED=0 to skip seeding the demo data  SKIP_RUN=1: only the gallery
set -euo pipefail
cd "$(dirname "$0")/.."

DATE="${1:-$(date +%F)}"
OUT="docs/screenshots/ios-$DATE"
SIM="${SIM:-booted}"
VARIANTS=(light dark largetext rtl)

if [ "${SKIP_RUN:-0}" != 1 ]; then
nc -z localhost 9099 2>/dev/null && nc -z localhost 8080 2>/dev/null || { echo "Start the emulators first: firebase emulators:start --only auth,firestore"; exit 1; }
python3 tools/seed_test_accounts.py >/dev/null   # demo/sara/ali/zara (password demo1234)
UDID=$(xcrun simctl list devices booted | sed -nE 's/.*\(([0-9A-F-]{36})\) \(Booted\).*/\1/p' | head -1)
[ "$SIM" = booted ] || UDID="$SIM"
[ -n "$UDID" ] || { echo "Boot a simulator first (xcrun simctl boot 'iPhone 17')"; exit 1; }

(cd iosApp && xcodegen >/dev/null)
DERIVED=iosApp/build/DerivedData
xcodebuild build-for-testing -project iosApp/iosApp.xcodeproj -scheme iosApp -configuration Debug \
  -destination "platform=iOS Simulator,id=$UDID" -derivedDataPath "$DERIVED" \
  -clonedSourcePackagesDirPath iosApp/build/SourcePackages -quiet

rm -rf "$OUT"; mkdir -p "$OUT"
ABS_OUT="$(pwd)/$OUT"
xcrun simctl status_bar "$UDID" override --time 9:41 --batteryState charged --batteryLevel 100 --cellularBars 4 --wifiBars 3
restore() { xcrun simctl ui "$UDID" appearance light; xcrun simctl ui "$UDID" content_size large; xcrun simctl status_bar "$UDID" clear; }
trap restore EXIT
# Seeded on every run: it is idempotent, and the first run can miss the friends while the user list is still loading.
for v in "${VARIANTS[@]}"; do
  xcrun simctl ui "$UDID" appearance "$([ "$v" = dark ] && echo dark || echo light)"
  xcrun simctl ui "$UDID" content_size "$([ "$v" = largetext ] && echo accessibility-extra-extra-extra-large || echo large)"
  echo "== $v"
  # TEST_RUNNER_* reaches the test process without the prefix.
  TEST_RUNNER_SCREENSHOT_DIR="$ABS_OUT" TEST_RUNNER_VARIANT="$v" TEST_RUNNER_SEED="${SEED:-1}" \
    xcodebuild test-without-building -project iosApp/iosApp.xcodeproj -scheme iosApp \
      -destination "platform=iOS Simulator,id=$UDID" -derivedDataPath "$DERIVED" \
      -only-testing:iosAppUITests/ScreenshotTests -quiet || echo "$v: the tour reported failures (failures.txt)"
done
fi

# The gallery (and the JPEG shrink over 15 MB): tools/screenshots.sh's, with these variants.
SKIP_RUN=1 VARIANTS="${VARIANTS[*]}" TITLE="OweOrbit iOS screenshots" \
  NOTE="Variants: light, dark, largetext (accessibility XXXL Dynamic Type), rtl (forced right-to-left). Click to enlarge." \
  tools/screenshots.sh "ios-$DATE"
