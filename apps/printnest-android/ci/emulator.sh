#!/bin/bash
# Runs on the CI computer while the emulator is up. Usage: emulator.sh API
API=$1
APP=io.github.notmymeritbutbygrace.printnest
OUT=$PWD/emulator-results
mkdir -p "$OUT/shots"
FAILED=0

adb install -r apks/app-debug.apk && adb install -r apks/app-debug-androidTest.apk || exit 1
adb logcat -c
adb logcat -v time > "$OUT/logcat.txt" &

run() { # name, class, extra arguments
  local name=$1 class=$2; shift 2
  timeout 1500 adb shell am instrument -w "$@" -e class "app.printnest.$class" "$APP.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/$name.txt"
  grep -q "^OK (" "$OUT/$name.txt" || { echo "FAILED: $name"; FAILED=1; }
}

run share ShareTest
adb shell pm clear "$APP"
run screens-light ScreensTest -e look light
run pipeline PipelineTest
if [ "$API" = 34 ]; then
  adb pull "/sdcard/Android/data/$APP/files/shots" "$OUT/"; adb shell pm clear "$APP"
  adb shell cmd uimode night yes
  run screens-dark ScreensTest -e look dark
  adb shell cmd uimode night no
  adb pull "/sdcard/Android/data/$APP/files/shots" "$OUT/"; adb shell pm clear "$APP"
  adb shell wm size 1600x2560
  adb shell wm density 320
  adb shell settings put system user_rotation 1
  run screens-tablet ScreensTest -e look tablet
fi
adb pull "/sdcard/Android/data/$APP/files/shots" "$OUT/" || true
adb shell dumpsys meminfo "$APP" > "$OUT/meminfo.txt"
grep -E "FATAL EXCEPTION|ANR in" "$OUT/logcat.txt" && { echo "FAILED: crash in the log"; FAILED=1; }
if [ "$FAILED" = 1 ]; then
  echo "---- log of the app"
  grep -E "AndroidRuntime|TestRunner|WebView|chromium|cr_|PrintNest|printnest|ActivityManager.*(ANR|died|Killing)|Choreographer|JavaBinder|System.err" "$OUT/logcat.txt" | grep -v "InputDispatcher\|WindowManager" | tail -n 250 | cut -c1-260
fi
exit $FAILED
