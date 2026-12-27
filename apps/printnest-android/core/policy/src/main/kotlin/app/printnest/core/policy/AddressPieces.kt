package app.printnest.core.policy

/** Cuts an address into its natural pieces and sets them on the three lines of a cover. */
object AddressPieces {
    private val POST = Regex("\\bP\\s?\\.?\\s?O\\b\\.?", RegexOption.IGNORE_CASE)
    private val HOUSE = Regex("\\bHOUSE\\b\\.?|\\(H\\)|\\bHO\\b\\.?|\\bBHAVAN(?:AM)?\\b|\\bVEEDU\\b|\\bNIVAS\\b|\\bVILLA\\b", RegexOption.IGNORE_CASE)
    private val NOTHING = setOf("NA", "N/A", "NULL", "NIL", "INDIA", "DISTRICT OTHERS", "OTHERS", "DIST")

    fun split(text: String, district: String, state: String): List<String> {
        val out = ArrayList<String>()
        for (raw in text.split(',', '\n', ';')) {
            var rest = raw.replace(Regex("(?<![\\d/])[1-9]\\d{2} ?\\d{3}(?![\\d/])"), " ")
            if (state.isNotEmpty()) rest = rest.replace(Regex("\\b${Regex.escape(state)}\\b\\.?", RegexOption.IGNORE_CASE), " ")
            for (piece in cut(rest)) {
                val clean = tidy(piece)
                if (clean.length < 2 || clean.uppercase() in NOTHING) continue
                if (out.none { same(it, clean) }) out += clean
            }
        }
        // A place that is named twice in a row, or that has its district glued to it, says nothing new.
        if (district.isNotEmpty() && out.isNotEmpty() && out.none { word(district) in word(it) }) out += district.uppercase().substringBefore(" -")
        return out
    }

    private fun cut(text: String): List<String> {
        val post = POST.find(text)
        if (post != null && text.substring(post.range.last + 1).any { it.isLetter() }) return cut(text.substring(0, post.range.last + 1)) + cut(text.substring(post.range.last + 1))
        val house = HOUSE.find(text)
        if (house != null && house.range.first > 2 && text.substring(house.range.last + 1).count { it.isLetter() } > 2 && POST.find(text)?.range?.first != house.range.last + 2) {
            return listOf(text.substring(0, house.range.last + 1), text.substring(house.range.last + 1))
        }
        return listOf(text)
    }

    private fun tidy(text: String): String {
        val post = POST.find(text)
        val spaced = text.replace(Regex("\\s+"), " ").trim(' ', '-', ':', '/', '.', '_')
        return if (post != null) spaced.replace(POST, "P.O").trim() else spaced
    }

    private fun word(text: String): String = text.uppercase().filter { it.isLetter() }

    /** The same place, also when it is spelled a little differently: KANJIRAPPALLY P.O and KANJIRAPALLI. */
    private fun same(a: String, b: String): Boolean {
        fun sound(t: String) = word(t.replace(POST, "")).replace('Y', 'I').replace("KK", "K").replace("TT", "T").replace("LL", "L").replace("NN", "N").replace("ZH", "Z").trimEnd('A', 'E', 'I', 'O', 'U')
        val x = sound(a)
        val y = sound(b)
        return x == y || HOUSE.find(a) == null && y.length > 4 && x.contains(y) && ' ' !in b
    }

    /**
     * The lines of the cover: the house, everything up to the post office, and the places. A line that would be longer
     * than [room] letters hands its last pieces on, as long as there is a line to take them.
     */
    fun lines(pieces: List<String>, room: Int = 46): List<String> {
        if (pieces.isEmpty()) return listOf("", "", "")
        val post = pieces.indexOfFirst { POST.containsMatchIn(it) }
        val middle = if (post >= 1) post else 1
        val lines = mutableListOf(mutableListOf(pieces[0]), pieces.subList(1, minOf(middle + 1, pieces.size).coerceAtLeast(1)).toMutableList(), pieces.drop(middle + 1).toMutableList())
        while (lines[1].size > 1 && lines[1].sumOf { it.length + 1 } > room) lines[2].add(0, lines[1].removeAt(lines[1].size - 1))
        // The other way round: room on the second line helps a long last one.
        while (lines[2].size > 1 && lines[2].sumOf { it.length + 1 } > room && lines[1].sumOf { it.length + 1 } + lines[2][0].length < room) lines[1].add(lines[2].removeAt(0))
        return lines.map { line -> if (line.isEmpty()) "" else line.joinToString(",").uppercase() + "," }
    }
}
