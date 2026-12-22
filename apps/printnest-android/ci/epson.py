"""Understands ESC/P-R, the language of Epson inkjets. Written for the checks, independent of the app."""
import re, struct
from PIL import Image, ImageChops, ImageStat


class Epson:
    """Reads ESC/P-R the way the printer does, and refuses everything that is not exactly right."""
    HELLO = b"\0\0\0\x1b\x01@EJL 1284.4\n@EJL     \n"

    @classmethod
    def split(cls, data):
        """The jobs in one stream, one after the other."""
        starts = [m.start() for m in re.finditer(re.escape(cls.HELLO), data)]
        assert not data or starts[:1] == [0], "the stream does not begin with a job"
        return [data[a:b] for a, b in zip(starts, starts[1:] + [len(data)])]

    def __init__(self, data, cancelled=False):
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
        assert cancelled or self.announced == [min(count - 1 - i, 2) for i in range(count)], self.announced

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
