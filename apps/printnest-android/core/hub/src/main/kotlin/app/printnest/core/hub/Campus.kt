package app.printnest.core.hub

import app.printnest.core.design.Bag
import app.printnest.core.design.Json

/** A file that somebody has sent to the print desk. */
data class CampusFile(val id: String, val name: String, val ext: String, val pages: Int, val size: Long)

/** One order of the print desk: files with the wish how they are printed. */
data class CampusJob(
    val id: String, val token: String, val code: String, val name: String, val note: String, val status: String, val color: Boolean, val twoSided: Boolean, val copies: Int, val paper: String, val price: Double, val paid: Boolean, val created: Long, val files: List<CampusFile>, val walkIn: Boolean,
) {
    val waiting: Boolean get() = status == "pending"
    val title: String get() = listOf(token.ifBlank { null }?.let { "Token $it" }, name.ifBlank { null }).filterNotNull().joinToString(" \u00B7 ").ifEmpty { code }
}

class CampusTrouble(message: String, val status: Int) : Exception(message)

/** Talks to the print desk of Campus Print, the way its own page does. */
object Campus {
    fun request(path: String, body: Map<String, Any?>, who: String, session: String): String = Json.write(mapOf("path" to path, "body" to body, "who" to who, "key" to "", "session" to session))

    private fun data(text: String): Bag {
        val bag = Bag.of(text) ?: throw CampusTrouble("The print desk gave no answer that can be read.", 0)
        if (!bag.flag("ok")) throw CampusTrouble(bag.text("error").ifBlank { "The print desk refused this." }, bag.int("status"))
        return bag.inner("data") ?: Bag(emptyMap<String, Any?>())
    }

    /** The pass for the desk, after its password was right. */
    fun session(text: String): String = data(text).text("session").ifBlank { throw CampusTrouble("The print desk gave no pass.", 0) }

    /** Null when nothing has changed since the last question. The other part names the state for the next question. */
    fun jobs(text: String): Pair<String, List<CampusJob>>? {
        val d = data(text)
        if (d.flag("same")) return null
        return revision(d) to d.bags("jobs").map(::job)
    }

    private fun revision(d: Bag): String = d.text("rev").ifEmpty { d.long("rev").takeIf { it != 0L }?.toString().orEmpty() }

    private fun words(b: Bag, key: String): String = b.text(key).ifEmpty { b.long(key).takeIf { it != 0L }?.toString().orEmpty() }

    private fun job(b: Bag) = CampusJob(
        words(b, "id"), words(b, "token"), words(b, "code"), b.text("name"), b.text("note"), b.text("status"), b.text("color") == "colour", b.text("sides") == "double", b.int("copies", 1).coerceIn(1, 999), b.text("paper", "A4"), b.num("price").toDouble(), b.flag("paid"), b.long("created"),
        b.bags("files").map { CampusFile(words(it, "id"), it.text("name"), it.text("ext").lowercase(), it.int("pages"), it.long("size")) }, b.text("type") == "xerox",
    )

    /** A file as text in base 64, with its kind. */
    fun file(text: String): Pair<String, String> = data(text).let { it.text("mime") to it.text("data") }

    /** Only throws when the desk did not agree. */
    fun check(text: String) { data(text) }

    /** The address of the print desk's server, which stands in the page of the desk. */
    fun server(page: String): String? = Regex("https://script\\.google\\.com/macros/s/[A-Za-z0-9_-]{20,}/exec").find(page)?.value
}
