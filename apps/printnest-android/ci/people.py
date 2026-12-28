"""Portraits of nobody, for the tests: a head, a neck and shoulders, shaded as if a lamp stood at the left. The finder for people in photos takes them for
real ones, and because they are drawn here, it is known for every dot whether it belongs to the person."""
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

LIGHT = np.array([-0.45, -0.5, 0.74], np.float32)
FRONT = dict(skin=(206, 150, 114), hair=(34, 26, 24), shirt=(44, 84, 150), wall=(196, 204, 198), long=True)


def portrait(skin, hair, shirt, wall, long=False, beard=False, glasses=False, seed=7, width=720, height=900):
    """The picture, and a mask that is white where the person is."""
    y, x = np.mgrid[0:height, 0:width].astype(np.float32)
    lit = (1 + 0.14 * (0.5 - x / width) - 0.12 * y / height)[..., None]
    out = np.array(wall, np.float32) * lit
    # A shelf and a picture behind the person, because no wall at home is empty.
    out[600:616] = np.array((120, 86, 60)) * lit[600:616]
    out[80:260, 520:680], out[95:245, 535:665] = (96, 110, 140), (200, 180, 140)
    person = np.zeros((height, width), np.float32)

    def body(cx, cy, rx, ry, color, power=2.0, gloss=0.0, above=None, below=None):
        """One rounded thing. [above] and [below] cut it off at a height."""
        nonlocal out, person
        u, v = (x - cx) / rx, (y - cy) / ry
        r = np.abs(u) ** power + np.abs(v) ** power
        n = np.stack([u, v, np.sqrt(np.clip(1 - r, 0, 1))], -1)
        shade = np.clip((n / np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-4) * LIGHT).sum(-1), 0, 1)
        lit = np.array(color, np.float32) * (0.42 + 0.72 * shade)[..., None] + 255 * gloss * (shade ** 18)[..., None]
        a = np.clip((1 - r) * min(rx, ry) / 3.2, 0, 1)
        if above is not None:
            a = a * np.clip((above - y) / 6, 0, 1)
        if below is not None:
            a = a * np.clip((y - below) / 10, 0, 1)
        out = out * (1 - a[..., None]) + lit * a[..., None]
        person = np.maximum(person, a)

    cx, dark = width * 0.47, tuple(c * 0.86 for c in skin)
    if long:
        body(cx, 440, 178, 280, hair, 2.3)
    else:
        body(cx, 350, 156, 176, hair, 2.2)
    body(cx, 640, 70, 150, dark)
    body(cx, 985, 316, 330, shirt, 2.6)
    for s in (-1, 1):
        body(cx + s * 40, 712, 74, 40, (232, 236, 240))
        body(cx + s * 142, 420, 26, 44, tuple(c * (0.9 - 0.04 * s) for c in skin))
    body(cx, 408, 140, 186, skin, 2.15, 0.10)
    if beard:
        body(cx, 470, 139, 128, tuple(c * 0.9 + 14 for c in hair), 2.2, below=486)
    body(cx, 268, 152, 92, hair, 2.2, 0.05, above=300)
    img = Image.fromarray(np.clip(out, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(img, "RGBA")
    shadow = tuple(int(c * 0.56) for c in skin)
    for s in (-1, 1):
        ex = cx + s * 56
        d.ellipse([ex - 27, 384, ex + 27, 412], fill=(244, 240, 236, 255))
        d.ellipse([ex - 12, 385, ex + 12, 411], fill=(58, 36, 24, 255))
        d.ellipse([ex - 5, 392, ex + 5, 404], fill=(8, 6, 6, 255))
        d.ellipse([ex + 1, 389, ex + 6, 394], fill=(255, 255, 255, 230))
        d.arc([ex - 30, 378, ex + 30, 420], 190, 350, fill=(60, 34, 24, 255), width=5)
        d.line([(ex - 34, 362), (ex, 350), (ex + 34, 360)], fill=tuple(int(c * 0.9) for c in hair) + (235,), width=10, joint="curve")
        if glasses:
            d.rounded_rectangle([ex - 44, 366, ex + 44, 430], 20, outline=(30, 34, 44, 255), width=6)
    if glasses:
        d.line([(cx - 14, 392), (cx + 14, 392)], fill=(30, 34, 44, 255), width=6)
    d.polygon([(cx - 8, 400), (cx - 24, 468), (cx, 478), (cx + 26, 466), (cx + 8, 400)], fill=shadow + (60,))
    for s in (-1, 1):
        d.ellipse([cx + s * 13 - 7, 462, cx + s * 13 + 7, 472], fill=shadow + (200,))
    d.chord([cx - 48, 498, cx + 48, 548], 8, 172, fill=(158, 72, 66, 255))
    d.arc([cx - 48, 498, cx + 48, 540], 10, 170, fill=(120, 44, 40, 255), width=4)
    grain = np.random.default_rng(seed).normal(0, 3.0, (height, width, 1))
    shown = np.asarray(img.filter(ImageFilter.GaussianBlur(1.1)), np.float32) + grain
    return Image.fromarray(np.clip(shown, 0, 255).astype(np.uint8)), Image.fromarray((person * 255).astype(np.uint8))


PEOPLE = [
    dict(FRONT, shirt=(150, 40, 84), wall=(214, 206, 190)),
    dict(skin=(178, 124, 88), hair=(44, 40, 40), shirt=(236, 236, 232), wall=(168, 190, 206), beard=True),
    dict(skin=(214, 160, 126), hair=(48, 30, 22), shirt=(30, 116, 104), wall=(222, 214, 200), long=True, glasses=True),
    dict(skin=(160, 108, 76), hair=(26, 24, 26), shirt=(70, 78, 94), wall=(206, 212, 196), beard=True, glasses=True),
    dict(skin=(194, 138, 100), hair=(120, 116, 114), shirt=(88, 120, 62), wall=(188, 198, 214), glasses=True),
    dict(skin=(216, 164, 130), hair=(96, 92, 92), shirt=(120, 70, 140), wall=(216, 200, 196), long=True),
    dict(skin=(186, 130, 92), hair=(22, 20, 22), shirt=(202, 96, 40), wall=(194, 208, 208)),
]


def save(folder):
    picture, mask = portrait(**FRONT)
    picture.save(f"{folder}/portrait.jpg", quality=92)
    mask.save(f"{folder}/portrait-mask.png")
    for i, one in enumerate(PEOPLE):
        portrait(**one, seed=i)[0].resize((480, 600), Image.LANCZOS).save(f"{folder}/face-{i}.jpg", quality=88)
