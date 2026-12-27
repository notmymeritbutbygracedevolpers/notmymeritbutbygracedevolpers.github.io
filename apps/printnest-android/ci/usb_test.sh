#!/bin/bash
# Prints on a virtual USB printer through Android's own USB code. Usage: usb_test.sh API, with the test APKs in apks/
API=$1
APP=io.github.notmymeritbutbygrace.printnest
OUT=$PWD/emulator-results
mkdir -p "$OUT/shots"
export ANDROID_AVD_HOME=$HOME/.android/avd
mkdir -p "$ANDROID_AVD_HOME"
PATH=$ANDROID_HOME/emulator:$ANDROID_HOME/platform-tools:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH
phone() { timeout "${LONG:-90}" adb "$@"; }
booted() {
  for _ in $(seq 1 "$1"); do
    [ "$(timeout 10 adb shell getprop sys.boot_completed 2> /dev/null | tr -d '\r')" = 1 ] && return 0
    sleep 3
  done
  echo "FAILED: the emulator did not start"; tail -40 emulator.log; exit 1
}

# The printer: a device on a USB port that only exists in software. The emulator may open it without being root.
echo 'SUBSYSTEM=="usb", ATTR{idVendor}=="04b8", MODE="0666"' | sudo tee /etc/udev/rules.d/99-printer.rules > /dev/null
sudo udevadm control --reload-rules
sudo modprobe vhci_hcd || { sudo apt-get update -qq; sudo apt-get install -y -qq "linux-modules-extra-$(uname -r)" > /dev/null; sudo modprobe vhci_hcd; }
sudo nohup python3 ci/usb_printer.py usb-captures > usb.log 2>&1 &
sleep 3; lsusb | grep 04b8 || { echo "FAILED: no virtual printer"; cat usb.log; exit 1; }

sudo apt-get install -y -qq libpulse0 libgl1 > /dev/null 2>&1
yes 2> /dev/null | sdkmanager --licenses > /dev/null
IMAGE="system-images;android-$API;google_apis;x86_64"
sdkmanager --install emulator platform-tools "$IMAGE" > /dev/null
echo no | avdmanager create avd -n usb -k "$IMAGE" -d pixel_5 --force > /dev/null
nohup emulator -avd usb -no-window -memory 2048 -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none -no-snapshot \
  -usb-passthrough "vendorid=0x04b8,productid=0x1143" > emulator.log 2>&1 &
booted 100

# Emulator images do not say that they have a USB port, so Android leaves its USB code switched off. The missing line is
# laid over the folder with the features of the phone, and Android's framework starts again.
phone root; sleep 4
echo '<permissions><feature name="android.hardware.usb.host" /></permissions>' > usb-host.xml
phone push usb-host.xml /data/local/tmp/android.hardware.usb.host.xml
phone shell 'F=/data/local/tmp/features; mkdir -p $F && cp -a /system/etc/permissions/. $F/ && cp /data/local/tmp/android.hardware.usb.host.xml $F/ && chmod -R a+rX $F && chcon -R u:object_r:system_file:s0 $F && mount --bind $F /system/etc/permissions'
phone shell 'setprop sys.boot_completed 0; stop; sleep 2; start'
sleep 15; booted 80
sleep 10
phone shell 'getprop ro.build.version.release; pm list features | grep usb.host; dumpsys usb | grep -E "product_name|host_connected"; getenforce'

phone install -r apks/app-debug.apk && phone install -r apks/app-debug-androidTest.apk || exit 1
phone shell settings put global hide_error_dialogs 1
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do phone shell settings put global $scale 0; done
phone shell input keyevent KEYCODE_WAKEUP; phone shell wm dismiss-keyguard; phone shell input keyevent KEYCODE_HOME
sleep 5; adb logcat -c; adb logcat -v time > "$OUT/logcat.txt" &
FAILED=0
LONG=1500 phone shell am instrument -w -e class app.printnest.UsbPrinterTest "$APP.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/usb.txt"
grep -q "^OK (" "$OUT/usb.txt" || { echo "FAILED: USB"; FAILED=1; }
# Android 11 keeps this computer out of the folders of apps. There the app itself has to hand its pictures over.
phone pull "/sdcard/Android/data/$APP/files/shots" "$OUT/" || phone exec-out "run-as $APP tar cf - -C /data/data/$APP/files shots" | tar xf - -C "$OUT"
grep "RAN:" "$OUT/logcat.txt" | sed 's/.*RAN:/RAN:/'
# The finished, optimised APK, which is what people install.
phone uninstall "$APP.test" > /dev/null
timeout 600 python3 ci/release_usb.py apks/app-release.apk "$OUT/shots" || { echo "FAILED: release APK over USB"; FAILED=1; }
echo "---- the printer"; cat usb.log
grep -A8 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -A8 "$APP" && FAILED=1
[ "$FAILED" = 1 ] && grep -E "AndroidRuntime|TestRunner|Usb|usb" "$OUT/logcat.txt" | tail -n 160 | cut -c1-240
python3 ci/check_usb.py usb-captures "$OUT/received" || FAILED=1
exit $FAILED
