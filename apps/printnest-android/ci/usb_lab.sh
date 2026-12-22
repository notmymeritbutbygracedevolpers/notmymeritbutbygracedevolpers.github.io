#!/bin/bash
# Finds out whether the emulator can use the virtual USB printer. Usage: usb_lab.sh API
API=$1
uname -r; sudo modprobe vhci_hcd || { sudo apt-get update -qq; sudo apt-get install -y -qq "linux-modules-extra-$(uname -r)" > /dev/null; sudo modprobe vhci_hcd; }
ls /sys/devices/platform | grep vhci || { echo "NO VHCI"; exit 1; }
sudo nohup python3 ci/usb_printer.py usb-captures > usb.log 2>&1 &
sleep 4; cat usb.log; lsusb; sudo dmesg | tail -15
sudo chmod -R a+rw /dev/bus/usb
SDK=${ANDROID_HOME}; PATH=$SDK/emulator:$SDK/platform-tools:$SDK/cmdline-tools/latest/bin:$PATH
yes | sdkmanager --licenses > /dev/null; sdkmanager --install emulator platform-tools "system-images;android-$API;google_apis;x86_64" > /dev/null
emulator -version | head -2; emulator -help-usb-passthrough; emulator -help | grep -i usb
echo no | avdmanager create avd -n usb -k "system-images;android-$API;google_apis;x86_64" -d pixel_5 --force
nohup emulator -avd usb -no-window -gpu swiftshader_indirect -noaudio -no-boot-anim -camera-back none -no-snapshot -writable-system -usb-passthrough "vendorid=0x04b8,productid=0x1143" > emulator.log 2>&1 &
timeout 240 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
grep -iE "usb|error|unknown|invalid" emulator.log | head -20
adb root; sleep 3; adb wait-for-device
adb shell 'uname -r; ls -lR /dev/bus/usb; dmesg | grep -iE "usb|xhci" | tail -30; pm list features | grep -i usb; ls /system/etc/permissions | grep -i usb; ls /vendor/etc/permissions | grep -i usb; getenforce'
cat > /tmp/usb.xml <<'XML'
<permissions><feature name="android.hardware.usb.host" /></permissions>
XML
adb push /tmp/usb.xml /data/local/tmp/android.hardware.usb.host.xml
adb shell 'mkdir -p /data/local/tmp/perm && cp -a /system/etc/permissions/. /data/local/tmp/perm/ && cp /data/local/tmp/android.hardware.usb.host.xml /data/local/tmp/perm/ && chmod -R a+rX /data/local/tmp/perm && chcon -R u:object_r:system_file:s0 /data/local/tmp/perm && mount --bind /data/local/tmp/perm /system/etc/permissions && ls /system/etc/permissions | grep usb'
adb shell 'setprop sys.boot_completed 0; stop; sleep 2; start'
sleep 10; timeout 200 adb wait-for-device shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 2; done'
adb shell 'pm list features | grep -i usb; dumpsys usb | head -80'
cat usb.log; tail -20 emulator.log
