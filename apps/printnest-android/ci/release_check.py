"""Uses the finished release APK like a person would. Usage: release_check.py APK PICTURES API"""
import sys, time
import screen
from screen import adb, back, enter, finger, finish, install, picture, seen, tap, tap_if_there, type_into, wait

APK, screen.folder, API = sys.argv[1], sys.argv[2], int(sys.argv[3])
install(APK)
tap("Start")
wait("Policy cover")
picture("home")
tap("Create")
tap("Calendar")
wait("Whole year")
tap("Photo on top")
wait("My days")
picture("calendar-editor")
tap("Print")
wait("Add a document")
picture("calendar")
print("ok    a calendar of a whole year opens in the editor and in the preview")
back()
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
    # Android's own list swallows a tap while it is still filling itself. It also ignores every tap that does not come from a finger or a mouse.
    for attempt in range(4):
        if API < 33 and attempt == 3:
            enter("Ward-report.pdf")
        else:
            tap("Ward-report.pdf", touch=finger if API < 33 else None)
        if seen("Add a document", 15):
            print(f"      it opened at attempt {attempt + 1}")
            break
    wait("Add a document")
    tap("Print")
    time.sleep(3)
    tap_if_there("Allow")
    wait("Everything is with the printer", 120)
    picture("everything-printed")
    tap("Next document")
    tap("Queue")
    wait("Ward-report.pdf")
    end = time.time() + 120
    while time.time() < end and sum(t == "Printed" for t, _, _ in screen.screen()) < 2:
        time.sleep(1)
    picture("download-printed")
    if sum(t == "Printed" for t, _, _ in screen.screen()) < 2:
        raise SystemExit("RELEASE CHECK FAILED: the downloaded PDF was not printed")
    print("ok    a downloaded PDF was printed")


def pick(name, words):
    """Takes a file from Android's own list, which swallows a tap while it is still filling itself."""
    for attempt in range(4):
        tap(name, touch=finger if API < 33 else None)
        if seen(words, 15):
            return
    wait(words)


if API >= 33:
    # The parts that a careless clean-up of the finished APK would break first: reading PDFs, the eyes for scans, the camera.
    tap("Home")
    tap("PDF")
    pick("Car-policy.pdf", "Policy of ASHA THOMAS")
    picture("policy")
    tap("Check the cover")
    wait("Print cover")
    time.sleep(2)
    picture("cover")
    print("ok    a policy was read and its cover is filled in")
    back()
    back()
    # A password needs parts of the PDF library that only their names lead to.
    tap("PDF")
    pick("Locked-policy.pdf", "Unlock")
    type_into("Password", "secret")
    tap("Unlock")
    wait("Add a document")
    picture("unlocked")
    print("ok    a PDF with a password opens")
    back()
    tap("PDF tools")
    tap("Lock")
    tap("Choose a PDF")
    pick("Ward-report.pdf", "New password")
    type_into("Password", "secret")
    tap("Lock the PDF")
    wait("Save or send", 90)
    print("ok    a PDF gets a password")
    back()
    back()
    tap("Read a scan")
    tap("Choose a PDF")
    pick("Old-letter.pdf", "Read the pages")
    tap("Read the pages")
    wait("Save or send", 90)
    picture("scan-read")
    print("ok    the letters of a scan were read")
    back()
    back()
    back()
    tap("Scan")
    tap("Scan with the camera")
    # The app says what the camera is for, then Android asks.
    tap("Continue")
    time.sleep(3)
    tap_if_there("While using the app", "Allow", "Only this time")
    wait("Close the camera")
    time.sleep(6)
    picture("camera")
    print("ok    the page with the camera opens")
finish()
