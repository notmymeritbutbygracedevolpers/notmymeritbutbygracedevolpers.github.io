package app.printnest.core.policy

import kotlin.math.abs

/** What the user can show the app with a finger. */
enum class Taught(val label: String) { NAME("Customer name"), ADDRESS("Address"), AMOUNT("Amount"), EXPIRY("Expiry date"), VEHICLE("Vehicle number"), MOBILE("Mobile"), NUMBER("Policy number") }

/** How a value stands to the words that lead to it. */
enum class Beside { SAME, RIGHT, BELOW, PLACE }

/**
 * Remembers where one insurer prints a value, after somebody has tapped on it once. [anchor] holds the words next to it,
 * [dx] and [dy] the way from there in points. Insurers change their papers, and then the app learns the new place without an update.
 */
data class Lesson(val insurer: String, val field: Taught, val anchor: String, val beside: Beside, val dx: Float, val dy: Float, val page: Int, val lines: Int = 1)

/** Learns from what was tapped, and finds the same place again on the next policy. */
object Lessons {
    /** Where the words with the numbers [picked] stand on [page], as a rule for the next time. Null when nothing was picked. */
    fun learn(pages: List<PageText>, page: Int, picked: Collection<Int>, field: Taught, insurer: String): Lesson? {
        val text = pages.getOrNull(page) ?: return null
        val words = text.lines.flatMap { it.words }
        val chosen = picked.filter { it in words.indices }.sorted().map { words[it] }
        val first = chosen.firstOrNull() ?: return null
        val left = chosen.minOf { it.left }
        val top = chosen.minOf { it.top }
        val high = first.height
        val lines = text.lines.count { line -> line.words.any { it in chosen } }.coerceAtLeast(1)
        val home = text.lines.flatMap { it.runs }.first { first in it.words }
        val before = home.words.takeWhile { it != first }.joinToString(" ") { it.text }
        if (key(before).length >= SHORTEST) return Lesson(insurer, field, key(before), Beside.SAME, 0f, 0f, page, lines)
        val others = text.lines.flatMap { it.runs }.filter { run -> key(run.text).length >= SHORTEST && run.words.none { it in chosen } }
        others.filter { it.right <= left + 1 && abs(middle(it.top, it.bottom) - middle(first.top, first.bottom)) < high * 0.9f && left - it.right < FAR }.maxByOrNull { it.right }
            ?.let { return Lesson(insurer, field, key(it.text), Beside.RIGHT, left - it.left, top - it.top, page, lines) }
        others.filter { it.bottom <= top + 1 && top - it.bottom < high * 5 && it.left < chosen.maxOf { w -> w.right } && it.right > left }.maxByOrNull { it.bottom }
            ?.let { return Lesson(insurer, field, key(it.text), Beside.BELOW, left - it.left, top - it.top, page, lines) }
        return Lesson(insurer, field, "", Beside.PLACE, left, top, page, lines)
    }

    /** What stands at the taught places of [pages] goes into [policy]. What makes no sense there is left alone. */
    fun use(lessons: List<Lesson>, pages: List<PageText>, policy: Policy): Policy = lessons.filter { it.insurer == policy.insurer }.fold(policy) { now, lesson -> find(lesson, pages)?.let { put(now, lesson.field, it) } ?: now }

    /** The text at the taught place, or null when this paper has nothing there. */
    fun find(lesson: Lesson, pages: List<PageText>): String? {
        val order = pages.indices.sortedBy { if (it == lesson.page) -1 else it }
        for (p in order) {
            val runs = pages[p].lines.flatMap { it.runs }
            if (lesson.beside == Beside.PLACE) {
                if (p != lesson.page) return null
                return near(runs, lesson.dx, lesson.dy)?.let { below(runs, it, lesson.lines) }?.takeIf { good(lesson.field, it) }
            }
            for (run in runs) {
                val at = key(run.text).indexOf(lesson.anchor)
                if (at < 0) continue
                val value = if (lesson.beside == Beside.SAME) behind(run, lesson.anchor).let { rest -> if (lesson.lines > 1) below(runs, run, lesson.lines, rest) else rest } else near(runs.filter { it !== run }, run.left + lesson.dx, run.top + lesson.dy)?.let { below(runs, it, lesson.lines) }
                if (value != null && good(lesson.field, value)) return value
            }
        }
        return null
    }

    /** The words of [run] after those that make up [anchor]. */
    private fun behind(run: Run, anchor: String): String {
        var seen = ""
        for ((i, word) in run.words.withIndex()) {
            seen += key(word.text)
            if (seen.endsWith(anchor) || anchor in seen) return run.words.drop(i + 1).joinToString(" ") { it.text }
        }
        return ""
    }

    private fun near(runs: List<Run>, x: Float, y: Float): Run? = runs.filter { abs(it.left - x) < SIDE && abs(it.top - y) < (it.bottom - it.top) * 0.95f }.minByOrNull { abs(it.left - x) + abs(it.top - y) * 2 }

    private fun below(runs: List<Run>, first: Run, lines: Int, start: String = first.text): String {
        val out = arrayListOf(start)
        var last = first
        repeat(lines - 1) {
            val next = runs.filter { it.top > last.top + 1 && it.top - last.bottom < (last.bottom - last.top) * 1.4f && abs(it.left - last.left) < SIDE }.minByOrNull { it.top } ?: return out.joinToString("\n")
            out += next.text
            last = next
        }
        return out.joinToString("\n")
    }

    fun good(field: Taught, text: String): Boolean = when (field) {
        Taught.NAME -> Reading.person(Reading.latin(text.replace('\n', ' ')), sure = true) != null
        Taught.ADDRESS -> text.count { it.isLetter() } >= 5
        Taught.AMOUNT -> Amounts.first(text) != null
        Taught.EXPIRY -> Dates.all(text).isNotEmpty()
        Taught.VEHICLE -> Reading.plate(text) != null
        Taught.MOBILE -> Reading.phone(text, labelled = true) != null
        Taught.NUMBER -> text.count { it.isDigit() } >= 5
    }

    /** Writes a tapped or found [text] into the right place of [policy]. */
    fun put(policy: Policy, field: Taught, text: String): Policy {
        if (!good(field, text)) return policy
        return when (field) {
            Taught.NAME -> policy.copy(name = Reading.person(Reading.latin(text.replace('\n', ' ')), sure = true).orEmpty())
            Taught.ADDRESS -> {
                val pin = Regex("(?<![\\d/])[1-9]\\d{2} ?\\d{3}(?![\\d/])").find(text)?.value?.replace(" ", "") ?: policy.pin
                val state = States.named(text) ?: States.ofPin(pin) ?: policy.state
                policy.copy(address = AddressPieces.split(Reading.latin(text.replace('\n', ',')), policy.district, state), pin = pin, state = state)
            }
            Taught.AMOUNT -> policy.copy(amount = Amounts.commas(checkNotNull(Amounts.first(text))), amountChecked = true)
            // A period names its first day and then its last one.
            Taught.EXPIRY -> Dates.all(text).map { it.second }.let { days -> policy.copy(expiry = days.max(), start = if (days.size > 1) days.min() else policy.start) }
            Taught.VEHICLE -> policy.copy(vehicle = checkNotNull(Reading.plate(text)), kind = PolicyKind.VEHICLE)
            Taught.MOBILE -> policy.copy(mobile = checkNotNull(Reading.phone(text, labelled = true)))
            Taught.NUMBER -> policy.copy(number = text.trim().split(' ').maxBy { w -> w.count { it.isDigit() } }.trim(':', '.', ','))
        }
    }

    /** A newer lesson for the same value of the same insurer takes the place of the old one. */
    fun with(lessons: List<Lesson>, lesson: Lesson): List<Lesson> = lessons.filter { it.insurer != lesson.insurer || it.field != lesson.field } + lesson

    fun write(lessons: List<Lesson>): String = lessons.joinToString("\n") { listOf(it.insurer, it.field.name, it.anchor, it.beside.name, it.dx, it.dy, it.page, it.lines).joinToString("\t") }

    fun read(text: String): List<Lesson> = text.lines().mapNotNull { line ->
        val p = line.split('\t')
        val field = Taught.entries.firstOrNull { it.name == p.getOrNull(1) }
        val beside = Beside.entries.firstOrNull { it.name == p.getOrNull(3) }
        if (p.size < 8 || field == null || beside == null) null else Lesson(p[0], field, p[2], beside, p[4].toFloatOrNull() ?: 0f, p[5].toFloatOrNull() ?: 0f, p[6].toIntOrNull() ?: 0, p[7].toIntOrNull() ?: 1)
    }

    private fun middle(a: Float, b: Float) = (a + b) / 2

    /** Letters only, because numbers change from one paper to the next. */
    private fun key(text: String): String = Reading.latin(text).lowercase().filter { it in 'a'..'z' }

    private const val SHORTEST = 3
    private const val SIDE = 34f
    private const val FAR = 320f
}
