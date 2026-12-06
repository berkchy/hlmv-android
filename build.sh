#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
TASK="${1:-assembleDebug}"
./gradlew --offline --no-daemon "$TASK"
APK="app/build/outputs/apk/debug/app-debug.apk"
if [ -f "$APK" ]; then
    echo "APK: $APK"
fi
