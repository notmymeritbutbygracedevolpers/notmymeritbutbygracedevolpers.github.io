package app.printnest.core.design

/** A small reader and writer for JSON, so that designs can be kept without an Android class. */
object Json {
    class BadJson(message: String) : IllegalArgumentException(message)

    fun write(value: Any?): String = StringBuilder().also { put(value, it) }.toString()

    private fun put(v: Any?, out: StringBuilder) {
        when (v) {
            null -> out.append("null")
            is Map<*, *> -> {
                out.append('{')
                var first = true
                for ((k, x) in v) {
                    if (!first) out.append(',')
                    first = false
                    text(k.toString(), out)
                    out.append(':')
                    put(x, out)
                }
                out.append('}')
            }
            is Iterable<*> -> {
                out.append('[')
                v.forEachIndexed { i, x ->
                    if (i > 0) out.append(',')
                    put(x, out)
                }
                out.append(']')
            }
            is Boolean, is Int, is Long -> out.append(v.toString())
            is Number -> out.append(v.toDouble().let { if (it.isNaN() || it.isInfinite()) "0" else if (it == Math.rint(it) && kotlin.math.abs(it) < 1e9) it.toLong().toString() else v.toString() })
            else -> text(v.toString(), out)
        }
    }

    private fun text(s: String, out: StringBuilder) {
        out.append('"')
        for (c in s) when (c) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (c < ' ') out.append("\\u%04x".format(c.code)) else out.append(c)
        }
        out.append('"')
    }

    /** Objects become maps, lists become lists, numbers become doubles. */
    fun read(text: String): Any? {
        val reader = Reader(text)
        val value = reader.value()
        reader.blank()
        if (reader.at < text.length) throw BadJson("Something follows the end")
        return value
    }

    private class Reader(private val s: String) {
        var at = 0

        fun blank() {
            while (at < s.length && s[at].isWhitespace()) at++
        }

        private fun next(): Char = if (at < s.length) s[at] else throw BadJson("The text ends too early")

        private fun expect(c: Char) {
            blank()
            if (next() != c) throw BadJson("Expected $c at $at")
            at++
        }

        fun value(): Any? {
            blank()
            return when (val c = next()) {
                '{' -> map()
                '[' -> list()
                '"' -> string()
                't' -> word("true", true)
                'f' -> word("false", false)
                'n' -> word("null", null)
                else -> if (c == '-' || c.isDigit()) number() else throw BadJson("Unexpected $c at $at")
            }
        }

        private fun <T> word(w: String, v: T): T {
            if (!s.startsWith(w, at)) throw BadJson("Unknown word at $at")
            at += w.length
            return v
        }

        private fun number(): Double {
            val from = at
            while (at < s.length && (s[at].isDigit() || s[at] in "+-.eE")) at++
            return s.substring(from, at).toDoubleOrNull() ?: throw BadJson("Bad number at $from")
        }

        private fun string(): String {
            expect('"')
            val out = StringBuilder()
            while (true) {
                val c = next()
                at++
                if (c == '"') return out.toString()
                if (c != '\\') { out.append(c); continue }
                val e = next()
                at++
                when (e) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    'u' -> {
                        if (at + 4 > s.length) throw BadJson("The text ends too early")
                        out.append((s.substring(at, at + 4).toIntOrNull(16) ?: throw BadJson("Bad letter at $at")).toChar())
                        at += 4
                    }
                    else -> out.append(e)
                }
            }
        }

        private fun list(): List<Any?> {
            expect('[')
            val out = ArrayList<Any?>()
            blank()
            if (next() == ']') { at++; return out }
            while (true) {
                out += value()
                blank()
                if (next() == ']') { at++; return out }
                expect(',')
            }
        }

        private fun map(): Map<String, Any?> {
            expect('{')
            val out = LinkedHashMap<String, Any?>()
            blank()
            if (next() == '}') { at++; return out }
            while (true) {
                blank()
                val key = string()
                expect(':')
                out[key] = value()
                blank()
                if (next() == '}') { at++; return out }
                expect(',')
            }
        }
    }
}

/** Easy access to a part of a JSON text. Missing values fall back to a default, so old files stay readable. */
class Bag(private val map: Map<*, *>) {
    fun text(key: String, or: String = ""): String = map[key] as? String ?: or
    fun num(key: String, or: Float = 0f): Float = (map[key] as? Number)?.toFloat() ?: or
    fun int(key: String, or: Int = 0): Int = (map[key] as? Number)?.toLong()?.toInt() ?: or
    fun number(key: String, or: Double = 0.0): Double = (map[key] as? Number)?.toDouble() ?: or
    fun long(key: String, or: Long = 0): Long = (map[key] as? Number)?.toLong() ?: or
    fun flag(key: String, or: Boolean = false): Boolean = map[key] as? Boolean ?: or
    fun inner(key: String): Bag? = (map[key] as? Map<*, *>)?.let(::Bag)
    fun list(key: String): List<Any?> = map[key] as? List<*> ?: emptyList<Any?>()
    fun bags(key: String): List<Bag> = list(key).mapNotNull { (it as? Map<*, *>)?.let(::Bag) }
    fun ints(key: String): List<Int> = list(key).mapNotNull { (it as? Number)?.toLong()?.toInt() }
    inline fun <reified E : Enum<E>> choice(key: String, or: E): E = enumValues<E>().firstOrNull { it.name == text(key) } ?: or

    companion object {
        /** Null when [text] is no JSON object. */
        fun of(text: String): Bag? = try {
            (Json.read(text) as? Map<*, *>)?.let(::Bag)
        } catch (_: Json.BadJson) {
            // A damaged file is treated like none at all.
            null
        }
    }
}
