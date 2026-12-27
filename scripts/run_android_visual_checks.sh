#!/usr/bin/env bash
set -euo pipefail

status=0
./gradlew :app:connectedDebugAndroidTest \
  -PmomentoAllowOfflinePreview=true -PmomentoRequireLiveAuth=false \
  --stacktrace --no-daemon 2>&1 | tee android-test-run.log || status=$?

if adb shell test -d /data/local/tmp/momento-design-audit; then
  adb pull /data/local/tmp/momento-design-audit design-audit
fi
exit "$status"
