"""Looks into the finished APK for code that decides about certificates. Only the app's own check for printers may be there. Usage: trust_check.py APK"""
import struct, sys, zipfile

DECIDES = {"Ljavax/net/ssl/X509TrustManager;", "Ljavax/net/ssl/X509ExtendedTrustManager;", "Ljavax/net/ssl/HostnameVerifier;"}
LEAST = 20  # A check that lets everybody pass has only a few instructions.


def classes(dex):
    """Every class with what it builds on and the number of instructions in each of its methods."""
    def u4(at): return struct.unpack_from("<I", dex, at)[0]
    def u2(at): return struct.unpack_from("<H", dex, at)[0]

    def number(at):
        value = shift = 0
        while True:
            byte = dex[at]
            at, value, shift = at + 1, value | (byte & 0x7F) << shift, shift + 7
            if not byte & 0x80:
                return value, at

    def text(index):
        _, at = number(u4(u4(0x3C) + 4 * index))
        return dex[at:dex.index(b"\0", at)].decode("utf-8", "replace")

    types = [text(u4(u4(0x44) + 4 * i)) for i in range(u4(0x40))]
    for i in range(u4(0x60)):
        entry = u4(0x64) + 32 * i
        above, listed, data = u4(entry + 8), u4(entry + 12), u4(entry + 24)
        bases = {types[above]} if above != 0xFFFFFFFF else set()
        if listed:
            bases |= {types[u2(listed + 4 + 2 * k)] for k in range(u4(listed))}
        if not bases & DECIDES:
            continue
        methods = {}
        if data:
            counts, at = [], data
            for _ in range(4):
                count, at = number(at)
                counts.append(count)
            for _ in range(2 * (counts[0] + counts[1])):
                _, at = number(at)
            for count in counts[2:]:
                index = 0
                for _ in range(count):
                    step, at = number(at)
                    _, at = number(at)
                    code, at = number(at)
                    index += step
                    methods[text(u4(u4(0x5C) + 8 * index + 4))] = u4(code + 12) if code else 0
        yield types[u4(entry)], bases, methods


found = []
with zipfile.ZipFile(sys.argv[1]) as apk:
    for name in apk.namelist():
        if name.startswith("classes") and name.endswith(".dex"):
            found += classes(apk.read(name))
for name, bases, methods in found:
    print("decides about certificates:", name, sorted(bases & DECIDES), methods)
if len(found) != 1 or found[0][2].get("checkServerTrusted", 0) < LEAST:
    raise SystemExit("Something other than the app's own check decides about certificates")
print("TRUST CHECK PASSED")
