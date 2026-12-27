#!/usr/bin/env bash
set -euo pipefail

status=0
./gradlew :app:connectedDebugAndroidTest \
  -PmomentoAllowOfflinePreview=true -PmomentoRequireLiveAuth=false \
  --stacktrace --no-daemon 2>&1 | tee android-test-run.log || status=$?

if adb shell test -d /data/local/tmp/momento-design-audit; then
  mkdir -p design-audit
  adb pull /data/local/tmp/momento-design-audit/. design-audit
fi
if (( status == 0 )); then
  shopt -s nullglob
  screenshots=(design-audit/*-light.png design-audit/*-dark.png)
  if (( ${#screenshots[@]} != 16 )); then
    echo "Expected 16 screenshots, collected ${#screenshots[@]}" >&2
    exit 1
  fi
fi
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then
  bash scripts/capture_constellation.sh || status=$?
fi
exit "$status"
