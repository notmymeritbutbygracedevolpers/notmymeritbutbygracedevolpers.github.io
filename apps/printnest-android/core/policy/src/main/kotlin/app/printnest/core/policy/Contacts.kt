package app.printnest.core.policy

import kotlin.math.abs
import kotlin.math.min

/** A contact of the phone. */
data class Person(val name: String, val numbers: List<String>)

enum class Hint(val label: String) { NUMBER("Same last digits"), NAME("Same name"), PLACE("Same place"), VEHICLE("Vehicle number in the name") }

data class Suggestion(val name: String, val number: String, val score: Int, val hints: Set<Hint>)

/** Finds the contact that belongs to a policy, because insurers print the mobile number with stars. */
object ContactMatcher {
    private val TITLES = setOf("MR", "MRS", "MS", "MISS", "DR", "SMT", "SRI", "SHRI", "KUM", "FR", "SR", "ADV", "PROF", "MASTER", "THE")
    private val COMMON = setOf("HOUSE", "POST", "EAST", "WEST", "NORTH", "SOUTH", "ROAD", "KERALA", "DISTRICT", "TALUK", "NEAR", "STREET", "VILLAGE")

    /** Ten digits without the code of the country, or the number as it is when it is shorter. */
    fun ten(number: String): String = number.filter { it.isDigit() }.let { if (it.length > 10) it.takeLast(10) else it }

    /** The best matches for [policy], the most likely one first. */
    fun rank(policy: Policy, people: Iterable<Person>, most: Int = 8): List<Suggestion> {
        val names = tokens(policy.name).filter { it !in TITLES && it.length > 2 }
        val places = policy.address.flatMap { tokens(it) }.filter { it.length > 3 && it !in COMMON }.toSet()
        val plate = policy.vehicle.takeLastWhile { it.isDigit() }.takeIf { it.length >= 3 }
        val end = policy.mobileEnd
        val out = ArrayList<Suggestion>()
        for (person in people) {
            val words = tokens(person.name)
            val byName = names.sumOf { wanted -> words.maxOfOrNull { likeness(wanted, it) } ?: 0 }
            val byPlace = min(places.count { place -> words.any { likeness(place, it) > 0 } } * 6, 12)
            val byPlate = if (plate != null && plate in person.name.filter { it.isLetterOrDigit() }) 25 else 0
            for (number in person.numbers.map { ten(it) }.filter { it.length >= 8 }.distinct()) {
                val byNumber = when {
                    end.isEmpty() -> 0
                    number.endsWith(end) -> if (end.length >= 10) 100 else 10 + end.length * 9
                    // The customer may have a second number, so a contact that is named after the vehicle still counts.
                    byPlate > 0 -> -15
                    else -> -30
                }
                val score = byName + byPlace + byPlate + byNumber
                if (score < LEAST || byName + byPlate + byPlace == 0 && end.length < 3) continue
                out += Suggestion(person.name, number, score, buildSet {
                    if (byNumber > 0) add(Hint.NUMBER)
                    if (byName > 0) add(Hint.NAME)
                    if (byPlace > 0) add(Hint.PLACE)
                    if (byPlate > 0) add(Hint.VEHICLE)
                })
            }
        }
        // Two digits alone fit one contact in a hundred, so they only help when nothing better is known.
        if (out.isEmpty() && end.length == 2) return people.flatMap { p -> p.numbers.map { ten(it) }.filter { it.length == 10 && it.endsWith(end) }.distinct().map { Suggestion(p.name, it, LEAST, setOf(Hint.NUMBER)) } }.take(most)
        return out.sortedByDescending { it.score }.distinctBy { it.number }.take(most)
    }

    /** Adds the other numbers of the people in [found], because somebody may use WhatsApp with the second one. */
    fun withOthers(found: List<Suggestion>, people: Iterable<Person>): List<Suggestion> = found.flatMap { s ->
        val more = if (s.name.isBlank()) emptyList() else people.filter { it.name == s.name }.flatMap { it.numbers }.map { ten(it) }.filter { it.length >= 8 }
        listOf(s) + more.map { Suggestion(s.name, it, 0, emptySet()) }
    }.distinctBy { it.name to ten(it.number) }

    /** Contacts whose name or number contains what was typed. Every word has to fit. */
    fun search(text: String, people: Iterable<Person>, most: Int = 60): List<Suggestion> {
        val words = text.uppercase().split(' ', ',').filter { it.isNotBlank() }
        if (words.isEmpty()) return people.asSequence().flatMap { p -> p.numbers.map { Suggestion(p.name, ten(it), 0, emptySet()) } }.filter { it.number.length >= 8 }.distinctBy { it.name to it.number }.take(most).toList()
        val out = ArrayList<Suggestion>()
        for (person in people) {
            val name = person.name.uppercase()
            for (number in person.numbers.map { ten(it) }.distinct()) {
                if (number.length < 8 || !words.all { it in name || it.any(Char::isDigit) && it.filter(Char::isDigit) in number }) continue
                out += Suggestion(person.name, number, if (words.any { name.startsWith(it) }) 2 else 1, emptySet())
            }
        }
        return out.sortedByDescending { it.score }.take(most)
    }

    private fun tokens(text: String): List<String> = text.uppercase().split(Regex("[^A-Z0-9]+")).filter { it.isNotEmpty() }

    /** 20 for the same word, 12 for one that is only spelled differently, as in KATTAPPANA and KATTAPANA. */
    internal fun likeness(a: String, b: String): Int = when {
        a == b -> 20
        a.length < 4 || b.length < 4 || abs(a.length - b.length) > 2 -> 0
        a.length >= 5 && b.length >= 5 && distance(a, b) <= if (a.length >= 8) 2 else 1 -> 12
        else -> 0
    }

    private fun distance(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) next[j] = min(min(next[j - 1], row[j]) + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            row = next
        }
        return row[b.length]
    }

    private const val LEAST = 12
}

/** Phone numbers in any text, for sending a document to somebody who is named in it. */
object PhoneNumbers {
    private val MOBILE = Regex("(?<![\\d*xX.-])(?:\\+?91[ -]?|0)?([6-9]\\d{4}[ -]?\\d{5})(?!\\d)")

    fun mobiles(text: String): List<String> = MOBILE.findAll(text).map { m -> m.groupValues[1].filter { it.isDigit() } }.distinct().toList()

    /** The form that WhatsApp wants: country code and number, digits only. */
    fun international(number: String, country: String = "91"): String {
        val digits = number.filter { it.isDigit() }.trimStart('0')
        return if (digits.length == 10) country + digits else digits
    }
}
