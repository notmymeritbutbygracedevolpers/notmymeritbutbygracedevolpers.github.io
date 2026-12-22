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


def size():
    return tuple(map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]))


def free_area():
    """Top and bottom of what belongs to the app. A tap on the bar with the clock or on the one with Back goes to Android."""
    windows, height = adb("shell", "dumpsys", "window"), size()[1]
    dp = int(re.findall(r"density: (\d+)", adb("shell", "wm", "density"))[-1]) / 160
    clock = re.search(r"type=(?:ITYPE_STATUS_BAR|statusBars) frame=\[0,0\]\[\d+,(\d+)\]", windows)
    keys = re.search(r"type=(?:ITYPE_NAVIGATION_BAR|navigationBars) frame=\[0,([1-9]\d+)\]\[\d+,\d+\]", windows)
    return int(clock[1]) if clock else round(24 * dp), int(keys[1]) if keys else round(height - 48 * dp)


def scroll(down=True):
    width, height = size()
    low, high = height * 68 // 100, height * 30 // 100
    adb("shell", "input", "swipe", str(width // 2), str(low if down else high), str(width // 2), str(high if down else low), "600")
    time.sleep(0.5)


def fail(text):
    picture("failed")
    print("on the screen:", [t for t, _, _ in screen()])
    raise SystemExit(f"RELEASE CHECK FAILED: '{text}' did not appear")


def places(shown, text, exact):
    return [(x, y) for t, x, y in shown if t == text or (not exact and text in t)]


def wait(text, seconds=60, exact=True):
    """Where [text] is."""
    start = time.time()
    while time.time() < start + seconds:
        found = places(screen(), text, exact)
        if found:
            return found[0]
        time.sleep(1)
    fail(text)


def reach(text, seconds=60, exact=True):
    """Where [text] can be tapped. Scrolls like a person does: out from under the bars, further down, and back up from the end."""
    start = time.time()
    down, before = True, None
    while time.time() < start + seconds:
        shown = screen()
        top, bottom = free_area()
        # The title of a page can have the same word as its tab, so the lowest of both counts.
        tabs = [max((y for t, _, y in shown if t == tab), default=0) for tab in TABS]
        if min(tabs) > 0 and text not in TABS:
            bottom = min(tabs) - 60
        found = places(shown, text, exact)
        free = [(x, y) for x, y in found if top + 8 < y < bottom]
        if free:
            return free[-1] if text in TABS else free[0]
        if found:
            down = found[0][1] >= bottom
        elif time.time() < start + 6:
            time.sleep(1)
            continue
        elif shown == before:
            # Nothing has moved, so this is the end of the page.
            down = not down
        before = shown
        scroll(down)
    fail(text)


def tap(text, seconds=60, exact=True):
    x, y = reach(text, seconds, exact)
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
    # The keyboard covers half of a small screen. BACK closes it, but would leave the page if it was not there.
    if "mInputShown=false" not in adb("shell", "dumpsys", "input_method"):
        back()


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
