"""Decodes everything the virtual printers received and checks it. Usage: check_output.py CAPTURES SPOOL PICTURES"""
import glob, os, re, struct, sys
from PIL import Image, ImageChops, ImageStat

captures, spool, pictures = sys.argv[1:4]
os.makedirs(pictures, exist_ok=True)
problems = []


def check(ok, text):
    print(("ok    " if ok else "WRONG ") + text)
    if not ok:
        problems.append(text)


def rows(data, at, width, height, channels):
    out = bytearray()
    while len(out) < width * height * channels:
        repeat = data[at] + 1
        at += 1
        row = bytearray()
        while len(row) < width * channels:
            code = data[at]
            at += 1
            if code < 128:
                row += data[at:at + channels] * (code + 1)
                at += channels
            else:
                n = (257 - code) * channels
                row += data[at:at + n]
                at += n
        assert len(row) == width * channels, "row too long"
        out += row * repeat
    assert len(out) == width * height * channels, "page too long"
    return bytes(out), at


def image(pixels, width, height, channels):
    return Image.frombytes("RGB" if channels == 3 else "L", (width, height), pixels)


def pwg(path):
    data = open(path, "rb").read()
    assert data[:4] == b"RaS2"
    at, pages = 4, []
    while at < len(data):
        head = data[at:at + 1796]
        width, height = struct.unpack(">II", head[372:380])
        channels = struct.unpack(">I", head[388:392])[0] // 8
        pixels, at = rows(data, at + 1796, width, height, channels)
        pages.append((image(pixels, width, height, channels), struct.unpack(">I", head[276:280])[0]))
    return pages


def urf(path):
    data = open(path, "rb").read()
    assert data[:8] == b"UNIRAST\0"
    count = struct.unpack(">I", data[8:12])[0]
    at, pages = 12, []
    while at < len(data):
        head = data[at:at + 32]
        width, height, dpi = struct.unpack(">III", head[12:24])
        channels = head[0] // 8
        pixels, at = rows(data, at + 32, width, height, channels)
        pages.append((image(pixels, width, height, channels), dpi))
    assert count == len(pages)
    return pages


def ink(img):
    small = img.convert("L").resize((200, 280))
    return sum(1 for v in small.getdata() if v < 200) / 56000


def escpos(data):
    at, lines, width = 0, bytearray(), 0
    while at < len(data):
        if data[at:at + 2] == b"\x1b@":
            at += 2
        elif data[at:at + 2] == b"\x1bd":
            at += 3
        elif data[at:at + 2] == b"\x1dV":
            at += 4
        elif data[at:at + 4] == b"\x1dv0\0":
            width, height = struct.unpack("<HH", data[at + 4:at + 8])
            lines += data[at + 8:at + 8 + width * height]
            at += 8 + width * height
        else:
            raise ValueError(f"unexpected byte {data[at]:#x} at {at}")
    return Image.frombytes("1", (width * 8, len(lines) // width), bytes(b ^ 255 for b in lines))


class Epson:
    """Reads ESC/P-R the way the printer does, and refuses everything that is not exactly right."""
    HELLO = b"\0\0\0\x1b\x01@EJL 1284.4\n@EJL     \n"

    def __init__(self, data):
        assert data.startswith(self.HELLO), "the packet mode is not left first"
        self.pages, self.announced, self.remote = [], [], []
        at, names = len(self.HELLO), []
        remote = page = None
        while at < len(data):
            if remote:
                if data[at:at + 4] == b"\x1b\0\0\0":
                    remote, at = None, at + 4
                    continue
                size = struct.unpack("<H", data[at + 2:at + 4])[0]
                self.remote.append(data[at:at + 2].decode())
                at += 4 + size
                continue
            assert data[at] == 0x1B, f"no command at {at}"
            if data[at + 1:at + 2] == b"@":
                at += 2
                continue
            if data[at + 1:at + 3] == b"(R":
                size = struct.unpack("<H", data[at + 3:at + 5])[0]
                remote = data[at + 6:at + 5 + size] == b"REMOTE1"
                at += 5 + size
                continue
            size = struct.unpack("<I", data[at + 2:at + 6])[0]
            name, body = data[at + 6:at + 10].decode(), data[at + 10:at + 10 + size]
            assert len(body) == size, "cut off"
            at += 10 + size
            if name == "dsnd":
                self.row(page, body)
                continue
            names.append(name)
            if name == "setq":
                self.type, self.quality, self.grey = body[0], body[1], body[2]
            elif name == "setj":
                self.paper = struct.unpack(">II", body[:8])
                self.top, self.left, self.width, self.height = struct.unpack(">hhII", body[8:20])
            elif name == "sttp":
                page = bytearray(b"\xff") * (self.width * self.height * 3)
            elif name == "setn":
                self.announced.append(body[0])
            elif name == "endp":
                self.pages.append(Image.frombytes("RGB", (self.width, self.height), bytes(page)))
        count = len(self.pages)
        assert names == ["setq", "setj"] + ["sttp", "setn", "endp"] * count + ["endj"], names
        assert self.remote == ["TI", "JS", "JH", "HD", "PP", "JE"], self.remote
        assert self.announced == [min(count - 1 - i, 2) for i in range(count)], self.announced

    def row(self, page, body):
        x, y, packed, size = struct.unpack(">HHBH", body[:7])
        line = body[7:]
        assert len(line) == size and x == 0 and y < self.height
        if packed:
            out, at = bytearray(), 0
            while at < size:
                code = line[at]
                n = 257 - code if code > 127 else code + 1
                part = line[at + 1:at + 4] * n if code > 127 else line[at + 1:at + 1 + n * 3]
                at += 4 if code > 127 else 1 + n * 3
                out += part
            line = bytes(out)
        assert len(line) == self.width * 3, "row of the wrong length"
        start = y * self.width * 3
        page[start:start + len(line)] = line

    def millimetres(self):
        return [round(n / 360 * 25.4, 1) for n in (*self.paper, self.left, self.top, self.width, self.height)]


def likeness(printed, wanted):
    """0 when both show the same thing at the same place, about 0.5 when they have nothing in common."""
    def even(img):
        small = img.convert("RGB")
        box = ImageChops.invert(small.convert("L")).point(lambda v: 255 if v > 24 else 0).getbbox()
        return small.crop(box).resize((160, 220), Image.BOX)
    return sum(ImageStat.Stat(ImageChops.difference(even(printed), even(wanted))).mean) / 3 / 255


files = sorted(glob.glob(f"{spool}/*/*"))
print("spool:", [(f, os.path.getsize(f)) for f in files])
rasters = [f for f in files if open(f, "rb").read(4) == b"RaS2"]
hundred = short = 0
for path in rasters:
    try:
        pages = pwg(path)
    except (AssertionError, IndexError) as e:
        print("incomplete raster (expected for the cancelled job):", os.path.basename(path), e)
        continue
    print(os.path.basename(path), len(pages), "pages", pages[0][0].size, pages[0][1], "dpi")
    if len(pages) == 100:
        hundred += 1
    if len(pages) == 8:
        short += 1
        # Three pages two-sided, twice: the fourth side of each set is blank.
        check(ink(pages[3][0]) == 0 and ink(pages[7][0]) == 0 and ink(pages[0][0]) > 0.01, "two copies of three pages have a blank back in the right place")
        check(abs(pages[0][0].size[0] / pages[0][1] * 25.4 - 210) < 1 or abs(pages[0][0].size[0] / pages[0][1] * 25.4 - 215.9) < 1, "page width is right")
    pages[0][0].resize((620, 877)).save(f"{pictures}/pwg-{len(pages)}.png")
check(short == 1, "the short two-sided job arrived complete")
check(hundred == 1, "the 100-page job arrived complete")
apple = [f for f in files if open(f, "rb").read(7) == b"UNIRAST"]
check(len(apple) >= 1, "Apple Raster arrived")
for path in apple:
    page = urf(path)[0][0]
    check(ink(page) > 0.1 and page.mode == "RGB", "Apple Raster decodes to a colour photo")
    page.resize((620, 877)).save(f"{pictures}/urf.png")
check(any(open(f, "rb").read(5) == b"%PDF-" for f in files), "PDF arrived")
check(any("another" in os.path.basename(f).lower() for f in files), "the job from Android's own Print dialog arrived")

for kind in ("pcl", "ps", "escpos", "tspl", "lpd"):
    found = sorted(glob.glob(f"{captures}/{kind}-*.prn"))
    check(len(found) >= 1, f"{kind} data arrived")
    for path in found:
        data = open(path, "rb").read()
        if kind in ("pcl", "lpd"):
            check(data.startswith(b"\x1b%-12345X@PJL") and data.endswith(b"\x1b%-12345X"), f"{kind} job is framed correctly")
            check(data.count(b"\x1b*rC\x0c") == (2 if kind == "pcl" else 1), f"{kind} has the right number of pages")
        elif kind == "ps":
            check(data.count(b"\nshowpage\n") == 2 and data.rstrip().endswith(b"\x1b%-12345X"), "PostScript has two pages")
        elif kind == "escpos":
            receipt = escpos(data)
            check(receipt.size[0] == 384, "receipt is 384 dots wide")
            receipt.save(f"{pictures}/receipt.png")
        elif kind == "tspl":
            check(len(re.findall(rb"BITMAP 0,0,", data)) == 2, "two labels arrived")

# What an L3150 would have printed. The text pages are compared with the file, the photo with the photo.
jobs = [Epson(open(p, "rb").read()) for p in sorted(glob.glob(f"{captures}/escpr-*.prn"))]
check(len(jobs) == 3, f"three jobs reached the Epson printer ({len(jobs)})")
for n, job in enumerate(jobs):
    print("epson job", n + 1, len(job.pages), "pages, paper and area in mm:", job.millimetres(), "type", job.type, "quality", job.quality, "grey" if job.grey else "colour")
    for i, page in enumerate(job.pages):
        page.resize((page.width // 4, page.height // 4), Image.BOX).save(f"{pictures}/epson-{n + 1}-{i + 1}.png")
if len(jobs) == 3:
    text, photo, mono = jobs
    import pymupdf
    source = pymupdf.open("app/src/androidTest/assets/ten.pdf")
    check(len(text.pages) == 3 and (text.type, text.quality, text.grey) == (0, 1, 0), "three pages of text on plain paper")
    for i, page in enumerate(text.pages):
        wanted = source[i].get_pixmap(dpi=200)
        off = likeness(page, Image.frombytes("RGB", (wanted.width, wanted.height), wanted.samples))
        check(off < 0.02, f"text page {i + 1} looks like the file ({off:.4f})")
    original = Image.open("app/src/androidTest/assets/photo.jpg")
    check(photo.paper == (1440, 2160) and (photo.top, photo.left) == (-42, -36) and photo.quality == 2 and photo.type != 0, "the photo reaches over all edges of 4 x 6 paper")
    off = likeness(photo.pages[0], original.rotate(90, expand=True)) if photo.pages[0].width < photo.pages[0].height else 1
    print("the photo against the file:", round(off, 4), "turned the other way:", round(likeness(photo.pages[0], original.rotate(-90, expand=True)), 4))
    check(min(off, likeness(photo.pages[0], original.rotate(-90, expand=True))) < 0.06, "the photo has the right colours and is not mirrored")
    red, green, blue = mono.pages[0].split()
    same = ImageChops.difference(red, green).getextrema() == ImageChops.difference(red, blue).getextrema() == (0, 0)
    check(mono.grey == 1 and same and ink(mono.pages[0]) > 0.05, "the black and white job has no colours")
print("PROBLEMS:", problems or "none")
sys.exit(1 if problems else 0)
