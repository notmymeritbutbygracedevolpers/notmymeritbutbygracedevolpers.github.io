"""Prints small copies of the screen pictures into the log, so they can be looked at there. Usage: pictures.py FOLDER [PART OF THE NAME ...]"""
import base64, glob, io, os, sys
from PIL import Image

names = sorted(f for f in glob.glob(f"{sys.argv[1]}/**/*.png", recursive=True) if len(sys.argv) < 3 or any(p in os.path.basename(f) for p in sys.argv[2:]))
COLUMNS, HEIGHT = 6, 620
for start in range(0, len(names), COLUMNS):
    shown = [Image.open(f).convert("RGB") for f in names[start:start + COLUMNS]]
    small = [i.resize((max(1, i.width * HEIGHT // i.height), HEIGHT), Image.LANCZOS) for i in shown]
    sheet = Image.new("RGB", (sum(i.width + 8 for i in small), HEIGHT), (255, 0, 255))
    x = 0
    for i in small:
        sheet.paste(i, (x, 0))
        x += i.width + 8
    data = io.BytesIO()
    sheet.save(data, "JPEG", quality=62)
    print("PICTURE", ",".join(os.path.basename(f)[:-4] for f in names[start:start + COLUMNS]))
    text = base64.b64encode(data.getvalue()).decode()
    for at in range(0, len(text), 4000):
        print("P64", text[at:at + 4000])
    print("PICTURE END")
