"""Decodes what the virtual USB printer received and compares it with the files that were printed. Usage: check_usb.py CAPTURES PICTURES"""
import os, struct, sys
import pymupdf
from PIL import Image, ImageChops
from epson import Epson, likeness

captures, pictures = sys.argv[1:3]
os.makedirs(pictures, exist_ok=True)
problems = []
ASSETS = "app/src/androidTest/assets"
book = pymupdf.open(f"{ASSETS}/ten.pdf")


def check(ok, text):
    print(("ok    " if ok else "WRONG ") + text)
    if not ok:
        problems.append(text)


def data(name):
    try:
        return open(f"{captures}/{name}.prn", "rb").read()
    except FileNotFoundError:
        problems.append(f"{name} is missing")
        return b""


def job(name, count, cancelled=False):
    """The only job in a file. None when there is anything else in it."""
    try:
        parts = Epson.split(data(name))
        assert len(parts) == count, f"{len(parts)} jobs instead of {count}"
        jobs = [Epson(p, cancelled and i == 0) for i, p in enumerate(parts)]
    except (AssertionError, IndexError, KeyError, struct.error) as e:
        check(False, f"{name}: {e}")
        return None
    for i, j in enumerate(jobs):
        for n, page in enumerate(j.pages[:2]):
            page.resize((page.width // 4, page.height // 4), Image.BOX).save(f"{pictures}/{name}-{i + 1}-{n + 1}.png")
    return jobs


def same_pages(name, jobs, first, count):
    """Every page has to look like the page of the file. A lost or repeated block would shift or spoil everything after it."""
    if not jobs:
        return
    pages = jobs[-1].pages
    check(len(pages) == count, f"{name}: {len(pages)} of {count} pages")
    worst = 0
    for i, page in enumerate(pages):
        wanted = book[first + i].get_pixmap(dpi=200)
        worst = max(worst, likeness(page, Image.frombytes("RGB", (wanted.width, wanted.height), wanted.samples)))
    check(worst < 0.02, f"{name}: all pages look like the file (largest difference {worst:.4f})")


check(data("usb-nothing") == b"", "nothing is sent to the printer before the user prints")
same_pages("usb-text", job("usb-text", 1), 0, 10)
photo = job("usb-photo", 1)
if photo:
    p = photo[0]
    check(p.paper == (1440, 2160) and (p.top, p.left) == (-42, -36) and p.quality == 2, f"usb-photo: borderless 4 x 6, {p.millimetres()}")
    original = Image.open(f"{ASSETS}/photo.jpg")
    off = min(likeness(p.pages[0], original.rotate(turn, expand=True)) for turn in (90, -90))
    check(off < 0.06, f"usb-photo: it is the photo, in its colours ({off:.4f})")
same_pages("usb-paper", job("usb-paper", 1), 0, 4)
cut = data("usb-cut")
try:
    Epson(cut)
    check(False, "usb-cut: the job was complete before the cable was pulled, so this proves nothing")
except (AssertionError, IndexError, struct.error):
    check(len(cut) > 20000, f"usb-cut: the cable was pulled in the middle of a job, after {len(cut)} bytes")
same_pages("usb-again", job("usb-again", 1), 0, 10)
again = job("usb-next", 1)
check(bool(again) and len(again[0].pages) == 1, "usb-next: a photo after plugging in again")
after = job("usb-cancel", 2, cancelled=True)
if after:
    check(len(after[0].pages) < 10, f"usb-cancel: the cancelled job ends after {len(after[0].pages)} pages, in the proper way")
    same_pages("usb-cancel, the next job", after, 4, 1)
shared = job("usb-shared", 1)
check(bool(shared) and len(shared[0].pages) == 1, "usb-shared: one whole photo, although another app was holding the printer")
for name, what in (("usb-test-page", "the test page"), ("usb-release", "the test page of the finished APK")):
    found = job(name, 1)
    if found:
        page = found[0].pages[0]
        small = page.convert("L").resize((page.width // 8, page.height // 8), Image.BOX)
        ink = sum(1 for v in small.getdata() if v < 200) / (small.width * small.height)
        check(len(found[0].pages) == 1 and 0.005 < ink < 0.6, f"{name}: {what}, {ink:.1%} of it is printed")
photos = job("usb-photo-page", 1)
if photos:
    p = photos[0]
    page = p.pages[0]
    left, top, right, bottom = ImageChops.invert(page.convert("L")).point(lambda v: 255 if v > 24 else 0).getbbox()
    mm = 25.4 / 360
    edges = [(p.left + left) * mm, (p.top + top) * mm, (p.paper[0] - p.left - right) * mm, (p.paper[1] - p.top - bottom) * mm]
    print("usb-photo-page: white edges in mm:", [round(e, 2) for e in edges])
    side = min(edges[0], edges[1])
    check(abs(side - 5) < 0.3 and abs(edges[0] - edges[2]) < 0.4 and abs(edges[1] - edges[3]) < 0.4, f"usb-photo-page: the margin is {side:.2f} mm on the paper, as chosen, and the photos are in the middle")
print("PROBLEMS:", problems or "none")
sys.exit(1 if problems else 0)
