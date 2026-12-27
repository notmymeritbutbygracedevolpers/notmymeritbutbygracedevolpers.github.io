package app.printnest.core.model

/** One part of a job: some pages, so many copies, in colour or not. `pages` is a range such as `1-3,5`, blank for all. */
data class PrintPart(val copies: Int, val color: ColorMode, val pages: String = "") {
    /** Puts this part into the settings that count for the whole job. */
    fun applyTo(settings: PrintSettings): PrintSettings = settings.copy(copies = copies, color = color, pageRange = pages)
}

/**
 * How somebody prints a certain kind of paper, for example one copy in colour and two in black and white.
 * [used] and [last] tell how often and when.
 */
data class PrintHabit(val kind: String, val parts: List<PrintPart>, val used: Int, val last: Long)

/** Learns from finished jobs and suggests the same again. Nothing leaves the phone. */
object PrintHabits {
    private const val MOST = 200

    /** The kinds that a document belongs to, the closest one first. A policy of 13 pages is first compared with others of 13 pages. */
    fun kinds(topic: String, pages: Int): List<String> = if (topic.isEmpty()) listOf("pages:$pages") else listOf("$topic:$pages", topic, topic.substringAfter('/', "")).filter { it.isNotEmpty() }.distinct()

    fun learn(known: List<PrintHabit>, kinds: List<String>, parts: List<PrintPart>, now: Long): List<PrintHabit> {
        if (parts.isEmpty()) return known
        val out = known.toMutableList()
        for (kind in kinds) {
            val at = out.indexOfFirst { it.kind == kind && it.parts == parts }
            if (at >= 0) out[at] = out[at].copy(used = out[at].used + 1, last = now) else out += PrintHabit(kind, parts, 1, now)
        }
        return out.sortedByDescending { it.last }.take(MOST)
    }

    /** The usual ways to print this kind of document, the favourite first. [pages] keeps out ranges that this document does not have. */
    fun suggest(known: List<PrintHabit>, kinds: List<String>, pages: Int, most: Int = 3): List<List<PrintPart>> {
        for (kind in kinds) {
            val fitting = known.filter { h -> h.kind == kind && h.parts.all { PageRange.parse(it.pages, pages) is PageRangeResult.Valid } }
            if (fitting.isNotEmpty()) return fitting.sortedWith(compareByDescending<PrintHabit> { it.used }.thenByDescending { it.last }).map { it.parts }.distinct().take(most)
        }
        return emptyList()
    }
}
