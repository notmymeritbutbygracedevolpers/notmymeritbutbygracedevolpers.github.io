package app.printnest.core.model

/** Result of reading a page range typed by a person. */
sealed interface PageRangeResult {
    /** [pages] are zero-based and keep the order that was typed. */
    data class Valid(val pages: List<Int>) : PageRangeResult
    data class Invalid(val reason: Reason, val token: String) : PageRangeResult

    enum class Reason { NOT_A_NUMBER, ZERO_OR_NEGATIVE, BEYOND_LAST_PAGE, REVERSED, EMPTY_PART }
}

object PageRange {
    /**
     * Parses text such as `1-3,5,8-`. A blank string means all pages.
     * An open end (`8-`) runs to the last page and an open start (`-3`) runs from the first.
     */
    fun parse(text: String, pageCount: Int): PageRangeResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return PageRangeResult.Valid((0 until pageCount).toList())
        val pages = ArrayList<Int>()
        for (rawPart in trimmed.split(',', ';')) {
            val part = rawPart.trim().replace('\u2013', '-').replace('\u2014', '-')
            if (part.isEmpty()) return PageRangeResult.Invalid(PageRangeResult.Reason.EMPTY_PART, rawPart)
            when (val parsed = parsePart(part, pageCount)) {
                is PageRangeResult.Valid -> pages += parsed.pages
                is PageRangeResult.Invalid -> return parsed
            }
        }
        return PageRangeResult.Valid(pages)
    }

    private fun parsePart(part: String, pageCount: Int): PageRangeResult {
        val dash = part.indexOf('-')
        if (dash < 0) {
            val page = number(part) ?: return invalid(PageRangeResult.Reason.NOT_A_NUMBER, part)
            return check(page, page, pageCount, part)
        }
        val startText = part.substring(0, dash).trim()
        val endText = part.substring(dash + 1).trim()
        if (startText.isEmpty() && endText.isEmpty()) return invalid(PageRangeResult.Reason.NOT_A_NUMBER, part)
        val start = if (startText.isEmpty()) 1 else number(startText)
        val end = if (endText.isEmpty()) pageCount else number(endText)
        if (start == null || end == null) return invalid(PageRangeResult.Reason.NOT_A_NUMBER, part)
        return check(start, end, pageCount, part)
    }

    private fun check(start: Int, end: Int, pageCount: Int, token: String): PageRangeResult = when {
        start < 1 || end < 1 -> invalid(PageRangeResult.Reason.ZERO_OR_NEGATIVE, token)
        start > pageCount || end > pageCount -> invalid(PageRangeResult.Reason.BEYOND_LAST_PAGE, token)
        start > end -> invalid(PageRangeResult.Reason.REVERSED, token)
        else -> PageRangeResult.Valid((start - 1 until end).toList())
    }

    private fun number(text: String): Int? = if (text.all { it in '0'..'9' }) text.toIntOrNull() else null

    private fun invalid(reason: PageRangeResult.Reason, token: String) = PageRangeResult.Invalid(reason, token)

    /** Turns zero-based pages into the ascending 1-based ranges that IPP expects. */
    fun toRanges(pages: List<Int>): List<IntRange> {
        val sorted = pages.distinct().sorted()
        val out = ArrayList<IntRange>()
        var start = -1
        var previous = -2
        for (page in sorted) {
            if (page != previous + 1) {
                if (start >= 0) out += (start + 1)..(previous + 1)
                start = page
            }
            previous = page
        }
        if (start >= 0) out += (start + 1)..(previous + 1)
        return out
    }
}
