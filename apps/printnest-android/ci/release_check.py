"""Uses the finished release APK like a person would, by reading the screen and tapping. Usage: release_check.py APK PICTURES [HOST]"""
import re, subprocess, sys, time

APK, PICTURES = sys.argv[1:3]
APP = "io.github.notmymeritbutbygrace.printnest"


def adb(*args, binary=False):
    out = subprocess.run(["adb", *args], capture_output=True, timeout=120).stdout
    return out if binary else out.decode("utf-8", "replace")


def screen():
    """All texts on the screen with the place to tap them."""
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/screen.xml")
        xml = adb("exec-out", "cat", "/sdcard/screen.xml")
        if "<node" in xml:
            break
        time.sleep(1)
    found = []
    for node in re.findall(r"<node [^>]*>", xml):
        spot = re.search(r'bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', node)
        text = re.search(r' text="([^"]*)"', node)[1] or re.search(r'content-desc="([^"]*)"', node)[1]
        if text and spot:
            a, b, c, d = map(int, spot.groups())
            found.append((text.replace("&amp;", "&"), (a + c) // 2, (b + d) // 2))
    return found


def picture(name):
    with open(f"{PICTURES}/release-{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def wait(text, seconds=60, exact=True):
    end = time.time() + seconds
    while time.time() < end:
        for t, x, y in screen():
            if t == text or (not exact and text in t):
                return x, y
        time.sleep(1)
    picture("failed")
    print("on the screen:", [t for t, _, _ in screen()])
    raise SystemExit(f"RELEASE CHECK FAILED: '{text}' did not appear")


def tap(text, seconds=60, exact=True):
    x, y = wait(text, seconds, exact)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def type_into(label, text, clear=0):
    tap(label)
    if clear:
        adb("shell", "input", "keyevent", "KEYCODE_MOVE_END")
        adb("shell", "input", "keyevent", *["KEYCODE_DEL"] * clear)
    adb("shell", "input", "text", text)
    time.sleep(1)


def back():
    adb("shell", "input", "keyevent", "KEYCODE_BACK")
    time.sleep(1.5)


adb("uninstall", APP)
print(adb("install", "-r", APK).strip())
adb("logcat", "-c")
print(adb("shell", "am", "start", "-W", "-n", f"{APP}/app.printnest.MainActivity"))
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
tap("Printers")
tap("Find printers")
tap("By address")
type_into("Address or name", "10.0.2.2")
type_into("631", "8631", clear=4)
# Closes the keyboard, which can cover the button.
back()
tap("Connect")
wait("Virtual MFP", 60, exact=False)
print("ok    the printer was added by its address")
tap("Virtual MFP", exact=False)
tap("Print test page")
time.sleep(3)
for t, x, y in screen():
    if t in ("Allow", "Not now", "Continue"):
        adb("shell", "input", "tap", str(x), str(y))
        time.sleep(2)
        break
wait("Printed", 120)
picture("printed")
print("ok    the test page was printed")
log = adb("logcat", "-d")
crashed = re.search(rf"FATAL EXCEPTION.*\n.*Process: {APP}[^\0]{{0,2000}}", log)
if crashed or f"ANR in {APP}" in log:
    raise SystemExit("RELEASE CHECK FAILED: crash\n" + (crashed[0] if crashed else "ANR"))
print("RELEASE CHECK PASSED")
