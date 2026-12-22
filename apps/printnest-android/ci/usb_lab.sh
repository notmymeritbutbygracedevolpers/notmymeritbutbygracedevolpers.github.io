#!/bin/bash
# Finds out whether the emulator can use the virtual USB printer. Usage: usb_lab.sh API
API=$1
sudo modprobe vhci_hcd || { sudo apt-get update -qq; sudo apt-get install -y -qq "linux-modules-extra-$(uname -r)" > /dev/null; sudo modprobe vhci_hcd; }
sudo nohup python3 ci/usb_printer.py usb-captures > usb.log 2>&1 &
sudo apt-get install -y -qq libpulse0 libgl1 > /dev/null 2>&1
lsusb; sudo chmod -R a+rw /dev/bus/usb
export ANDROID_AVD_HOME=$HOME/.android/avd; mkdir -p "$ANDROID_AVD_HOME"
SDK=${ANDROID_HOME}; PATH=$SDK/emulator:$SDK/platform-tools:$SDK/cmdline-tools/latest/bin:$PATH
A() { timeout 60 adb "$@"; }
booted() { for i in $(seq 1 "$1"); do [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && { echo "booted after $((i * 3)) s"; return 0; }; sleep 3; done; echo "NOT BOOTED"; return 1; }
yes 2>/dev/null | sdkmanager --licenses > /dev/null; sdkmanager --install emulator platform-tools "system-images;android-$API;google_apis;x86_64" > /dev/null
echo no | avdmanager create avd -n usb -k "system-images;android-$API;google_apis;x86_64" -d pixel_5 --force > /dev/null
emulator -version | head -1
nohup emulator -avd usb -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none -no-snapshot -writable-system -usb-passthrough "vendorid=0x04b8,productid=0x1143" > emulator.log 2>&1 &
booted 80 || { tail -40 emulator.log; exit 1; }
grep -iE "usb|error|unknown|invalid" emulator.log | head -20
A root; sleep 4
A shell 'uname -r; ls -lR /dev/bus/usb; dmesg | grep -iE "usb|xhci" | tail -30; pm list features | grep -i usb; ls /system/etc/permissions /vendor/etc/permissions | grep -i usb; getenforce'
echo '<permissions><feature name="android.hardware.usb.host" /></permissions>' > /tmp/usb.xml
A push /tmp/usb.xml /data/local/tmp/android.hardware.usb.host.xml
A shell 'mkdir -p /data/local/tmp/perm && cp -a /system/etc/permissions/. /data/local/tmp/perm/ && cp /data/local/tmp/android.hardware.usb.host.xml /data/local/tmp/perm/ && chmod -R a+rX /data/local/tmp/perm && chcon -R u:object_r:system_file:s0 /data/local/tmp/perm && mount --bind /data/local/tmp/perm /system/etc/permissions && ls /system/etc/permissions | grep usb'
A shell 'setprop sys.boot_completed 0; stop; sleep 2; start'
sleep 10; booted 70
A shell 'pm list features | grep -i usb; dumpsys usb | head -90'
A shell 'logcat -d | grep -iE "usbhost|UsbHostManager|UsbDevice" | tail -20'
cat usb.log; tail -20 emulator.log
exit 0
