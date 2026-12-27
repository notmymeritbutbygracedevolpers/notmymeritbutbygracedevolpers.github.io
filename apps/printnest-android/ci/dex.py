"""Reads the program code of an APK, as far as the checks need it."""
import re, struct, zipfile


def _classes(dex):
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

    def signature(method):
        """The name of a method with the types that it takes, for example `<init>(Ljava/lang/String;)`."""
        entry = u4(0x5C) + 8 * method
        listed = u4(u4(0x4C) + 12 * u2(entry + 2) + 8)
        takes = [types[u2(listed + 4 + 2 * k)] for k in range(u4(listed))] if listed else []
        return f"{text(u4(entry + 4))}({''.join(takes)})"

    for i in range(u4(0x60)):
        entry = u4(0x64) + 32 * i
        above, listed, data = u4(entry + 8), u4(entry + 12), u4(entry + 24)
        bases = {types[above]} if above != 0xFFFFFFFF else set()
        if listed:
            bases |= {types[u2(listed + 4 + 2 * k)] for k in range(u4(listed))}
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
                    methods[signature(index)] = u4(code + 12) if code else 0
        yield types[u4(entry)], bases, methods


def classes(path):
    """Every class with what it builds on, and the number of instructions in each of its methods."""
    with zipfile.ZipFile(path) as apk:
        for name in apk.namelist():
            if re.fullmatch(r"classes\d*\.dex", name):
                yield from _classes(apk.read(name))


def manifest_texts(path):
    """All texts in the manifest of the APK. They stand together at its beginning."""
    with zipfile.ZipFile(path) as apk:
        xml = apk.read("AndroidManifest.xml")
    start = 8
    count, _, flags, first, _ = struct.unpack_from("<5I", xml, start + 8)
    wide = not flags & 0x100
    for i in range(count):
        at = start + first + struct.unpack_from("<I", xml, start + 28 + 4 * i)[0]
        if wide:
            size = struct.unpack_from("<H", xml, at)[0]
            yield xml[at + 2:at + 2 + 2 * size].decode("utf-16-le", "replace")
        else:
            at += 2 if xml[at] & 0x80 else 1
            size = xml[at]
            if size & 0x80:
                size, at = (size & 0x7F) << 8 | xml[at + 1], at + 1
            yield xml[at + 1:at + 1 + size].decode("utf-8", "replace")
