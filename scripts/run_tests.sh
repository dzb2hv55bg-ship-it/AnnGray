#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
(cd backend && npm test && npm run check)
python3 scripts/check_android_sources.py
bash scripts/test_guards.sh
python3 scripts/verify_project.py
if [[ -f gradle/wrapper/gradle-wrapper.jar && -n "${ANDROID_HOME:-}" ]]; then
 ./gradlew :app:testDebugUnitTest -PmomentoAllowOfflinePreview=true -PmomentoRequireLiveAuth=false --no-daemon
 if [[ "${RUN_INSTRUMENTED_TESTS:-0}" == 1 ]]; then ./gradlew :app:connectedDebugAndroidTest --no-daemon; fi
else echo 'Android tests SKIPPED: SDK or Wrapper JAR unavailable'; fi
