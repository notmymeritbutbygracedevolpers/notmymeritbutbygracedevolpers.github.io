package app.printnest.core.hub

import app.printnest.core.design.Bag
import app.printnest.core.design.Json

/** What the Google Sheet has answered. */
sealed interface Answer {
    /** [stamp] is the time over there. The next request asks for everything that changes after it. */
    data class Rows(val stamp: Long, val records: List<Kept>) : Answer
    data class Hello(val name: String, val address: String) : Answer
    data class Stored(val id: String, val address: String) : Answer
    data class File(val name: String, val mime: String, val data: String) : Answer
    data class No(val reason: Reason, val detail: String = "") : Answer
}

enum class Reason { WRONG_KEY, BUSY, NOT_A_SHEET, OTHER }

/** The conversation between the phone and the user's own Google Sheet. There is no other server in between. */
object Sync {
    fun hello(key: String): String = Json.write(mapOf("key" to key, "action" to "hello"))

    /** Sends the changed [records] and asks for what has changed over there after [since]. */
    fun request(key: String, since: Long, records: List<Kept>): String = Json.write(mapOf("key" to key, "action" to "sync", "since" to since, "rows" to records.groupBy { table(it).name }.mapValues { (_, all) -> all.map { row(it) } }))

    fun put(key: String, client: String, name: String, mime: String, data: String): String = Json.write(mapOf("key" to key, "action" to "put", "client" to client, "name" to name, "mime" to mime, "data" to data))
    fun get(key: String, id: String): String = Json.write(mapOf("key" to key, "action" to "get", "id" to id))
    fun bin(key: String, id: String): String = Json.write(mapOf("key" to key, "action" to "bin", "id" to id))

    fun table(record: Kept): Table<*> = when (record) {
        is Client -> Tables.CLIENTS
        is Contract -> Tables.POLICIES
        is Paper -> Tables.PAPERS
        is Task -> Tables.JOBS
        is Book -> Tables.BOOKS
        is Line -> Tables.LINES
    }

    /** The cells of a record by the names of their columns. */
    fun row(record: Kept): Map<String, String> = when (record) {
        is Client -> Tables.CLIENTS.row(record)
        is Contract -> Tables.POLICIES.row(record)
        is Paper -> Tables.PAPERS.row(record)
        is Task -> Tables.JOBS.row(record)
        is Book -> Tables.BOOKS.row(record)
        is Line -> Tables.LINES.row(record)
    }

    fun answer(text: String): Answer {
        // Google shows a page of its own when the address is wrong or nobody has allowed the access.
        val bag = Bag.of(text) ?: return Answer.No(Reason.NOT_A_SHEET, text.take(80))
        if (!bag.flag("ok")) return Answer.No(when (bag.text("error")) { "key" -> Reason.WRONG_KEY; "busy" -> Reason.BUSY; else -> Reason.OTHER }, bag.text("error"))
        bag.inner("rows")?.let { rows ->
            return Answer.Rows(bag.long("stamp"), Tables.ALL.flatMap { table -> rows.bags(table.name).mapNotNull { b -> table.record(table.all.associateWith { b.text(it) }) } })
        }
        if (bag.text("data").isNotEmpty() || bag.text("mime").isNotEmpty()) return Answer.File(bag.text("name"), bag.text("mime"), bag.text("data"))
        return if (bag.text("id").isNotEmpty()) Answer.Stored(bag.text("id"), bag.text("address")) else Answer.Hello(bag.text("name"), bag.text("address"))
    }

    /** What has to be written on the phone: everything that is new there, or newer than the phone's own version. */
    fun newer(incoming: List<Kept>, own: (Kept) -> Kept?): List<Kept> = incoming.filter { it.changed > (own(it)?.changed ?: -1) }

    /** The text that the user pastes into Apps Script once. [key] is made by the phone, [desk] is the page for the computer, packed. */
    fun script(key: String, desk: String): String {
        require(key.length >= 24 && key.all { it.isLetterOrDigit() }) { "The key has to be long and plain" }
        require(desk.all { it.isLetterOrDigit() || it in "+/=" }) { "The page has to be packed" }
        val stream = checkNotNull(Sync::class.java.getResourceAsStream("/app/printnest/hub/sheet.gs")) { "The script is missing" }
        return stream.use { String(it.readBytes(), Charsets.UTF_8) }.replace("@KEY@", key).replace("@TABLES@", Json.write(Tables.ALL.associate { it.name to it.columns })).replace("@DESK@", desk)
    }

    /** True for the address of a web app in Apps Script, which is the only place that data is ever sent to. */
    fun isAddress(text: String): Boolean = Regex("^https://script\\.google\\.com/(?:macros|a/macros/[^/]+|a/[^/]+/macros)/s/[A-Za-z0-9_-]{20,}/exec$").matches(text.trim())
}
