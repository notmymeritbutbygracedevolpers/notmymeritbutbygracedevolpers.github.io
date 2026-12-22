"""Pretends to be raw port 9100 printers and an LPD printer, and keeps what they receive in the folder given as argument.

Started as root it also answers SNMP questions the way an Epson L3150 does. That printer shows up in a network as nothing
but "port 9100", so the app has to find out by itself what it is.
"""
import os, socket, socketserver, struct, sys, threading, time

FOLDER = sys.argv[1]
os.makedirs(FOLDER, exist_ok=True)
counter = [0]


def store(kind, data):
    counter[0] += 1
    with open(f"{FOLDER}/{kind}-{counter[0]:02d}.prn", "wb") as f:
        f.write(data)


def raw(kind):
    class Handler(socketserver.BaseRequestHandler):
        def handle(self):
            data = b""
            while True:
                part = self.request.recv(65536)
                if not part:
                    break
                data += part
            if data:
                store(kind, data)
    return Handler


class SwitchedOff(socketserver.BaseRequestHandler):
    """Takes the start of a job, then drops the line without a goodbye."""
    def handle(self):
        taken = 0
        while taken < 50000:
            part = self.request.recv(8192)
            if not part:
                return
            taken += len(part)
        self.request.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack("ii", 1, 0))
        self.request.close()


class Slow(socketserver.BaseRequestHandler):
    """Reads so slowly that a job never ends."""
    def handle(self):
        while self.request.recv(512):
            time.sleep(1)


class Lpd(socketserver.StreamRequestHandler):
    def handle(self):
        ok = lambda: (self.wfile.write(b"\0"), self.wfile.flush())
        if not self.rfile.readline():
            return
        ok()
        while True:
            line = self.rfile.readline()
            if not line:
                return
            size = int(line[1:].split()[0])
            ok()
            body = self.rfile.read(size)
            self.rfile.read(1)
            ok()
            if line[0] == 3:
                store("lpd", body)


def ber(tag, value):
    size = bytes([len(value)]) if len(value) < 128 else struct.pack(">BH", 0x82, len(value))
    return bytes([tag]) + size + value


def oid(text):
    numbers = [int(n) for n in text.split(".")]
    out = bytearray([numbers[0] * 40 + numbers[1]])
    for n in numbers[2:]:
        part = [n & 127]
        while n := n >> 7:
            part.append(n & 127 | 128)
        out += bytes(reversed(part))
    return bytes(out)


def parts(data):
    """The values one level down, as (tag, content)."""
    out, at = [], 0
    while at < len(data):
        tag, size, at = data[at], data[at + 1], at + 2
        if size & 128:
            count = size & 127
            size, at = int.from_bytes(data[at:at + count], "big"), at + count
        out.append((tag, data[at:at + size]))
        at += size
    return out


class Snmp(socketserver.BaseRequestHandler):
    VALUES = {
        oid("1.3.6.1.4.1.2699.1.2.1.2.1.1.3.1"): ber(4, b"MFG:EPSON;CMD:ESCPL2,BDC,D4,D4PX,ESCPR1;MDL:L3150 Series;CLS:PRINTER;DES:EPSON L3150 Series;CID:EpsonRGB;"),
        oid("1.3.6.1.2.1.25.3.2.1.3.1"): ber(4, b"EPSON L3150 Series"),
        oid("1.3.6.1.2.1.25.3.5.1.1.1"): ber(2, b"\x03"),
        oid("1.3.6.1.2.1.25.3.5.1.2.1"): ber(4, b"\x00"),
    }

    def handle(self):
        packet, line = self.request
        version, community, (kind, body) = parts(parts(packet)[0][1])
        number, _, _, bindings = parts(body)
        name = parts(parts(bindings[1])[0][1])[0][1]
        value = self.VALUES.get(name) if kind == 0xA0 else None
        binding = ber(0x30, ber(0x30, ber(6, name) + (value or ber(5, b""))))
        problem = ber(2, b"\0") * 2 if value else ber(2, b"\2") + ber(2, b"\1")
        line.sendto(ber(0x30, ber(2, version[1]) + ber(4, community[1]) + ber(0xA2, ber(2, number[1]) + problem + binding)), self.client_address)


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


servers = [Server(("0.0.0.0", p), raw(k)) for p, k in ((9101, "pcl"), (9102, "ps"), (9103, "escpos"), (9104, "tspl"), (9107, "escpr"))] + [Server(("0.0.0.0", 9515), Lpd), Server(("0.0.0.0", 9105), SwitchedOff), Server(("0.0.0.0", 9106), Slow)]
if os.geteuid() == 0:
    servers.append(socketserver.ThreadingUDPServer(("0.0.0.0", 161), Snmp))
threads = [threading.Thread(target=s.serve_forever) for s in servers]
[t.start() for t in threads]
print("capturing", flush=True)
[t.join() for t in threads]
