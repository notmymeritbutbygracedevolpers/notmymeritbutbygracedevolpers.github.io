package app.printnest.scan.epson

/** One piece of information in an answer: a name of three letters and what belongs to it. */
internal class Fact(val name: String, val body: ByteArray) {
    val text: String get() = String(body, Charsets.ISO_8859_1)

    fun starts(with: String): Boolean = text.startsWith(with)

    /** Reads the numbers that begin at [from], for example `i0000850i0001170` or `d300`. */
    fun numbers(from: Int): List<Int> {
        val out = ArrayList<Int>()
        var at = from
        while (at < body.size) {
            val (length, radix) = when (body[at].toInt().toChar()) {
                'd' -> 4 to 10
                'i' -> 8 to 10
                'x' -> 8 to 16
                else -> return out
            }
            if (at + length > body.size) return out
            out += String(body, at + 1, length - 1, Charsets.ISO_8859_1).toIntOrNull(radix) ?: return out
            at += length
        }
        return out
    }

    /** Text that carries its own length, such as the name of the model. */
    fun words(): String {
        if (body.size < 4 || body[0].toInt().toChar() != 'h') return text.trim()
        val length = String(body, 1, 3, Charsets.ISO_8859_1).toIntOrNull(16) ?: return ""
        return String(body, 4, minOf(length, body.size - 4), Charsets.ISO_8859_1).trim { it <= ' ' }
    }
}

/**
 * The language of Epson's newer scanners, called ESC/I-2. A command is a word of four letters and the length of what
 * follows. Every answer starts with 64 bytes that repeat the word, tell how much more is to be read and hold the first facts.
 */
internal object Esci2 {
    const val BLOCK = 64
    const val HEAD = 12

    fun command(word: String, size: Int): ByteArray = "%-4s".format(word).plus("x%07x".format(size)).toByteArray(Charsets.ISO_8859_1)

    /** How many bytes are still to be read after the first block of an answer to [word]. */
    fun more(word: String, block: ByteArray): Int {
        val head = String(block, 0, HEAD, Charsets.ISO_8859_1)
        if (head.startsWith("UNKN") || head.startsWith("INVD")) throw EpsonScanException(EpsonScanException.Kind.REFUSED)
        if (!head.startsWith("%-4s".format(word)) || head[4] != 'x') throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
        return head.substring(5, HEAD).toIntOrNull(16) ?: throw EpsonScanException(EpsonScanException.Kind.CONFUSED)
    }

    /** Splits a block into facts. Data with a length of its own may hold any byte, also the one that starts a new fact. */
    fun facts(data: ByteArray, from: Int = 0): List<Fact> {
        val out = ArrayList<Fact>()
        var at = from
        while (true) {
            while (at < data.size && data[at] != MARK) at++
            if (at + 4 > data.size) return out
            val name = String(data, at + 1, 3, Charsets.ISO_8859_1)
            if (name == "---") return out
            at += 4
            val start = at
            while (at < data.size && data[at] != MARK && data[at] != 0.toByte()) at += step(data, at)
            at = minOf(at, data.size)
            out += Fact(name, data.copyOfRange(start, at))
        }
    }

    private fun step(data: ByteArray, at: Int): Int = when (data[at].toInt().toChar()) {
        'd' -> 4
        'i', 'x' -> 8
        'h' -> 4 + if (at + 4 <= data.size) String(data, at + 1, 3, Charsets.ISO_8859_1).toIntOrNull(16) ?: 0 else 0
        else -> 1
    }

    private const val MARK = '#'.code.toByte()
}
