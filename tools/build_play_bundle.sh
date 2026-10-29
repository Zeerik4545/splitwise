#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."
KEYSTORE="$PWD/.secrets/oweorbit-upload.jks"
SERVICE="OweOrbit Play Upload Key"

[ -f "$KEYSTORE" ] || { echo "Missing $KEYSTORE" >&2; exit 1; }
PASSWORD="$(security find-generic-password -a "$USER" -s "$SERVICE" -w 2>/dev/null)" || {
  echo "Missing the $SERVICE password in macOS Keychain" >&2
  exit 1
}

export PLAY_UPLOAD_KEYSTORE="$KEYSTORE"
export PLAY_UPLOAD_KEYSTORE_PASSWORD="$PASSWORD"
export PLAY_UPLOAD_KEY_ALIAS=oweorbitUpload
export PLAY_UPLOAD_KEY_PASSWORD="$PASSWORD"

./gradlew :app:bundleRelease
AAB="app/build/outputs/bundle/release/app-release.aab"
jarsigner -verify "$AAB" >/dev/null

echo "Signed Play bundle: $AAB"
keytool -list -v -keystore "$KEYSTORE" -storepass "$PASSWORD" -alias oweorbitUpload 2>/dev/null | rg 'Alias name:|SHA1:|SHA256:'
