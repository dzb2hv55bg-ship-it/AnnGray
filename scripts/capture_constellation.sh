#!/usr/bin/env bash
# Run only against a fresh Android emulator. A pre-existing installation may hold user data.
set -euo pipefail
[[ $(adb shell getprop ro.kernel.qemu | tr -d '\r') == 1 ]]
if adb shell pm path ru.momento.app | grep -q '^package:'; then
  echo "Use a clean emulator for the first-run capture" >&2
  exit 1
fi
apk=app/build/outputs/apk/debug/app-debug.apk
adb install "$apk"
adb install app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell pm grant ru.momento.app android.permission.CAMERA
adb shell pm grant ru.momento.app android.permission.RECORD_AUDIO
adb shell pm grant ru.momento.app android.permission.POST_NOTIFICATIONS
adb shell am instrument -w -e constellation true -e class ru.momento.app.ConstellationEvidenceTest \
  ru.momento.app.test/androidx.test.runner.AndroidJUnitRunner | tee constellation-test.log
adb pull /data/local/tmp/momento-design-audit/. design-audit
grep -q 'OK (1 test)' constellation-test.log
mkdir -p design-audit
for screen in rooms create mine search profile camera; do
  file="constellation-$screen.png"
  adb pull "/data/local/tmp/momento-design-audit/$file" "design-audit/$file"
  test -s "design-audit/$file"
done
sha256sum "$apk" design-audit/constellation-*.png > design-audit/SHA256SUMS
