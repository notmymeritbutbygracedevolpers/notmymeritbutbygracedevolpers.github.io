#!/bin/bash
# Runs on the CI computer while the emulator is up. Usage: emulator.sh API [all|script|hub]. With "script" only the finished APK is used,
# through the screen. With "hub" the second app is tested: PrintNest Hub, which has all of PrintNest inside.
API=$1
PART=${2:-all}
APP=io.github.notmymeritbutbygrace.printnest
FILE=app
if [ "$PART" = hub ]; then APP=$APP.hub; FILE=hub; fi
OUT=$PWD/emulator-results
mkdir -p "$OUT/shots"
FAILED=0

adb install -r apks/$FILE-debug.apk && adb install -r apks/$FILE-debug-androidTest.apk || exit 1
adb logcat -c
# The emulator's own launcher sometimes hangs. Its message would cover the app, so such messages stay off.
# Crashes and hangs of the app itself are still found in the log at the end.
adb shell settings put global hide_error_dialogs 1
adb shell settings put secure show_first_crash_dialog 0
# Android explains once how to leave the full screen. The explanation would cover the pictures.
adb shell settings put secure immersive_mode_confirmations confirmed
# The emulator has a keyboard of its own, which would keep the one on the screen away.
adb shell settings put secure show_ime_with_hard_keyboard 1
# Android reads that setting only when something about the screen changes.
adb shell wm density 400; sleep 1; adb shell wm density reset
adb shell am force-stop com.google.android.apps.nexuslauncher
# Android 8 plays a small phone, so that things that only fit on large screens are found.
if [ "$API" = 26 ]; then
  adb shell wm size 720x1280
  adb shell wm density 320
fi
adb shell input keyevent KEYCODE_HOME
sleep 8
echo "The clock of this phone is in $(adb shell getprop persist.sys.timezone), its language is $(adb shell getprop ro.product.locale) $(adb shell getprop persist.sys.locale)"
adb logcat -v time > "$OUT/logcat.txt" &

once() { # name, class, extra arguments
  local name=$1 class=$2; shift 2
  timeout 1000 adb shell am instrument -w "$@" -e class "app.printnest.$class" "$APP.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/$name.txt"
  grep -q "^OK (" "$OUT/$name.txt"
}

# Files that the tests look for in Android's own lists.
adb shell mkdir -p /sdcard/Download /sdcard/Documents /sdcard/Pictures
adb push app/src/androidTest/assets/photo-0.jpg /sdcard/Pictures/
adb push app/src/androidTest/assets/photo-1.jpg /sdcard/Pictures/
# The newest photo stands first in Android's own photo page.
adb push app/src/androidTest/assets/portrait.jpg /sdcard/Pictures/
adb shell touch /sdcard/Pictures/portrait.jpg
adb push app/src/androidTest/assets/ten.pdf /sdcard/Download/Ward-report.pdf
adb push app/src/androidTest/assets/policy.pdf /sdcard/Download/Car-policy.pdf
adb push app/src/androidTest/assets/old-letter.pdf /sdcard/Download/Old-letter.pdf
adb push app/src/androidTest/assets/locked.pdf /sdcard/Download/Locked-policy.pdf
adb push app/src/androidTest/assets/ten.pdf /sdcard/Documents/Timetable.pdf
if [ "$API" -ge 29 ]; then
  adb shell content call --uri content://media --method scan_volume --arg external_primary
else
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/Ward-report.pdf
fi

# Android 11 keeps this computer out of the folders of apps. There the app itself has to hand its pictures over.
shots() {
  adb pull "/sdcard/Android/data/$APP/files/shots" "$OUT/" && return
  mkdir -p "$OUT/shots"
  adb exec-out "run-as $APP tar cf - -C /data/data/$APP/files shots" | tar xf - -C "$OUT" || echo "NOT RUN: the pictures stay on this phone"
}

play_restarts() { grep -c "Killing .*:$APP/.*depends on provider com.google.android.gms/" "$OUT/logcat.txt"; }

run() {
  local before; before=$(play_restarts)
  once "$@" && return
  # On a fresh emulator Google Play services restarts itself, and Android then ends every app that is using it.
  # Only when the log says exactly that, the test gets a second chance.
  if [ "$(play_restarts)" -gt "$before" ]; then
    echo "REPEATED: $1, because Google Play services restarted"
    once "$@" && return
  # Another app of the emulator came to the front, or its screen stays black for a while. The test tool says so in these words,
  # and the log tells what was in front. The emulator gets half a minute to come round.
  else
    for _ in 1 2; do
      grep -q "RootViewWithoutFocusException" "$OUT/$1.txt" || break
      echo "REPEATED: $1, because something else covered the app:"
      adb logcat -d -b events | grep -E "wm_set_resumed_activity|input_focus.*entering" | tail -6 | cut -c1-200
      adb shell dumpsys window | grep -E "mCurrentFocus|mFocusedApp" | head -4
      grep -E " [VDIWE]/(WindowManager|WindowManagerShell|ShellTransitions|InputDispatcher|ActivityTaskManager|OpenGLRenderer|SurfaceFlinger) *\(" "$OUT/logcat.txt" | tail -12 | cut -c1-220
      adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; adb shell input keyevent KEYCODE_HOME
      sleep 30
      once "$@" && return
    done
  fi
  echo "FAILED: $1"; FAILED=1
}

if [ "$PART" = all ]; then
run share ShareTest
adb shell pm clear "$APP"
run screens-light ScreensTest -e look light
run photos PhotoPageTest -e look light
run files FilesTest -e look light
run keyboard KeyboardTest
run mishap MishapTest
run update UpdateTest
run pipeline PipelineTest
run system-print SystemPrintTest
run scanner ScannerTest
run cover CoverTest
run agent AgentTest
run designs DesignsTest
run tools ToolsTest
run layers LayersTest
run campus CampusTest
run widgets BoardsTest
run killed "RestartTest#startsAJobThatNeverEnds"
adb shell am force-stop "$APP"
run restarted "RestartTest#theInterruptedJobIsExplained"
run all-files AllFilesTest
# Android ends an app that loses this right, so the next step waits a moment.
if [ "$API" -ge 30 ]; then adb shell appops set --uid "$APP" MANAGE_EXTERNAL_STORAGE default; sleep 3; fi
# The phone on its side: every page has to fit, and everything has to be reachable. A large phone and a small one. The tests turn it.
if [ "$API" = 26 ] || [ "$API" = 34 ]; then
  shots; adb shell pm clear "$APP"
  run screens-sideways ScreensTest -e look sideways
  run photos-sideways PhotoPageTest -e look sideways
  run agent-sideways AgentTest -e look sideways
  run keyboard-sideways KeyboardTest -e look sideways
  run designs-sideways DesignsTest#galleriesAndTheEditor,app.printnest.DesignsTest#everyToolOfTheEditorWorks,app.printnest.DesignsTest#aPassportSheetGetsItsPhoto -e look sideways
  run tools-sideways ToolsTest#marksAndPagesAreKept,app.printnest.ToolsTest#aDocumentIsReadSearchedAndMarked,app.printnest.ToolsTest#wordsOverACoveredPlaceAreSeen -e look sideways
  run scanner-sideways ScannerTest -e look sideways
fi
if [ "$API" = 34 ]; then
  shots; adb shell pm clear "$APP"
  adb shell cmd uimode night yes
  run screens-dark ScreensTest -e look dark
  adb shell cmd uimode night no
  shots; adb shell pm clear "$APP"
  adb shell wm size 1600x2560
  adb shell wm density 320
  run screens-tablet ScreensTest -e look tablet
  run photos-tablet PhotoPageTest -e look tablet
fi
fi
if [ "$PART" = hub ]; then
run hub-pages HubTest
run hub-world WorldTest
run hub-news NewsTest
run hub-widgets BoardsTest
if [ "$API" = 26 ] || [ "$API" = 34 ]; then
  shots; adb shell pm clear "$APP"
  run hub-sideways HubTest#everyPageOpens -e look sideways
fi
if [ "$API" = 34 ]; then
  shots; adb shell pm clear "$APP"
  adb shell cmd uimode night yes
  run hub-dark HubTest#everyPageOpens -e look dark
  adb shell cmd uimode night no
  shots; adb shell pm clear "$APP"
  adb shell wm size 1600x2560
  adb shell wm density 320
  run hub-tablet HubTest#everyPageOpens -e look tablet
fi
fi
shots
adb shell dumpsys meminfo "$APP" > "$OUT/meminfo.txt"
# The finished, optimised APK: used through the screen only, because test code cannot reach into it.
adb uninstall "$APP.test" > /dev/null; adb uninstall "$APP" > /dev/null
if [ "$API" = 34 ]; then
  adb shell wm size reset
  adb shell wm density reset
fi
if [ "$PART" = hub ]; then
  timeout 900 python3 ci/hub_check.py apks/hub-release.apk "$OUT/shots" "$API" || { echo "FAILED: release APK of the hub"; FAILED=1; }
else
if [ -f apks/published.apk ]; then
  timeout 600 python3 ci/update_check.py apks/published.apk apks/app-release.apk "$OUT/shots" || { echo "FAILED: update from the published version"; FAILED=1; }
else
  echo "NOT RUN: there is no published version to update from"
fi
timeout 900 python3 ci/release_check.py apks/app-release.apk "$OUT/shots" "$API" || { echo "FAILED: release APK"; FAILED=1; }
fi
grep -A1 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep "Process: $APP," && { echo "FAILED: crash in the log"; FAILED=1; }
grep -E "crash wasn.t handled by all associated webviews|>>> $APP <<<" "$OUT/logcat.txt" && { echo "FAILED: native crash in the log"; FAILED=1; }
grep "ANR in $APP" "$OUT/logcat.txt" && { echo "FAILED: the app stopped answering"; FAILED=1; }
[ "$PART" = hub ] && grep "RAN:" "$OUT/logcat.txt" | sed 's/.*RAN:/RAN:/' | cut -c1-200
if [ "$FAILED" = 1 ]; then
  echo "---- around crashes"
  grep -nE -B25 -A5 "Process crashed|crash wasn.t handled|Fatal signal|>>> $APP <<<" "$OUT/logcat.txt" | tail -n 120 | cut -c1-240
  echo "---- what the app and the reader of letters have noted"
  grep -E -A12 "(W|E)/(PrintNest|ComponentDiscovery|ComponentRuntime|MlKit|DynamiteModule|LibraryLoader|native)" "$OUT/logcat.txt" | tail -n 160 | cut -c1-240
  echo "---- log of the app"
  grep -E "AndroidRuntime|TestRunner|WebView|chromium|cr_|ActivityManager.*(ANR|died|Killing).*printnest|PrintSpooler|PrintManager|Choreographer|JavaBinder|System.err" "$OUT/logcat.txt" | grep -v "InputDispatcher\|WindowManager" | tail -n 250 | cut -c1-260
fi
exit $FAILED
