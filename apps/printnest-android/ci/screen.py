"""Uses an app on the connected phone the way a person does: reads the screen and taps."""
import re, subprocess, time

APP = "io.github.notmymeritbutbygrace.printnest"
folder = "."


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
    with open(f"{folder}/release-{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


TABS = ("Home", "Create", "Printers", "Queue")


def scroll():
    width, height = map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1])
    adb("shell", "input", "swipe", str(width // 2), str(height * 6 // 10), str(width // 2), str(height * 3 // 10), "400")
    time.sleep(1)


def wait(text, seconds=60, exact=True, reach=False):
    """Where [text] is. With [reach] it also scrolls down to it, and out from under the bar with the tabs."""
    start = time.time()
    scrolled = 0
    while time.time() < start + seconds:
        shown = screen()
        bar = min((y for t, _, y in shown if t in TABS), default=0) if all(any(t == tab for t, _, _ in shown) for tab in TABS) else 1 << 20
        for t, x, y in shown:
            if t == text or (not exact and text in t):
                if not reach or text in TABS or y < bar - 60 or scrolled > 5:
                    return x, y
        if reach and scrolled <= 5 and (time.time() > start + 6 or any(t == text for t, _, _ in shown)):
            scroll()
            scrolled += 1
        time.sleep(1)
    picture("failed")
    print("on the screen:", [t for t, _, _ in screen()])
    raise SystemExit(f"RELEASE CHECK FAILED: '{text}' did not appear")


def tap(text, seconds=60, exact=True):
    x, y = wait(text, seconds, exact, reach=True)
    adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def tap_if_there(*texts):
    for t, x, y in screen():
        if t in texts:
            adb("shell", "input", "tap", str(x), str(y))
            time.sleep(2)
            return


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


def install(apk):
    adb("uninstall", APP)
    print(adb("install", "-r", apk).strip())
    adb("logcat", "-c")
    print(adb("shell", "am", "start", "-W", "-n", f"{APP}/app.printnest.MainActivity"))


def finish():
    log = adb("logcat", "-d")
    crashed = re.search(rf"FATAL EXCEPTION.*\n.*Process: {APP}[^\0]{{0,2000}}", log)
    if crashed or f"ANR in {APP}" in log:
        raise SystemExit("RELEASE CHECK FAILED: crash\n" + (crashed[0] if crashed else "ANR"))
    print("RELEASE CHECK PASSED")
