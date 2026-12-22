"""Pretends to be raw port 9100 printers and an LPD printer, and keeps what they receive in the folder given as argument."""
import os, socketserver, sys, threading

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


class Server(socketserver.ThreadingTCPServer):
    allow_reuse_address = True
    daemon_threads = True


servers = [Server(("0.0.0.0", p), raw(k)) for p, k in ((9101, "pcl"), (9102, "ps"), (9103, "escpos"), (9104, "tspl"))] + [Server(("0.0.0.0", 9515), Lpd)]
threads = [threading.Thread(target=s.serve_forever) for s in servers]
[t.start() for t in threads]
print("capturing", flush=True)
[t.join() for t in threads]
