#!/usr/bin/env bash
set -euo pipefail

status=0
./gradlew :app:connectedDebugAndroidTest \
  -PmomentoAllowOfflinePreview=true -PmomentoRequireLiveAuth=false \
  --stacktrace --no-daemon 2>&1 | tee android-test-run.log || status=$?

if adb shell run-as ru.momento.app test -d files/design-audit; then
  adb exec-out run-as ru.momento.app tar -C files -cf - design-audit | tar -xf -
fi
exit "$status"
