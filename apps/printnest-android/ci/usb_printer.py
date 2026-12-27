"""A USB printer made of software. Linux takes it for a real one, and the emulator hands it on to Android.

Usage (as root, with the kernel module vhci_hcd): usb_printer.py FOLDER
It describes itself field by field like a real Epson L3150, as an owner has published it (forums.freebsd.org, thread
"Epson L3150 Printer Scanner"): a scanner, the printer and "EPSON Utility" on one cable. It answers questions about its
identity and its paper, and keeps what it is sent. Port 9200 takes one command on each connection:
  plug / unplug     pull the cable out and put it in again
  pause / resume    stop taking data because the paper is out, and go on
  save NAME         write everything received since the last save to FOLDER/NAME.prn
  state             tells how many bytes have arrived and how often the printer was reset
  scans             what the scanner half was asked for since the last time
"""
import os, socket, struct, sys, threading, time

from epson_scanner import Scanner

VENDOR, PRODUCT = 0x04B8, 0x1143
IDENTITY = ("MFG:EPSON;CMD:ESCPL2,BDC,D4,D4PX,ESCPR1;MDL:L3150 Series;CLS:PRINTER;DES:EPSON L3150 Series;CID:EpsonRGB;"
            "FID:FXN,DPN,WFA,ETN,AFN,DAN,WRA;RID:01;DDS:022500;ELG:1230;SN:TEST00000001;URF:CP1,PQ4-5,OB9,OFU0,RS360,SRGB24,W8,DM3,IS1-7-6,V1.4;")
STRINGS = {1: "EPSON", 2: "L3150 Series", 3: "TEST00000001", 4: "USB2.0 MFP(Hi-Speed)", 5: "EPSON Scanner", 6: "USB2.0 Printer", 8: "EPSON Utility"}
BULK, INTERRUPT = 2, 3
STALL, GONE = -32, -104
VHCI = "/sys/devices/platform/vhci_hcd.0"


def descriptor(kind, body):
    return bytes([len(body) + 2, kind]) + body


def interface(number, kind, subclass, protocol, name, *ways):
    """[ways] are the address, type, largest packet and interval of each endpoint."""
    ends = b"".join(descriptor(5, struct.pack("<BBHB", *way)) for way in ways)
    return descriptor(4, bytes([number, 0, len(ways), kind, subclass, protocol, name])) + ends


DEVICE = descriptor(1, struct.pack("<HBBBBHHHBBBB", 0x0200, 0, 0, 0, 64, VENDOR, PRODUCT, 0x0100, 1, 2, 3, 1))
PARTS = [
    interface(0, 0xFF, 0xFF, 0xFF, 5, (0x01, BULK, 512, 0), (0x82, BULK, 512, 0), (0x83, INTERRUPT, 8, 11)),
    interface(1, 7, 1, 2, 6, (0x04, BULK, 512, 0), (0x85, BULK, 512, 0)),
    interface(2, 0xFF, 0xAA, 0x01, 8, (0x07, BULK, 512, 0), (0x88, BULK, 512, 0)),
]
CONFIG = descriptor(2, struct.pack("<HBBBBB", 9 + sum(map(len, PARTS)), len(PARTS), 1, 4, 0xC0, 1)) + b"".join(PARTS)
PRINT_OUT, SCAN_OUT, SCAN_IN = 4, 1, 2


class Printer:
    """Everything the printer knows, whether it is plugged in or not."""

    def __init__(self, folder):
        self.folder, self.data, self.total, self.resets = folder, bytearray(), 0, 0
        self.paper = True
        self.lock = threading.Condition()
        self.scans = []
        self.scanner = Scanner(self.scans.append)

    def take(self, block):
        with self.lock:
            while not self.paper:
                self.lock.wait(0.2)
            self.data += block
            self.total += len(block)

    def control(self, setup, data):
        """Returns the answer, or None for a request that this printer does not know."""
        kind, request, value, index, length = struct.unpack("<BBHHH", setup)
        if kind == 0x80 and request == 6:
            which, number = value >> 8, value & 0xFF
            if which == 1:
                return DEVICE[:length]
            if which == 2:
                return CONFIG[:length]
            if which == 3:
                text = struct.pack("<H", 0x0409) if number == 0 else STRINGS.get(number, "").encode("utf-16-le")
                return descriptor(3, text)[:length]
            return None
        if kind in (0x80, 0x81, 0x82) and request == 0:
            return b"\x01\x00"[:length] if kind == 0x80 else b"\x00\x00"[:length]
        if kind == 0x80 and request == 8:
            return b"\x01"
        if kind == 0x81 and request == 10:
            return b"\x00"
        if kind == 0xA1 and index >> 8 == 1 and request == 0:
            text = IDENTITY.encode()
            return (struct.pack(">H", len(text) + 2) + text)[:length]
        if kind == 0xA1 and index == 1 and request == 1:
            return bytes([0x18 if self.paper else 0x30])
        if kind == 0x21 and request == 2:
            with self.lock:
                self.resets += 1
            return b""
        if kind in (0x00, 0x01, 0x02) and request in (1, 3, 5, 9, 11):
            return b""
        return None

    def save(self, name):
        with self.lock:
            size = len(self.data)
            with open(f"{self.folder}/{os.path.basename(name)}.prn", "wb") as f:
                f.write(self.data)
            self.data = bytearray()
        return f"saved {size} bytes"


class Cable:
    """One plugged-in cable: speaks the USB/IP protocol with the kernel on the other end of [line]."""

    def __init__(self, printer, line):
        self.printer, self.line = printer, line
        self.waiting, self.done = {}, threading.Event()
        self.lock = threading.Condition()
        self.sending = threading.Lock()
        threading.Thread(target=self.listen, daemon=True).start()
        threading.Thread(target=self.print_blocks, daemon=True).start()
        threading.Thread(target=self.scan, daemon=True).start()

    def exactly(self, size):
        data = bytearray()
        while len(data) < size:
            part = self.line.recv(min(size - len(data), 1 << 20))
            if not part:
                raise ConnectionError
            data += part
        return bytes(data)

    def listen(self):
        try:
            while True:
                command, seq, _, inward, ep, rest = struct.unpack(">IIIII28s", self.exactly(48))
                if command == 1:
                    length = struct.unpack(">i", rest[4:8])[0]
                    self.submit(seq, ep, inward, length, rest[20:28], b"" if inward else self.exactly(length))
                elif command == 2:
                    self.unlink(seq, struct.unpack(">I", rest[:4])[0])
        except (ConnectionError, OSError):
            self.done.set()
            with self.lock:
                self.lock.notify_all()

    def submit(self, seq, ep, inward, length, setup, data):
        if ep == 0:
            answer = self.printer.control(setup, data)
            if answer is None:
                self.reply(seq, STALL, 0, b"")
            elif setup[0] & 0x80:
                self.reply(seq, 0, len(answer), answer)
            else:
                self.reply(seq, 0, len(data), b"")
            return
        # A printer with nothing to say lets a question wait. It only ends when Android takes it back.
        with self.lock:
            self.waiting[seq] = (ep, inward, data, length)
            self.lock.notify_all()

    def print_blocks(self):
        """Takes the blocks one after the other. A block counts as sent when the printer has really taken it."""
        while not self.done.is_set():
            with self.lock:
                ready = [s for s, (ep, inward, _, _) in self.waiting.items() if ep == PRINT_OUT and not inward]
                if not ready:
                    self.lock.wait(0.5)
                    continue
                seq = ready[0]
                data = self.waiting[seq][2]
            if not self.printer.paper:
                time.sleep(0.05)
                continue
            with self.lock:
                if self.waiting.pop(seq, None) is None:
                    continue
            self.printer.take(data)
            self.reply(seq, 0, len(data), b"")

    def scan(self):
        """The scanner half. Each answer is a transfer of its own: a block of 64 bytes first, then what it has announced."""
        answers = []
        while not self.done.is_set():
            with self.lock:
                order = [s for s, (ep, inward, _, _) in self.waiting.items() if ep == SCAN_OUT and not inward or ep == SCAN_IN and inward and answers]
                if not order:
                    self.lock.wait(0.5)
                    continue
                ep, _, data, length = self.waiting.pop(order[0])
            if ep == SCAN_OUT:
                self.printer.scanner.write(data)
                fresh = self.printer.scanner.read(1 << 30)
                answers += [part for part in (fresh[:64], fresh[64:]) if part]
                self.reply(order[0], 0, len(data), b"")
            else:
                part = answers[0][:length]
                answers[0] = answers[0][length:]
                if not answers[0]:
                    answers.pop(0)
                self.reply(order[0], 0, len(part), part)

    def unlink(self, seq, target):
        with self.lock:
            known = self.waiting.pop(target, None)
        self.send(struct.pack(">IIIIIi24x", 4, seq, 0, 0, 0, GONE if known else 0))

    def reply(self, seq, status, length, data):
        self.send(struct.pack(">IIIIIiiiii8x", 3, seq, 0, 0, 0, status, length, 0, 0, 0) + data)

    def send(self, packet):
        with self.sending:
            try:
                self.line.sendall(packet)
            except OSError:
                self.done.set()


class Port:
    """The USB port of the computer."""

    def __init__(self, printer):
        self.printer, self.cable = printer, None

    def plug(self):
        if self.cable and not self.cable.done.is_set():
            return "already in"
        ours, kernel = socket.socketpair(socket.AF_UNIX, socket.SOCK_STREAM)
        self.cable = Cable(self.printer, ours)
        with open(f"{VHCI}/attach", "w") as f:
            f.write(f"0 {kernel.fileno()} {1 << 16 | 2} 3")
        kernel.close()
        return "plugged in"

    def unplug(self):
        with open(f"{VHCI}/detach", "w") as f:
            f.write("0")
        self.cable.done.wait(5)
        self.cable.line.close()
        return "pulled out"


def main():
    folder = sys.argv[1]
    os.makedirs(folder, exist_ok=True)
    os.chmod(folder, 0o777)
    printer = Printer(folder)
    port = Port(printer)
    print(port.plug(), flush=True)
    server = socket.create_server(("0.0.0.0", 9200))
    while True:
        client, _ = server.accept()
        with client:
            words = client.makefile("r").readline().split()
            try:
                answer = answer_to(words, printer, port)
            except OSError as e:
                answer = f"failed: {e}"
            print(" ".join(words), "->", answer, flush=True)
            client.sendall((answer + "\n").encode())


def answer_to(words, printer, port):
    match words:
        case ["plug"]:
            return port.plug()
        case ["unplug"]:
            return port.unplug()
        case ["pause"]:
            printer.paper = False
            return "no paper"
        case ["resume"]:
            printer.paper = True
            return "paper is back"
        case ["save", name]:
            return printer.save(name)
        case ["scans"]:
            said, printer.scans[:] = " / ".join(printer.scans), []
            return said or "nothing"
        case ["state"]:
            return f"{printer.total} bytes, {printer.resets} resets"
        case _:
            return "unknown command"


if __name__ == "__main__":
    main()
