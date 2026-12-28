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
  routes=(detail avatar rooms empty create mine search birthday consent archive capsules tips changes plans grades calendar)
  for route in "${routes[@]}"; do
    for theme in light dark; do
      file="design-audit/$route-$theme.png"
      [[ -s "$file" ]] || { echo "Missing $file" >&2; exit 1; }
    done
  done
fi
if [[ "${GITHUB_ACTIONS:-}" == true ]]; then
  bash scripts/capture_constellation.sh || status=$?
fi
exit "$status"
