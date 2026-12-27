package app.printnest.core.policy

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** One character of a page. [x] is its left edge, [y] its baseline measured from the top of the page, both in points. */
class Glyph(val text: String, val x: Float, val y: Float, val width: Float, val size: Float, val bold: Boolean = false)

/** A word with the box it takes up on the page, in points from the top left corner. */
data class Word(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float, val bold: Boolean = false) {
    val height: Float get() = bottom - top

    /** The size of the letters, in points. */
    val size: Float get() = height / 1.02f
}

/** Words next to each other. A wide gap starts a new [Run], so the columns of a table stay apart. */
data class Run(val words: List<Word>) {
    val text: String = words.joinToString(" ") { it.text }
    val left: Float get() = words.first().left
    val right: Float get() = words.last().right
    val top: Float get() = words.minOf { it.top }
    val bottom: Float get() = words.maxOf { it.bottom }
}

data class TextLine(val runs: List<Run>) {
    val text: String = runs.joinToString("   ") { it.text }
    val words: List<Word> get() = runs.flatMap { it.words }
    val top: Float get() = runs.minOf { it.top }
    val bottom: Float get() = runs.maxOf { it.bottom }
}

/** The text of one page in reading order, with places. */
class PageText(val width: Float, val height: Float, val lines: List<TextLine>) {
    val text: String get() = lines.joinToString("\n") { it.text }
    val isEmpty: Boolean get() = lines.isEmpty()

    /** Where [query] stands, as the numbers of its first and last word on the page. Spaces and capital letters make no difference. */
    fun find(query: String): List<IntRange> {
        val wanted = query.lowercase().split(' ', '\n', '\t').filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return emptyList()
        val all = lines.flatMap { it.words }.map { it.text.lowercase() }
        return all.indices.map { it..it + wanted.lastIndex }.filter { it.last <= all.lastIndex && fits(all.slice(it), wanted) }
    }

    /** One word may stand inside a longer one. Of several, only the first may begin and only the last may end in the middle of a word. */
    private fun fits(words: List<String>, wanted: List<String>): Boolean = if (wanted.size == 1) wanted[0] in words[0] else
        words[0].endsWith(wanted[0]) && words.last().startsWith(wanted.last()) && (1 until wanted.lastIndex).all { words[it] == wanted[it] }

    companion object {
        /** Puts loose characters together to words, runs and lines. PDF files keep no spaces and no lines of their own. */
        fun of(width: Float, height: Float, glyphs: List<Glyph>): PageText {
            val rows = ArrayList<MutableList<Glyph>>()
            for (glyph in glyphs.filter { it.text.isNotEmpty() }.sortedWith(compareBy({ it.y }, { it.x }))) {
                val row = rows.lastOrNull { abs(it.first().y - glyph.y) < min(it.first().size, glyph.size) * SAME_LINE }
                if (row != null) row += glyph else rows += mutableListOf(glyph)
            }
            return PageText(width, height, rows.mapNotNull { line(it) })
        }

        private fun line(row: List<Glyph>): TextLine? {
            val runs = ArrayList<Run>()
            var words = ArrayList<Word>()
            var word = ArrayList<Glyph>()
            fun endWord() {
                if (word.isNotEmpty()) words += box(word)
                word = ArrayList()
            }
            fun endRun() {
                endWord()
                if (words.isNotEmpty()) runs += Run(words)
                words = ArrayList()
            }
            var last: Glyph? = null
            for (glyph in row.sortedBy { it.x }) {
                val before = last
                // Bold letters are often made by printing the same letter twice.
                if (before != null && before.text == glyph.text && abs(before.x - glyph.x) < glyph.size * 0.12f) continue
                if (before != null) {
                    val gap = glyph.x - (before.x + before.width)
                    val size = max(before.size, glyph.size)
                    if (gap > size * NEW_RUN) endRun() else if (gap > size * NEW_WORD) endWord()
                }
                if (glyph.text.isBlank()) endWord() else word += glyph
                last = glyph
            }
            endRun()
            return if (runs.isEmpty()) null else TextLine(runs)
        }

        private fun box(glyphs: List<Glyph>): Word {
            val size = glyphs.maxOf { it.size }
            val base = glyphs.maxOf { it.y }
            return Word(glyphs.joinToString("") { it.text }, glyphs.first().x, base - size * ABOVE, glyphs.maxOf { it.x + it.width }, base + size * BELOW, glyphs.count { it.bold } * 2 > glyphs.size)
        }

        private const val SAME_LINE = 0.45f
        private const val NEW_WORD = 0.18f
        private const val NEW_RUN = 1.6f
        private const val ABOVE = 0.8f
        private const val BELOW = 0.22f
    }
}
