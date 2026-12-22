"""Uses the finished release APK like a person would. Usage: release_check.py APK PICTURES API"""
import sys, time
import screen
from screen import adb, back, finish, install, picture, seen, tap, tap_if_there, type_into, wait

APK, screen.folder, API = sys.argv[1], sys.argv[2], int(sys.argv[3])
install(APK)
tap("Start")
wait("What do you want to print?")
picture("home")
tap("Create")
tap("Calendar")
tap("Continue to print")
wait("Copies")
picture("calendar")
print("ok    the calendar template opens in the preview")
back()
back()
tap("Photo page")
wait("Choose photos")
picture("photo-page")
print("ok    the photo page opens")
back()
tap("Printers")
tap("Find printers")
tap("By address")
type_into("Address or name", "10.0.2.2")
type_into("631", "8631", clear=4)
tap("Connect")
wait("Virtual MFP", 60, exact=False)
print("ok    the printer was added by its address")
tap("Virtual MFP", exact=False)
tap("Print test page")
time.sleep(3)
tap_if_there("Allow", "Not now", "Continue")
wait("Printed", 120)
picture("printed")
print("ok    the test page was printed")
if API >= 29:
    tap("Home")
    tap("PDF")
    # Android's own list swallows a tap while it is still filling itself, and on Android 11 any tap that is too short.
    for press in (0, 120, 200, 120):
        tap("Ward-report.pdf", press=press)
        if seen("Copies", 15):
            break
    wait("Copies")
    tap("Print")
    time.sleep(3)
    tap_if_there("Allow")
    wait("Print queue", 60)
    wait("Ward-report.pdf")
    end = time.time() + 120
    while time.time() < end and sum(t == "Printed" for t, _, _ in screen.screen()) < 2:
        time.sleep(1)
    picture("download-printed")
    if sum(t == "Printed" for t, _, _ in screen.screen()) < 2:
        raise SystemExit("RELEASE CHECK FAILED: the downloaded PDF was not printed")
    print("ok    a downloaded PDF was printed")
finish()
