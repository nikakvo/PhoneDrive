#!/usr/bin/env bash
# Build a signed release APK of PhoneDrive and copy it to the Windows Download folder
# as PhoneDrive-<version>-<MMDD-HHMM>.apk (unique name, because Telegram caches files by name).
#
# Usage: ./build.sh
# Optional env: KEYSTORE, KEY_ALIAS, KEYSTORE_PASSWORD, KEY_PASSWORD, OUT_DIR
#
# Passwords: same as OpenHub - a file next to the keystore with the same name and .env,
# e.g. ~/keys/tears-gps.env with KEYSTORE_PASSWORD=... and KEY_PASSWORD=..., chmod 600.
# Without that file (and without keystore.properties) the script asks for them.
set -euo pipefail
cd "$(dirname "$0")"

KEYSTORE="${KEYSTORE:-$HOME/keys/tears-gps.jks}"
KEY_ALIAS="${KEY_ALIAS:-tearsgps}"
OUT_DIR="${OUT_DIR:-/mnt/d/Download}"

if [ ! -f keystore.properties ]; then
    [ -f "$KEYSTORE" ] || { echo "Keystore not found: $KEYSTORE" >&2; exit 1; }
    SIGNING_ENV="${SIGNING_ENV:-${KEYSTORE%.*}.env}"
    if [ -f "$SIGNING_ENV" ]; then
        set -a
        # shellcheck disable=SC1090
        . "$SIGNING_ENV"
        set +a
    fi
    if [ -z "${KEYSTORE_PASSWORD:-}" ]; then
        read -rsp "Keystore password: " KEYSTORE_PASSWORD; echo
    fi
    if [ -z "${KEY_PASSWORD:-}" ]; then
        read -rsp "Key password (Enter = same as keystore): " KEY_PASSWORD; echo
        KEY_PASSWORD="${KEY_PASSWORD:-$KEYSTORE_PASSWORD}"
    fi
    # Passed as environment variables, so the passwords never show up in the process list
    # and are never written to a file.
    export ORG_GRADLE_PROJECT_sign_path="$KEYSTORE"
    export ORG_GRADLE_PROJECT_key_alias="$KEY_ALIAS"
    export ORG_GRADLE_PROJECT_store_password="$KEYSTORE_PASSWORD"
    export ORG_GRADLE_PROJECT_key_password="$KEY_PASSWORD"
fi

./gradlew --no-daemon assembleRelease --console=plain

apk="app/build/outputs/apk/release/app-release.apk"
[ -f "$apk" ] || { echo "No signed APK found at $apk" >&2; exit 1; }
version="$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts | head -1)"
name="PhoneDrive-${version}-$(date +%m%d-%H%M).apk"
mkdir -p "$OUT_DIR"
cp "$apk" "$OUT_DIR/$name"
echo "APK: $OUT_DIR/$name"
