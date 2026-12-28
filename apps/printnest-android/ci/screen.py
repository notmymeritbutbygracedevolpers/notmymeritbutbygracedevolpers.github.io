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
    if any(text in TABS and (x, y) == (0, 0) for text, x, y in found):
        # On Android 11 and a screen with a notch, the tool forgets where things are that stand right above the bar with Back.
        (width, _), bottom, dp = size(), free_area()[1], density()
        side = 23 * dp
        place = {tab: (round(side + (i + 0.5) * (width - 2 * side) / len(TABS)), round(bottom - 48 * dp)) for i, tab in enumerate(TABS)}
        found = [(t, *place[t]) if t in TABS and (x, y) == (0, 0) else (t, x, y) for t, x, y in found]
    return found


def picture(name):
    with open(f"{folder}/release-{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


TABS = ("Home", "Create", "Printers", "Queue")


def size():
    return tuple(map(int, re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))[-1]))


def density():
    return int(re.findall(r"density: (\d+)", adb("shell", "wm", "density"))[-1]) / 160


def free_area():
    """Top and bottom of what belongs to the app. A tap on the bar with the clock or on the one with Back goes to Android."""
    windows, (width, height) = adb("shell", "dumpsys", "window"), size()
    dp = density()
    # Android lists these bars for other positions of the phone too, and with the size that they have when they are pulled down.
    clock = [int(h) for h in re.findall(rf"type=(?:ITYPE_STATUS_BAR|statusBars) frame=\[0,0\]\[{width},(\d+)\]", windows) if 0 < int(h) < height // 8]
    keys = [int(h) for h in re.findall(rf"type=(?:ITYPE_NAVIGATION_BAR|navigationBars) frame=\[0,(\d+)\]\[{width},{height}\]", windows) if height * 7 // 8 < int(h) < height]
    return max(clock, default=round(24 * dp)), min(keys, default=round(height - 48 * dp))


def scroll(pixels):
    """Moves the page up by about so many pixels, or down when the number is negative. Slowly, so that it does not run on."""
    width, height = size()
    half = max(-height * 19 // 100, min(height * 19 // 100, pixels // 2))
    if abs(half) < 40:
        half = 40 if half >= 0 else -40
    adb("shell", "input", "swipe", str(width // 2), str(height // 2 + half), str(width // 2), str(height // 2 - half), "1200")
    time.sleep(0.5)


def fail(text):
    picture("failed")
    print("on the screen:", [t for t, _, _ in screen()])
    print("size", size(), "between", free_area(), [place for place in screen() if place[0] in TABS])
    raise SystemExit(f"RELEASE CHECK FAILED: '{text}' did not appear")


def places(shown, text, exact):
    return [(x, y) for t, x, y in shown if t == text or (not exact and text in t)]


def seen(text, seconds, exact=True):
    """Where [text] is, or None when it does not come in time."""
    start = time.time()
    while time.time() < start + seconds:
        found = places(screen(), text, exact)
        if found:
            return found[0]
        time.sleep(1)
    return None


def wait(text, seconds=60, exact=True):
    """Where [text] is."""
    return seen(text, seconds, exact) or fail(text)


def reach(text, seconds=150, exact=True):
    """Where [text] can be tapped. Scrolls like a person does: out from under the bars, further down, and back up from the end."""
    start = time.time()
    down, before, still = True, None, 0
    while time.time() < start + seconds:
        shown = screen()
        top, bottom = free_area()
        # The title of a page can have the same word as its tab, so the lowest of both counts.
        tabs = [max((y for t, _, y in shown if t == tab), default=0) for tab in TABS]
        if min(tabs) > 0 and text not in TABS:
            bottom = min(tabs) - 60
        found = places(shown, text, exact)
        if found and text in TABS:
            # Tabs never scroll. The lowest is the tab, a higher one is a title with the same word.
            return max(found, key=lambda place: place[1])
        free = [(x, y) for x, y in found if top + 8 < y < bottom]
        if free:
            return free[0]
        if found:
            # Android 11 gives no place for what is half hidden by the bar with Back. It stands at the lower end.
            scroll((found[0][1] or bottom) - (top + bottom) // 2)
            continue
        if time.time() < start + 6:
            time.sleep(1)
            continue
        still = still + 1 if shown == before else 0
        if still == 2:
            # Nothing has moved twice, so this is the end of the page.
            down, still = not down, 0
        before = shown
        print(f"looking for {text}, {'down' if down else 'up'} from", [t for t, _, _ in shown][:3], flush=True)
        scroll(size()[1] if down else -size()[1])
    fail(text)


def finger(x, y):
    """A touch on the glass of the emulator. On Android 11 a tap of the tool `input` does not say that it comes from a finger."""
    for down in (1, 0):
        answer = adb("emu", "event", "mouse", str(x), str(y), "0", str(down)).strip()
        if answer != "OK":
            print("the emulator says:", answer, flush=True)
        time.sleep(0.12)


def tap(text, seconds=150, exact=True, touch=None):
    """[touch] is what presses the place, when it must not be the tool `input`."""
    x, y = reach(text, seconds, exact)
    print(f"tap {text} at {x},{y}", flush=True)
    if touch:
        touch(x, y)
    else:
        adb("shell", "input", "tap", str(x), str(y))
    time.sleep(1.5)


def enter(text):
    """Goes to [text] with the arrows of a keyboard and presses Enter there."""
    for step in range(24):
        adb("shell", "input", "keyevent", "KEYCODE_TAB" if step % 6 == 5 else "KEYCODE_DPAD_DOWN")
        place = seen(text, 5)
        spots = [tuple(map(int, spot)) for spot in re.findall(r'focused="true"[^>]*bounds="\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]"', adb("exec-out", "cat", "/sdcard/screen.xml"))]
        print("the keyboard is at", spots, flush=True)
        if place and any(a <= place[0] <= c and b <= place[1] <= d and d - b < size()[1] // 2 for a, b, c, d in spots):
            adb("shell", "input", "keyevent", "KEYCODE_ENTER")
            return
    print("the keyboard never got to", text, flush=True)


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
