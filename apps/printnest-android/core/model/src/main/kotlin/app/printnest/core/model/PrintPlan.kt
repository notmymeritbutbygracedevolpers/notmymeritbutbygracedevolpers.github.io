package app.printnest.core.model

/**
 * One part of a job: some pages, so many copies, in colour or not. [pages] is a range such as `1-3,5`, blank for all.
 * [mono] are the pages that come in black and white although the part is in colour.
 */
data class PrintPart(val copies: Int, val color: ColorMode, val pages: String = "", val mono: String = "") {
    /** Puts this part into the settings that count for the whole job. */
    fun applyTo(settings: PrintSettings): PrintSettings = settings.copy(copies = copies, color = color, pageRange = pages)

    /**
     * The jobs that this part needs, so that the paper comes out in the right order: pages 1 and 2 in colour, 3 to 6 in
     * black and white, 7 in colour. A sheet that has a colour page on it is printed in colour as a whole, because paper is
     * not turned over for the sake of the ink.
     */
    fun runs(settings: PrintSettings, pageCount: Int): List<PrintPart> {
        val grey = if (mono.isBlank() || color == ColorMode.MONO) emptySet() else PageTicks.pages(mono, pageCount)
        val chosen = LayoutEngine.selectPages(pageCount, settings.copy(pageRange = pages.ifBlank { settings.pageRange }, reverseOrder = false))
        if (chosen.none { it in grey }) return listOf(copy(mono = ""))
        if (chosen.all { it in grey }) return listOf(copy(color = ColorMode.MONO, mono = ""))
        // A booklet and a poster mix all pages on their sheets, so they cannot be taken apart.
        if (settings.booklet || settings.posterGrid > 1) return listOf(copy(mono = ""))
        val sheet = settings.pagesPerSheet * if (settings.duplex == Duplex.NONE) 1 else 2
        val runs = ArrayList<Pair<ColorMode, MutableList<Int>>>()
        for (part in (if (settings.reverseOrder) chosen.reversed() else chosen).chunked(sheet)) {
            val mode = if (part.all { it in grey }) ColorMode.MONO else ColorMode.COLOR
            if (runs.lastOrNull()?.first == mode) runs.last().second += part else runs += mode to part.toMutableList()
        }
        // The text of a range only goes upwards. The setting for the last page first turns each job around again.
        val once = runs.map { (mode, list) -> PrintPart(1, mode, (if (settings.reverseOrder) list.reversed() else list).joinToString(",") { "${it + 1}" }) }
        return if (settings.collate) List(copies) { once }.flatten() else once.map { it.copy(copies = copies) }
    }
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
            val fitting = known.filter { h -> h.kind == kind && h.parts.all { PageRange.parse(it.pages, pages) is PageRangeResult.Valid && PageRange.parse(it.mono, pages) is PageRangeResult.Valid } }
            if (fitting.isNotEmpty()) return fitting.sortedWith(compareByDescending<PrintHabit> { it.used }.thenByDescending { it.last }).map { it.parts }.distinct().take(most)
        }
        return emptyList()
    }
}
