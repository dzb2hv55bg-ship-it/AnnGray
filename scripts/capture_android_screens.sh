#!/usr/bin/env bash
set -euo pipefail

output="$PWD/android-qa"
mkdir -p "$output/screens"
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --stacktrace --no-daemon
apk="app/build/outputs/apk/debug/app-debug.apk"
test_apk="app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
cp "$apk" "$output/MOMENTO-offline-debug.apk"
adb install -r "$apk"
adb install -r -t "$test_apk"
adb shell wm size 1080x2340
adb shell wm density 440
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0

passed=true
for mode in light dark; do
    adb shell pm clear ru.momento.app
    if [[ "$mode" == light ]]; then
        adb shell cmd uimode night no
    else
        adb shell cmd uimode night yes
    fi
    adb logcat -c
    if [[ "$mode" == light ]]; then
        # Run the complete instrumentation suite together with the capture journey.
        test_filter=()
    else
        test_filter=(-e class ru.momento.app.RepositoryScreenshotTest)
    fi
    adb shell am instrument -w -r -e momentoCaptureScreens true -e momentoTheme "$mode" \
        "${test_filter[@]}" ru.momento.app.test/androidx.test.runner.AndroidJUnitRunner \
        | tr -d '\r' | tee "$output/instrumentation-$mode.log"
    if ! grep -Eq '^OK \([1-9][0-9]* tests?\)$' "$output/instrumentation-$mode.log"; then
        passed=false
    fi
    while IFS= read -r name; do
        [[ "$name" =~ ^(light|dark)-[a-z0-9-]+\.png$ ]] || continue
        adb exec-out run-as ru.momento.app cat "files/qa-screens/$name" > "$output/screens/$name"
    done < <(adb shell run-as ru.momento.app ls files/qa-screens | tr -d '\r')
    adb logcat -d -s AndroidRuntime > "$output/android-runtime-$mode.log"
done

adb shell am force-stop ru.momento.app
adb shell am start -W -n ru.momento.app/.MainActivity | tee "$output/startup-emulator.txt"
git rev-parse HEAD > "$output/source-commit.txt"
sha256sum "$output/MOMENTO-offline-debug.apk" > "$output/sha256.txt"
test "$passed" == true
