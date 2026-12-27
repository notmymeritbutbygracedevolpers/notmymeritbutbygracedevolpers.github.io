"""A pretend Epson scanner that speaks ESC/I-2, over the network (port 1865) or behind the virtual USB cable.

It answers like the glass of an L3150. The page on the glass is drawn at the wanted sharpness, with marks at known
places, so that a test can check size, position and colour of what an app makes of it.
Usage: epson_scanner.py [PORT] [LOG]
"""
import io, re, socket, struct, sys, threading
from PIL import Image, ImageDraw, ImageFont

ACK, NAK = b"\x06", b"\x15"
WIDTH, HEIGHT = 850, 1170  # hundredths of an inch
PART = 65536


def block(word, facts=b"", more=0):
    return (word.ljust(4).encode() + b"x%07x" % more + facts + b"#---").ljust(64, b"\0")


def words(text):
    return b"h%03x" % len(text) + text.encode()


def page(dpi, area, color):
    """The sheet on the glass: a frame 10 mm from the edges, four coloured fields, a grey scale and some text."""
    left, top, width, height = area
    mm = dpi / 25.4
    img = Image.new("RGB", (width, height), (244, 243, 238))
    d = ImageDraw.Draw(img)

    def box(x, y, w, h, **how):
        d.rectangle([x * mm - left, y * mm - top, (x + w) * mm - left, (y + h) * mm - top], **how)
    box(10, 10, 190, 277, outline=(20, 20, 20), width=max(1, round(0.6 * mm)))
    for i, c in enumerate([(210, 30, 40), (30, 140, 60), (30, 60, 180), (240, 200, 20)]):
        box(20 + i * 42, 20, 38, 30, fill=c)
    for i in range(11):
        box(20 + i * 15.4, 60, 15.4, 12, fill=(i * 24, i * 24, i * 24))
    try:
        font = ImageFont.truetype("DejaVuSans.ttf", max(6, round(6 * mm)))
    except OSError:
        font = ImageFont.load_default()
    for i in range(12):
        d.text((20 * mm - left, (85 + i * 14) * mm - top), "Line %d  The quick brown fox 0123456789" % (i + 1), fill=(25, 25, 30), font=font)
    return img if color else img.convert("L")


class Scanner:
    """Takes the bytes of one cable or one connection and holds the answers until they are collected."""

    def __init__(self, log=print):
        self.log, self.out, self.want, self.word = log, bytearray(), 0, ""
        self.inside, self.job, self.parts, self.size, self.busy = False, None, [], (0, 0), 1

    def write(self, data):
        if self.want:
            self.want = 0
            return self.parameters(data)
        if data == b"\x1cX":
            self.inside = True
            self.out += ACK
        elif not self.inside:
            self.out += NAK
        elif len(data) == 12 and data[4:5] == b"x":
            self.word, self.want = data[:4].decode(), int(data[5:12], 16)
            if not self.want:
                self.command(self.word)
        else:
            self.log("scanner: odd data %r" % data[:20])
            self.out += block("UNKN")

    def answer(self, word, facts):
        self.out += block(word, more=len(facts)) + facts

    def command(self, word):
        self.log("scanner: " + word)
        if word == "INFO":
            if self.busy:  # The first question comes too early, as after switching on.
                self.busy -= 1
                self.out += block(word, b"#nrdBUSY")
                return
            self.answer(word, b"#PRD" + words("PID 1143") + b"#VER" + words("1.00") + b"#S/N" + words("TEST#00001") +
                        b"#FB AREAi%07di%07d#FB RESOi0001200#FB ALGNLEFT#---" % (WIDTH, HEIGHT))
        elif word == "CAPA":
            self.answer(word, b"#FB #COLLISTC024M008M001#FMTLISTRAW JPG #JPGRANGd001d100#GMMLISTUG10UG18UG22#RSMLISTd075d150d300d600i0001200#BSZRANGi0065536i1048576#---")
        elif word == "RESA":
            self.answer(word, b"#FB #COLM008#---")
        elif word == "STAT":
            self.out += block(word)
        elif word == "TRDT":
            self.out += block(word)
            self.draw()
        elif word == "IMG ":
            if self.parts:
                part = self.parts.pop(0)
                self.out += block(word, b"#typIMGA" + self.start, len(part)) + part
                self.start = b""
            else:
                self.out += block(word, b"#peni%07di%07d#lftd000#typIMGA" % self.size)
        elif word == "CAN ":
            self.parts = []
            self.out += block(word)
        elif word == "FIN ":
            self.inside = False
            self.out += block(word)
        else:
            self.out += block("UNKN")

    def parameters(self, data):
        text = data.decode("latin1")
        self.log("scanner: %s %s" % (self.word, text.split("#GMT")[0]))
        area = re.search(r"#ACQi(\d{7})i(\d{7})i(\d{7})i(\d{7})", text)
        dpi = re.search(r"#RSM[di](\d+)", text)
        fits = area and dpi and int(area[3]) % 8 == 0 and int(area[1]) + int(area[3]) <= WIDTH * int(dpi[1]) // 100 + 8 and int(area[2]) + int(area[4]) <= HEIGHT * int(dpi[1]) // 100 + 1
        self.job = (int(dpi[1]), tuple(int(area[i]) for i in range(1, 5)), "#COLC024" in text, "#FMTJPG" in text) if fits else None
        self.out += block(self.word, b"#parOK  " if fits else b"#parFAIL")

    def draw(self):
        dpi, area, color, jpeg = self.job
        img, buffer = page(dpi, area, color), io.BytesIO()
        if jpeg:
            img.save(buffer, "JPEG", quality=90, dpi=(dpi, dpi))
        data = buffer.getvalue() if jpeg else img.tobytes()
        self.size, self.start = img.size, b"#psti%07di%07di%07d" % (img.size[0], 0, img.size[1])
        self.parts = [data[i:i + PART] for i in range(0, len(data), PART)]

    def read(self, count):
        """What is there, but never more than was asked for."""
        part = bytes(self.out[:count])
        del self.out[:count]
        return part


def packet(kind, body=b""):
    return b"IS" + struct.pack(">HHIH", kind, 12, len(body), 0) + body


def serve(line, log):
    def exactly(n):
        data = b""
        while len(data) < n:
            more = line.recv(n - len(data))
            if not more:
                raise ConnectionError
            data += more
        return data
    scanner = Scanner(log)
    line.sendall(packet(0x8000, b"\x00\x0c\x00\x00\x00"))
    try:
        while True:
            head = exactly(12)
            kind, _, size = struct.unpack(">HHI", head[2:10])
            body = exactly(size)
            if kind == 0x2100:
                line.sendall(packet(0xA100, ACK))
            elif kind == 0x2101:
                line.sendall(packet(0xA101, ACK))
            elif kind == 0x2000:
                length, answer = struct.unpack(">II", body[:8])
                if length:
                    scanner.write(body[8:8 + length])
                line.sendall(packet(0xA000, scanner.read(answer)))
    except (ConnectionError, OSError):
        log("scanner: line closed")


def main():
    port = int(sys.argv[1]) if len(sys.argv) > 1 else 1865
    target = open(sys.argv[2], "a", buffering=1) if len(sys.argv) > 2 else sys.stdout
    door = socket.socket()
    door.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    door.bind(("0.0.0.0", port))
    door.listen(4)
    while True:
        line, _ = door.accept()
        threading.Thread(target=serve, args=(line, lambda text: print(text, file=target)), daemon=True).start()


if __name__ == "__main__":
    main()
