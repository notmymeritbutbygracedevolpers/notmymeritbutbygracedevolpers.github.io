package app.printnest.core.policy

/**
 * Reads insurance policies. It looks for the words that insurers print in front of a value and takes what stands next to
 * them or below. It was made for the motor, two-wheeler and health policies of National, United India, New India and
 * Star Health, and falls back to the usual words of the trade for all others.
 */
class PolicyReader(pages: List<PageText>, private val places: PinDirectory? = null) {
    private class Cell(val page: Int, val line: Int, val run: Run, val text: String)

    private val lines: List<List<Cell>> = pages.flatMapIndexed { p, page -> page.lines.map { p to it } }
        .mapIndexed { i, (p, line) -> line.runs.map { Cell(p, i, it, latin(it.text)) }.filter { it.text.isNotEmpty() } }
    private val cells: List<Cell> = lines.flatten()
    private val lineTexts: List<String> = lines.map { l -> l.joinToString("  ") { it.text } }
    private val whole: String = lineTexts.joinToString("\n")

    /** Null when the document is no insurance policy. */
    fun read(): Policy? {
        if (!INSURANCE.containsMatchIn(whole) || !POLICY.containsMatchIn(whole)) return null
        // The same name can stand in several places. The one with an address below it is the right one.
        val names = names()
        val homes = names.take(MOST_NAMES).map { it to home(it) }
        val best = homes.maxByOrNull { (_, home) -> (if (home.pin.isNotEmpty()) 2 else 0) + minOf(home.pieces.size, 3) }
        val name = best?.first
        val home = best?.second ?: home(null)
        val vehicle = vehicle()
        val health = Regex("mediclaim|health insurance|hospitali[sz]ation|medi ?classic", RegexOption.IGNORE_CASE).containsMatchIn(lineTexts.take(TITLE_LINES).joinToString("\n"))
        val (start, end) = period()
        val (amount, checked) = amount()
        val policy = Policy(
            insurer(), if (vehicle.isNotEmpty()) PolicyKind.VEHICLE else if (health) PolicyKind.HEALTH else PolicyKind.OTHER, number(), name?.second.orEmpty(),
            home.pieces, home.district, home.state, home.pin, vehicle, start, end, amount, checked, mobile(home),
        )
        return policy.takeIf { it.found >= ENOUGH }
    }

    // ---- Finding values ----

    /** The first value that [good] accepts: behind the label, in the next cell, or below it. */
    private fun <T : Any> value(label: Regex, below: Int = 0, good: (String) -> T?): T? {
        for (cell in cells) {
            val match = label.find(cell.text) ?: continue
            if (PREVIOUS.containsMatchIn(cell.text.substring(0, match.range.first))) continue
            good(clean(cell.text.substring(match.range.last + 1)))?.let { return it }
            val right = lines[cell.line].filter { it.run.left > cell.run.left }
            for (next in right.take(2)) good(clean(next.text))?.let { return it }
            for (l in cell.line + 1..minOf(cell.line + below, lines.size - 1)) {
                lines[l].filter { it.page == cell.page && it.run.left < cell.run.right + SLACK && it.run.right > cell.run.left - SLACK }.forEach { under -> good(clean(under.text))?.let { return it } }
            }
        }
        return null
    }

    private fun clean(text: String): String = text.trimStart(' ', ':', '-', '=', '.', '/').trim()

    private fun insurer(): String = INSURERS.minByOrNull { (key, _) -> whole.indexOf(key, ignoreCase = true).let { if (it < 0) Int.MAX_VALUE else it } }
        ?.takeIf { whole.contains(it.first, ignoreCase = true) }?.second.orEmpty()

    private fun number(): String = value(Regex("Policy (?:No|Number)\\b\\.?", RegexOption.IGNORE_CASE), below = 2) { t -> Regex("^[A-Z0-9][A-Z0-9/-]{7,30}").find(t)?.value?.takeIf { v -> v.count { it.isDigit() } >= 6 } }.orEmpty()

    // ---- Name ----

    /** Everything that looks like the name of the customer, the best labels first, with the lines where it stands. */
    private fun names(): List<Pair<Int, String>> {
        val out = ArrayList<Pair<Int, String>>()
        for (label in NAME_LABELS) for (cell in cells) {
            val match = label.find(cell.text) ?: continue
            if (OTHERS_NAME.containsMatchIn(cell.text.substring(0, match.range.first))) continue
            val next = lines[cell.line].firstOrNull { it.run.left > cell.run.left && clean(it.text).isNotEmpty() }
            (person(cell.text.substring(match.range.last + 1)) ?: next?.let { person(it.text) })?.let { out += cell.line to it }
        }
        // A letter starts with "To," and the name below it.
        for ((i, line) in lineTexts.withIndex()) {
            if (!Regex("^To\\s*,?(\\s{2}.*)?$", RegexOption.IGNORE_CASE).matches(line)) continue
            lines.getOrNull(i + 1)?.firstOrNull()?.let { person(it.text) }?.let { out += i + 1 to it }
        }
        return out
    }

    private fun person(raw: String): String? {
        val text = clean(raw).split(NEXT_LABEL)[0].substringBefore('/').trim(' ', '.', ',', ':', '-').replace(Regex("\\s+"), " ")
        return text.takeIf { t -> t.length in 3..70 && t.count { it.isLetter() } >= 3 && t.none { it.isDigit() } && !NO_NAME.containsMatchIn(t) }
    }

    // ---- Address ----

    private class Home(val pieces: List<String>, val district: String, val state: String, val pin: String, val page: Int, val from: Int, val to: Int, val limit: Float)

    /** The address stands close to the name. The one of the insurer's office, which looks the same, is left out. */
    private fun home(name: Pair<Int, String>?): Home {
        val at = name?.first ?: 0
        val start = cells.filter { it.line >= at && it.line - at < NEAR }.firstOrNull { c -> ADDRESS_LABEL.find(c.text)?.let { !OFFICE.containsMatchIn(c.text.substring(0, it.range.last + 1)) } == true }
        val block = if (start != null) labelled(start) else letter(at)
        val best = if (block.text.count { it.isLetter() } < 6 && name != null) letter(at) else block
        val area = (best.from..minOf(best.to + 4, lines.size - 1)).flatMap { l -> lines[l].filter { it.page == best.page && it.run.left < best.limit } }.joinToString("  ") { it.text }
        val pin = Regex("P[il1]n(?: ?code)?\\s*[:.-]?\\s*([1-9]\\d{2} ?\\d{3})\\b", RegexOption.IGNORE_CASE).find(area)?.groupValues?.get(1)?.replace(" ", "")
            ?: Regex("(?<![\\d/])[1-9]\\d{5}(?![\\d/])").find(best.text)?.value ?: Regex("(?<![\\d/])[1-9]\\d{5}(?![\\d/])").find(area)?.value.orEmpty()
        val district = Regex("District\\s*:\\s*([A-Z][A-Z .]+)", RegexOption.IGNORE_CASE).find(area)?.groupValues?.get(1)?.split(NEXT_LABEL)?.get(0)?.trim(' ', ',', '.').orEmpty()
            .ifEmpty { places?.district(pin).orEmpty() }
        val state = Regex("State\\s*:\\s*([A-Z][A-Z ]+)", RegexOption.IGNORE_CASE).find(area)?.groupValues?.get(1)?.split(NEXT_LABEL)?.get(0)?.trim().orEmpty().uppercase()
            .ifEmpty { States.named(area) ?: States.ofPin(pin).orEmpty() }
        return Home(AddressPieces.split(best.text, district, state), district, state, pin, best.page, best.from, best.to, best.limit)
    }

    private class Block(val text: String, val page: Int, val from: Int, val to: Int, val limit: Float)

    private fun labelled(start: Cell): Block {
        val match = checkNotNull(ADDRESS_LABEL.find(start.text))
        val here = lines[start.line]
        val behind = clean(start.text.substring(match.range.last + 1))
        val nextCell = here.firstOrNull { it.run.left > start.run.left && clean(it.text).isNotEmpty() }
        // "Insured Address" can stand in a column of its own, with the address in the next one.
        val split = behind.isEmpty() && nextCell != null && !LABEL.containsMatchIn(nextCell.text)
        val first = if (split) checkNotNull(nextCell) else start
        val valueLeft = when {
            split -> first.run.left
            behind.isEmpty() -> start.run.left
            else -> start.run.words.firstOrNull { w -> latin(w.text).isNotEmpty() && behind.startsWith(clean(latin(w.text)).ifEmpty { "\u0000" }) }?.left ?: start.run.left
        }
        val limit = here.firstOrNull { it.run.left > first.run.left && clean(it.text).isNotEmpty() && (LABEL.containsMatchIn(it.text) || it.run.left > first.run.right + SLACK) }?.run?.left?.minus(2f) ?: Float.MAX_VALUE
        val parts = ArrayList<String>()
        val opening = if (split) clean(first.text) else behind
        val stopNow = END.find(opening)
        parts += if (stopNow == null) opening else opening.substring(0, stopNow.range.first)
        var last = start.line
        var foot = first.run.bottom
        if (stopNow == null) for (l in start.line + 1..minOf(start.line + LONGEST, lines.size - 1)) {
            val line = lines[l].filter { it.page == start.page && it.run.left < limit }
            val piece = line.firstOrNull { c -> kotlin.math.abs(c.run.left - valueLeft) < COLUMN || !split && kotlin.math.abs(c.run.left - start.run.left) < COLUMN }
            // A line of the other column in between does not end the address.
            if (piece == null) if (lines[l].all { it.run.left >= limit }) continue else break
            // A label further left, or some empty space, means that the next row of the table has begun.
            if (split && lines[l].any { it.run.left < valueLeft - COLUMN }) break
            if (piece.run.top - foot > piece.run.bottom - piece.run.top) break
            foot = piece.run.bottom
            val stop = END.find(piece.text)
            last = l
            if (stop != null) {
                parts += piece.text.substring(0, stop.range.first)
                break
            }
            parts += piece.text
        }
        return Block(parts.filter { it.isNotBlank() }.joinToString("\n"), start.page, start.line, last, limit)
    }

    /** The lines below the name, as at the top of a letter or in a narrow column. */
    private fun letter(at: Int): Block {
        val head = lines.getOrNull(at)?.firstOrNull { c -> NAME_LABELS.none { it.containsMatchIn(c.text) } && person(c.text) != null } ?: return Block("", 0, 0, 0, Float.MAX_VALUE)
        val limit = lines[at].firstOrNull { it.run.left > head.run.right }?.run?.left?.minus(2f) ?: (head.run.left + LETTER_WIDTH)
        val parts = ArrayList<String>()
        var last = at
        for (l in at + 1..minOf(at + LONGEST, lines.size - 1)) {
            val piece = lines[l].firstOrNull { it.page == head.page && kotlin.math.abs(it.run.left - head.run.left) < COLUMN } ?: if (lines[l].all { it.run.left >= limit || it.page != head.page }) continue else break
            if (END.find(piece.text)?.range?.first == 0) break
            parts += piece.text
            last = l
        }
        return Block(parts.joinToString("\n"), head.page, at, last, limit)
    }

    // ---- Vehicle ----

    private fun vehicle(): String {
        val plate = { t: String -> PLATE.findAll(t.uppercase()).firstNotNullOfOrNull { plate(it) } }
        value(PLATE_LABEL, below = 4, good = plate)?.let { return it }
        return PLATE.findAll(whole.uppercase()).mapNotNull { plate(it) }.groupingBy { it }.eachCount().filter { it.value >= 2 }.maxByOrNull { it.value }?.key.orEmpty()
    }

    private fun plate(match: MatchResult): String? {
        val (state, office, series, number) = match.destructured
        if (state !in States.PLATES) return null
        return listOf(state, office.padStart(2, '0'), series, number).filter { it.isNotEmpty() }.joinToString("-")
    }

    // ---- Dates ----

    private fun period(): Pair<Day?, Day?> {
        val spans = ArrayList<Triple<Day?, Day, Int>>()
        for (i in lineTexts.indices) {
            val text = lineTexts[i] + " " + if (Regex("\\b(to|upto|till|of|on)\\s*:?\\s*$", RegexOption.IGNORE_CASE).containsMatchIn(lineTexts[i])) lineTexts.getOrNull(i + 1).orEmpty() else ""
            if (PREVIOUS.containsMatchIn(text)) continue
            val dates = Dates.all(text)
            if (dates.isEmpty()) continue
            val midnight = Regex("midnight\\s*(?:of|on)?\\s*:?\\s*", RegexOption.IGNORE_CASE).find(text)?.let { m -> dates.firstOrNull { it.first >= m.range.last - 1 }?.second }
            val ending = Regex("expiry|expires|valid\\s*(?:till|upto|up to)|end date|risk end|\\bto\\b", RegexOption.IGNORE_CASE).findAll(text).firstNotNullOfOrNull { m -> dates.firstOrNull { it.first > m.range.first }?.second }
            val end = midnight ?: ending ?: continue
            val start = dates.firstOrNull { it.second < end }?.second
            val long = start?.let { end.count - it.count }
            val whole = long != null && listOf(1, 2, 3, 5).any { kotlin.math.abs(long - it * 365.25) < 3 }
            val weight = (if (midnight != null) 3 else 1) + (if (whole) 4 else 0) + if (Regex("period|effective|insurance", RegexOption.IGNORE_CASE).containsMatchIn(text)) 1 else 0
            spans += Triple(start.takeIf { whole }, end, weight)
        }
        val end = spans.groupBy { it.second }.maxByOrNull { (_, same) -> same.sumOf { it.third } }?.key
        return spans.firstOrNull { it.second == end && it.first != null }?.first to end
    }

    // ---- Amount ----

    private fun amount(): Pair<String, Boolean> {
        val spelled = Amounts.wordsIn(whole)
        val found = LinkedHashMap<Long, Int>()
        for ((rank, label) in AMOUNT_LABELS.withIndex()) for (cell in cells) {
            val match = label.find(cell.text) ?: continue
            if (Regex("sum insured|idv|\\bOD\\b|\\bTP\\b|value", RegexOption.IGNORE_CASE).containsMatchIn(cell.text)) continue
            val options = listOf(cell.text.substring(match.range.last + 1)) + lines[cell.line].filter { it.run.left > cell.run.left }.take(1).map { it.text } +
                lines.getOrNull(cell.line + 1).orEmpty().filter { it.run.left > cell.run.left }.map { it.text }
            val value = options.firstNotNullOfOrNull { Amounts.first(it) } ?: continue
            if (value >= LEAST) found.merge(value, AMOUNT_LABELS.size - rank, ::maxOf)
        }
        val checked = found.keys.filter { Amounts.words(it) in spelled }
        val best = checked.maxOrNull() ?: found.maxByOrNull { it.value }?.key ?: return "" to false
        return Amounts.commas(best) to (best in checked)
    }

    // ---- Mobile ----

    private fun mobile(home: Home): String {
        val near = (home.from..minOf(home.to + 6, lines.size - 1)).flatMap { lines[it] }.filter { it.page == home.page }
        val hidden = near.filter { c -> !Regex("office|agent|channel|issuing", RegexOption.IGNORE_CASE).containsMatchIn(c.text) }.firstNotNullOfOrNull { c -> phone(c.text, PHONE_LABEL.containsMatchIn(c.text) || lines[c.line].any { it.run.right < c.run.left && PHONE_LABEL.containsMatchIn(it.text) }) }
            ?: cells.filter { Regex("mobile|phone", RegexOption.IGNORE_CASE).containsMatchIn(it.text) }.firstNotNullOfOrNull { c -> phone(c.text, true)?.takeIf { '*' in it } }
        if (hidden != null && '*' !in hidden) return hidden
        // Some insurers hide the number on one page and print it in full on another one.
        val end = hidden.orEmpty().takeLastWhile { it.isDigit() }
        val full = value(Regex("Validated Mobile[^:]*|Mobile (?:No|Number)[^:]*(?:owner|insured|customer|proposer)", RegexOption.IGNORE_CASE)) { t -> phone(t, true)?.takeIf { '*' !in it } }
        return full?.takeIf { it.endsWith(end) } ?: hidden.orEmpty()
    }

    private fun phone(text: String, labelled: Boolean): String? {
        for (match in PHONE.findAll(text)) {
            val value = match.value.replace(Regex("[\\s-]"), "").map { if (it.isDigit()) it else '*' }.joinToString("")
            val digits = value.count { it.isDigit() }
            if (value.length < 8 || digits < 2 || '*' !in value && !labelled) continue
            val ten = value.takeLast(10).padStart(10, '*')
            if ('*' in ten && !ten.last().isDigit() || '*' !in ten && ten[0] !in '6'..'9') continue
            return ten
        }
        return null
    }

    companion object {
        private val INSURANCE = Regex("insurance|assurance|mediclaim|insured|nic\\.co\\.in", RegexOption.IGNORE_CASE)
        private val POLICY = Regex("policy", RegexOption.IGNORE_CASE)

        /** Whether the first pages of a paper sound like insurance at all. All others need not be read any further. */
        fun likely(pages: List<PageText>): Boolean = pages.any { page -> page.lines.any { latin(it.text).let { t -> INSURANCE.containsMatchIn(t) || POLICY.containsMatchIn(t) } } }

        private const val TITLE_LINES = 60
        private const val ENOUGH = 4
        private const val MOST_NAMES = 8
        private const val SLACK = 14f
        private const val COLUMN = 11f
        private const val NEAR = 14
        private const val LONGEST = 7
        private const val LETTER_WIDTH = 230f
        private const val LEAST = 50L
        private val PREVIOUS = Regex("prev(?:ious)?\\b|expiring policy", RegexOption.IGNORE_CASE)
        private val NAME_LABELS = listOf(
            "Customer Name", "Insured Name(?:/ID)?", "Name of (?:the )?Insured(?: Person)?", "Proposer Name", "Name of (?:the )?(?:Proposer|Policy ?holder|Customer)", "Policy ?holder(?:'?s)? Name", "Insured'?s? Name", "^Insured\\s*:", "^Name\\s*:",
        ).map { Regex(it, RegexOption.IGNORE_CASE) }
        private val OTHERS_NAME = Regex("agent|office|nominee|channel|dealer|father|broker|intermediary", RegexOption.IGNORE_CASE)
        private val NO_NAME = Regex("address|policy|insurance|\\boffice\\b|customer|details|\\bdob\\b|gender|email|mobile", RegexOption.IGNORE_CASE)
        private val ADDRESS_LABEL = Regex("(?:Insured|Proposer|Customer|Communication|Correspondence|Mailing|Permanent)?'?s?\\s*Address(?: of (?:the )?(?:Insured|Proposer))?\\s*:?", RegexOption.IGNORE_CASE)
        private val OFFICE = Regex("office|issuing|branch|registered|agent|e-?mail", RegexOption.IGNORE_CASE)
        private val NEXT_LABEL = Regex("\\s{2,}|\\b(?:Customer ID|PAN\\b|Address|City|District|State|Pin\\b|Pincode|Phone|Mobile|Telephone|E-?mail|Agent|GSTIN|Aadha?ar)\\b", RegexOption.IGNORE_CASE)
        private val LABEL = Regex("\\b(?:Phone|Telephone|Mobile|E-?mail|PAN|GSTIN|Customer ID|AADHAR|Contact|Policy|Issuing|SAC|Office)\\b", RegexOption.IGNORE_CASE)
        private val END = Regex("/?\\b(?:City|District|State\\s*:|Pin ?code|Pin\\s*:|Phone|Mobile|Telephone|Tel\\b|Contact|E-?mail|GSTIN|PAN\\b|Aadha?ar|Cell\\s*:|Business|Period|Policy|Customer|Dear|Occupation|Name\\s*:)", RegexOption.IGNORE_CASE)
        private val PLATE_LABEL = Regex("Reg(?:n|istration)?\\.?\\s*(?:Number|No|Mark)|Vehicle (?:Registration )?(?:Number|No)\\b", RegexOption.IGNORE_CASE)
        private val PLATE = Regex("(?<![A-Z0-9])([A-Z]{2})[ -]{0,3}(\\d{1,2})[ -]{0,3}([A-Z]{0,3})[ -]{0,3}(\\d{1,4})(?![A-Z0-9])")
        private val PHONE_LABEL = Regex("phone|mobile|cell\\b|contact|\\bmob\\b|tel\\b", RegexOption.IGNORE_CASE)
        private val PHONE = Regex("(?<![A-Za-z0-9@*])[*xX\\d][*xX\\d \\-]{6,13}\\d(?![A-Za-z0-9@])")
        private val AMOUNT_LABELS = listOf(
            "Total Payable(?: Premium| in Rs)?", "Gross Premium Payable", "Net Payable", "Total \\(Rounded Off\\)", "Total Amount", "Total Premium Payable", "Final Premium(?! Calc)", "Premium Payable", "Amount Payable", "Total Premium", "Gross Premium", "Receipt Amount", "Amount Received", "a sum of",
        ).map { Regex(it, RegexOption.IGNORE_CASE) }
        private val INSURERS = listOf(
            "National Insurance" to "National Insurance", "nic.co.in" to "National Insurance", "United India" to "United India Insurance", "New India Assurance" to "New India Assurance", "Star Health" to "Star Health", "Oriental Insurance" to "Oriental Insurance",
            "HDFC ERGO" to "HDFC ERGO", "ICICI Lombard" to "ICICI Lombard", "Bajaj Allianz" to "Bajaj Allianz", "Tata AIG" to "Tata AIG", "SBI General" to "SBI General", "Reliance General" to "Reliance General", "Go Digit" to "Digit", "Acko" to "ACKO",
            "IFFCO" to "IFFCO Tokio", "Cholamandalam" to "Chola MS", "Royal Sundaram" to "Royal Sundaram", "Future Generali" to "Future Generali", "Universal Sompo" to "Universal Sompo", "Shriram General" to "Shriram General", "Magma" to "Magma",
            "Liberty General" to "Liberty", "Kotak" to "Kotak General", "Care Health" to "Care Health", "Niva Bupa" to "Niva Bupa", "Aditya Birla Health" to "Aditya Birla Health", "ManipalCigna" to "ManipalCigna", "Life Insurance Corporation" to "LIC",
        )

        /** Forms are often printed in two languages at once. Only the Latin half is read. */
        private fun latin(text: String): String = text.map { if (it.code < 0x250 || it == '\u20B9' || it.code in 0x2010..0x201F) it else ' ' }.joinToString("").replace(Regex("\\s+"), " ").replace(Regex("^[ /]+"), "").trim()
    }
}
