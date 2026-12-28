"""Creates the files that the emulator tests open. Run from the project folder: python3 ci/fixtures.py"""
import io, os, re, shutil
import pymupdf
from PIL import Image, ImageDraw, ImageFilter
import people

OUT = "app/src/androidTest/assets"
os.makedirs(OUT, exist_ok=True)
for name in ("sample.docx", "sample.xlsx", "sample.pptx"):
    shutil.copy(f"convert/office/src/test/resources/{name}", OUT)


def pdf(path, pages, **options):
    doc = pymupdf.open()
    for n in range(1, pages + 1):
        page = doc.new_page(width=595, height=842)
        page.insert_text((60, 90), f"Page {n} of {pages}", fontsize=30)
        page.draw_rect((60, 120, 535, 125), fill=(0, 0.68, 0.94), color=None)
        for line in range(30):
            page.insert_text((60, 160 + line * 20), f"Line {line + 1}: the quick brown fox jumps over the lazy dog 0123456789", fontsize=11)
        page.draw_circle((480, 760), 30 + n % 20, fill=(0.92, 0, 0.55), color=None)
    doc.save(path, **options)


pdf(f"{OUT}/ten.pdf", 10)
pdf(f"{OUT}/hundred.pdf", 100)
pdf(f"{OUT}/locked.pdf", 2, encryption=pymupdf.PDF_ENCRYPT_AES_256, owner_pw="owner", user_pw="secret")
data = open(f"{OUT}/ten.pdf", "rb").read()
open(f"{OUT}/broken.pdf", "wb").write(data[:600])
open(f"{OUT}/notes.txt", "w", encoding="utf-8").write("வணக்கம் நமஸ்தே नमस्ते നമസ്കാരം Hello\n" + "\n".join(f"Line {i}: some plain text that is long enough to wrap when the page is narrow, which it is." for i in range(90)))
open(f"{OUT}/table.csv", "w", encoding="utf-8").write("Name,Ward,Note\n" + "\n".join(f'"Person {i}",{i % 7},"Says ""hello"""' for i in range(40)))


def photo(w, h, sky=(120, 190, 235), sun=(255, 212, 0), hill=(0, 120, 170), front=(200, 30, 110)):
    img = Image.new("RGB", (w, h), sky)
    d = ImageDraw.Draw(img)
    d.ellipse((w * 0.65, h * 0.12, w * 0.82, h * 0.12 + w * 0.17), fill=sun)
    d.polygon([(0, h), (w * 0.35, h * 0.4), (w * 0.7, h)], fill=hill)
    d.polygon([(w * 0.3, h), (w * 0.68, h * 0.55), (w, h)], fill=front)
    return img


photo(1600, 1200).save(f"{OUT}/photo.jpg", quality=90)
photo(1200, 1600).save(f"{OUT}/photo-0.jpg", quality=88)
photo(1600, 1200, (255, 214, 170), (255, 120, 60), (150, 70, 120), (70, 40, 90)).save(f"{OUT}/photo-1.jpg", quality=88)
photo(1200, 1600, (20, 33, 61), (240, 240, 250), (40, 90, 130), (0, 160, 150)).save(f"{OUT}/photo-2.jpg", quality=88)
photo(1600, 1200, (205, 235, 200), (255, 230, 90), (60, 140, 80), (20, 95, 70)).save(f"{OUT}/photo-3.jpg", quality=88)
people.save(OUT)
photo(8160, 6120).save(f"{OUT}/photo50mp.jpg", quality=80)

# A sheet of paper photographed at an angle on a dark table, with a shadow.
paper = Image.new("RGB", (1000, 1400), (244, 240, 230))
d = ImageDraw.Draw(paper)
for i in range(38):
    d.rectangle((90, 120 + i * 32, 90 + (820 if i % 5 else 520), 132 + i * 32), fill=(50, 50, 60))
corners = [(260, 180), (1180, 240), (1290, 1480), (150, 1390)]
source = [(0, 0), (1000, 0), (1000, 1400), (0, 1400)]
import numpy as np
rows = []
for (x, y), (u, v) in zip(corners, source):
    rows += [[x, y, 1, 0, 0, 0, -u * x, -u * y], [0, 0, 0, x, y, 1, -v * x, -v * y]]
coefficients = np.linalg.solve(np.array(rows, float), np.array([c for p in source for c in p], float))
table = Image.new("RGB", (1440, 1680), (70, 52, 40))
mask = paper.convert("L").point(lambda _: 255).transform(table.size, Image.PERSPECTIVE, tuple(coefficients), Image.BICUBIC)
table.paste(paper.transform(table.size, Image.PERSPECTIVE, tuple(coefficients), Image.BICUBIC), (0, 0), mask)
shade = Image.linear_gradient("L").resize(table.size).point(lambda v: 150 + v * 105 // 255)
Image.composite(table, Image.new("RGB", table.size), shade).filter(ImageFilter.GaussianBlur(1)).save(f"{OUT}/page-photo.jpg", quality=88)
# Policies with made-up people, set like the real ones. The unit tests of the reader hold the words and their places.
def policy(name, path):
    source = open("core/policy/src/test/kotlin/app/printnest/core/policy/Layouts.kt", encoding="utf-8").read()
    part = source[source.index(f"fun {name}()"):]
    part = part[:part.index("\n    )\n")]
    doc = pymupdf.open()
    for sheet in part.split("Sheet()")[1:]:
        page = doc.new_page(width=595, height=842)
        for x, y, text in re.findall(r'\.at\(([\d.]+), ([\d.]+), "((?:[^"\\]|\\.)*)"', sheet):
            words = re.sub(r"\\u([0-9A-Fa-f]{4})", lambda m: chr(int(m[1], 16)), text)
            # The fonts of every PDF reader have no Hindi. The words beside it are in English too.
            words = re.sub(r"[^\x20-\x7e]+", "", words).strip()
            page.insert_text((float(x), float(y)), words, fontsize=8)
        page.draw_rect((40, 700, 555, 760), fill=(0.93, 0.96, 1), color=(0.1, 0.3, 0.7))
        page.insert_text((60, 735), "Specimen for tests. No real policy.", fontsize=12)
    doc.save(path)


policy("nationalMotor", f"{OUT}/policy.pdf")
policy("nationalHealth", f"{OUT}/policy-health.pdf")
shutil.copy("ci/cover-in-chrome.png", OUT)
# A scan: a page of letters that is only a picture.
letters = pymupdf.open(f"{OUT}/ten.pdf")[1].get_pixmap(dpi=150)
scan = pymupdf.open()
scan.new_page(width=595, height=842).insert_image((0, 0, 595, 842), stream=letters.tobytes("jpeg"))
scan.save(f"{OUT}/old-letter.pdf")
print(sorted((f, os.path.getsize(f"{OUT}/{f}")) for f in os.listdir(OUT)))
