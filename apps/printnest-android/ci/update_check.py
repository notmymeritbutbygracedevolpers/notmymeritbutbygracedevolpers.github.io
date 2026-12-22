"""Installs the new release over the published one, with a saved Epson L3150. Usage: update_check.py OLD_APK NEW_APK PICTURES

Version 1.0.21 refused this printer. After the update the failed job only needs "Try again".
"""
import re, sys, time
import screen
from screen import APP, adb, back, finish, install, picture, screen as texts, tap, tap_if_there, type_into, wait

OLD, NEW, screen.folder = sys.argv[1:4]


def version():
    return re.search(r"versionName=(\S+)", adb("shell", "dumpsys", "package", APP))[1]


install(OLD)
old = version()
tap("Start")
tap("Printers")
tap("Find printers")
tap("By address")
tap("Port 9100")
type_into("Address or name", "10.0.2.2")
type_into("9100", "9107", clear=5)
# Closes the keyboard, which can cover the button.
back()
tap("Connect")
wait("EPSON L3150", 60, exact=False)
tap("EPSON L3150", exact=False)
tap("Print test page")
time.sleep(3)
tap_if_there("Allow")
state = "Failed" if old == "1.0.21" else "Sent"
wait(state, 90)
picture("before-update")
print(f"ok    version {old}: the job on the L3150 is {state}, it says:", [t for t, _, _ in texts() if "driver" in t][:1])

print(adb("install", "-r", NEW).strip())
new = version()
if new == old:
    raise SystemExit("RELEASE CHECK FAILED: the new version was not installed")
adb("shell", "am", "start", "-W", "-n", f"{APP}/app.printnest.MainActivity")
wait("EPSON L3150", 60, exact=False)
print(f"ok    version {new}: the saved printer is still there")
tap("Queue")
tap("Try again" if state == "Failed" else "Print again")
end = time.time() + 90
while time.time() < end:
    shown = [t for t, _, _ in texts()]
    if "Sent" in shown and "Finished" in shown:
        break
    time.sleep(1)
else:
    raise SystemExit(f"RELEASE CHECK FAILED: the job was not sent after the update: {shown}")
picture("after-update")
print("ok    the same job is printed after the update")
finish()
