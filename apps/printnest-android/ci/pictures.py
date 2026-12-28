"""Prints small copies of the screen pictures into the log, so they can be looked at there. Usage: pictures.py FOLDER [PART OF THE NAME ...]"""
import base64, glob, io, os, sys
from PIL import Image

names = sorted(f for f in glob.glob(f"{sys.argv[1]}/**/*.png", recursive=True) if len(sys.argv) < 3 or any(p in os.path.basename(f) for p in sys.argv[2:]))
COLUMNS, HEIGHT, LARGE = 6, 620, 1900
# A sheet with many small widgets or cards is only of use when it is large.
many = [f for f in names if "-widgets-" in f or "-board-real" in f]
names = [f for f in names if f not in many]
for group in [names[start:start + COLUMNS] for start in range(0, len(names), COLUMNS)] + [[f] for f in many]:
    high = LARGE if group[0] in many else HEIGHT
    shown = [Image.open(f).convert("RGB") for f in group]
    small = [i.resize((max(1, i.width * high // i.height), high), Image.LANCZOS) for i in shown]
    sheet = Image.new("RGB", (sum(i.width + 8 for i in small), high), (255, 0, 255))
    x = 0
    for i in small:
        sheet.paste(i, (x, 0))
        x += i.width + 8
    data = io.BytesIO()
    sheet.save(data, "JPEG", quality=62)
    print("PICTURE", ",".join(os.path.basename(f)[:-4] for f in group))
    text = base64.b64encode(data.getvalue()).decode()
    for at in range(0, len(text), 4000):
        print("P64", text[at:at + 4000])
    print("PICTURE END")
