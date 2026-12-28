package app.printnest.core.hub

import app.printnest.core.policy.ContactMatcher
import app.printnest.core.policy.Day
import app.printnest.core.policy.Policy

/** How near the end of a policy is. */
enum class Due(val label: String) { LATE("Already ended"), TODAY("Ends today"), WEEK("Next 7 days"), MONTH("Next 30 days"), LATER("Later"), UNKNOWN("Without a date") }

/** What came of taking over policies: [saved] are new or fuller ones, [closed] are the earlier policies that they replace. */
data class Taken(val saved: List<Contract>, val closed: List<Contract>, val fresh: Int, val known: Int)

object Renewals {
    /** Days until the policy ends. Negative when it has ended. */
    fun left(contract: Contract, today: Day): Int? = contract.end?.let { it.count - today.count }

    fun due(contract: Contract, today: Day): Due = when (left(contract, today) ?: return Due.UNKNOWN) {
        in Int.MIN_VALUE..-1 -> Due.LATE
        0 -> Due.TODAY
        in 1..7 -> Due.WEEK
        in 8..30 -> Due.MONTH
        else -> Due.LATER
    }

    /** What still has to be renewed. Policies that ended long ago are given up after [forget] days. */
    fun open(all: List<Contract>, today: Day, forget: Int = 90): List<Contract> = all.filter { c -> !c.gone && (c.stage == Stage.OPEN || c.stage == Stage.TOLD) && (left(c, today) ?: 0) >= -forget }.sortedWith(compareBy({ it.end ?: FAR }, { it.name }))

    fun groups(all: List<Contract>, today: Day): Map<Due, List<Contract>> = open(all, today).groupBy { due(it, today) }.toSortedMap()

    /** In plain words how many days are left. */
    fun words(contract: Contract, today: Day): String = when (val n = left(contract, today)) {
        null -> "No date"
        0 -> "Ends today"
        1 -> "Ends tomorrow"
        -1 -> "Ended yesterday"
        else -> if (n > 0) "$n days left" else "Ended ${-n} days ago"
    }

    /** The name of an insurer as people say it: "National" for "National Insurance Company Limited". */
    fun spoken(insurer: String): String {
        val name = insurer.trim()
        if (LIC.containsMatchIn(name)) return "LIC"
        return name.replace(COMPANY, "").removePrefix("The ").trim().ifEmpty { name }
    }

    /** What counts about a policy, for one line below its name. The end of a line may be cut off, so the vehicle or the kind comes first, then the amount. */
    fun facts(contract: Contract): List<String> = listOf(contract.about.takeIf { contract.name.isNotBlank() }.orEmpty(), if (contract.amount > 0) Money.rupees(contract.amount) else "", spoken(contract.insurer)).filter { it.isNotBlank() }.distinct()

    private val LIC = Regex("(?i)^(the )?(lic\\b|life insurance corporation)")
    private val COMPANY = Regex("(?i)\\s+(and allied\\s+|general\\s+)?(insurance|assurance)\\b.*$")

    fun of(policy: Policy, id: String, now: Long, paper: String = "", source: Source = Source.POLICY): Contract = Contract(
        id, name = policy.name, phone = policy.mobile.takeIf { !policy.mobileHidden }.orEmpty(), insurer = policy.insurer, type = policy.type, vehicle = policy.vehicle, number = policy.number, amount = (Money.read(policy.amount) ?: 0), start = policy.start, end = policy.expiry, paper = paper, source = source, changed = now,
    )

    /**
     * Takes over [news]. The same policy is never kept twice, whether it comes from a PDF, a list or a portal. A policy
     * for the same vehicle, or of the same kind for the same person, closes the one of the year before.
     */
    fun take(news: List<Contract>, known: List<Contract>, now: Long): Taken {
        val all = known.filter { !it.gone }.associateBy { it.id }.toMutableMap()
        val saved = LinkedHashMap<String, Contract>()
        val closed = LinkedHashMap<String, Contract>()
        var fresh = 0
        var same = 0
        for (new in news) {
            val twin = all.values.firstOrNull { same(it, new) }
            if (twin != null) {
                same++
                val full = fuller(twin, new, now)
                if (full != twin) {
                    all[full.id] = full
                    saved[full.id] = full
                }
                continue
            }
            fresh++
            // Older papers that are taken over later must not open a renewal that is long done.
            val newer = all.values.any { it.id != new.id && follows(it, new) }
            val kept = if (newer) new.copy(stage = Stage.DONE, changed = now) else new.copy(changed = now)
            all[kept.id] = kept
            saved[kept.id] = kept
            for (old in all.values.filter { it.id != new.id && (it.stage == Stage.OPEN || it.stage == Stage.TOLD) && follows(new, it) }) {
                val done = old.copy(stage = Stage.DONE, changed = now)
                all[done.id] = done
                if (done.id in saved) saved[done.id] = done else closed[done.id] = done
            }
        }
        return Taken(saved.values.toList(), closed.values.toList(), fresh, same)
    }

    /** The policy among the [known] ones that is the same as [new]. */
    fun twin(new: Contract, known: List<Contract>): Contract? = known.firstOrNull { !it.gone && same(it, new) }

    private fun key(text: String): String = text.uppercase().filter { it.isLetterOrDigit() }

    private fun same(a: Contract, b: Contract): Boolean {
        if (a.id == b.id) return true
        val end = a.end != null && a.end == b.end
        val number = key(a.number)
        if (number.length >= 8 && number == key(b.number)) return a.end == null || b.end == null || end
        if (key(a.vehicle).length >= 5 && key(a.vehicle) == key(b.vehicle)) return end
        return end && person(a, b) && (a.type == b.type || a.type.isEmpty() || b.type.isEmpty()) && a.vehicle.isEmpty() == b.vehicle.isEmpty() && (a.vehicle.isEmpty() || key(a.vehicle) == key(b.vehicle))
    }

    /** Whether [new] is the renewal of [old]: the same thing, beginning around the day on which the old policy ends. */
    private fun follows(new: Contract, old: Contract): Boolean {
        val until = old.end ?: return false
        val later = new.end ?: return false
        if (later.count - until.count !in 90..EARLIEST) return false
        if (key(new.vehicle).length >= 5 || key(old.vehicle).length >= 5) return key(new.vehicle) == key(old.vehicle)
        return new.type == old.type && new.type.isNotEmpty() && person(new, old)
    }

    private fun person(a: Contract, b: Contract): Boolean {
        val x = words(a.name)
        val y = words(b.name)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || a.phone.isNotEmpty() && ContactMatcher.ten(a.phone) == ContactMatcher.ten(b.phone)
    }

    private fun words(name: String): Set<String> = name.uppercase().split(Regex("[^A-Z]+")).filter { it.length > 1 && it !in TITLES }.toSet()

    /** Fills the gaps of [old] with what [new] knows. What the user has written stays. */
    private fun fuller(old: Contract, new: Contract, now: Long): Contract {
        val full = old.copy(
            client = old.client.ifEmpty { new.client }, name = old.name.ifEmpty { new.name }, phone = old.phone.ifEmpty { new.phone }, insurer = old.insurer.ifEmpty { new.insurer }, type = old.type.ifEmpty { new.type }, vehicle = old.vehicle.ifEmpty { new.vehicle },
            number = old.number.ifEmpty { new.number }, amount = if (old.amount == 0L) new.amount else old.amount, start = old.start ?: new.start, end = old.end ?: new.end, paper = old.paper.ifEmpty { new.paper },
        )
        return if (full == old) old else full.copy(changed = now)
    }

    private val TITLES = setOf("MR", "MRS", "MS", "MISS", "DR", "SMT", "SRI", "SHRI", "KUM", "ADV")
    private const val EARLIEST = 460
    private val FAR = Day(2199, 12, 31)
}

/** The client that a policy belongs to, found by phone number, or by name and place. */
object Clients {
    fun find(contract: Contract, place: List<String>, pin: String, clients: List<Client>): Client? {
        val here = clients.filter { !it.gone }
        val number = ContactMatcher.ten(contract.phone)
        if (number.length == 10) here.firstOrNull { c -> c.phones.any { ContactMatcher.ten(it) == number } }?.let { return it }
        val name = contract.name.uppercase().filter { it.isLetter() }
        if (name.length < 3) return null
        val named = here.filter { it.name.uppercase().filter { c -> c.isLetter() } == name }
        // Two people can have the same name. The PIN code or the house tells them apart.
        return named.firstOrNull { pin.isNotEmpty() && it.pin == pin } ?: named.firstOrNull { c -> place.any { p -> p.isNotBlank() && c.house.contains(p, ignoreCase = true) } } ?: named.singleOrNull()?.takeIf { it.pin.isEmpty() || pin.isEmpty() }
    }

    /** Every word that was typed has to be somewhere: in the name, the place, a number or a vehicle. */
    fun search(text: String, clients: List<Client>, contracts: List<Contract>): List<Client> {
        val words = text.lowercase().split(' ', ',').filter { it.isNotBlank() }
        val here = clients.filter { !it.gone }.sortedBy { it.name.lowercase() }
        if (words.isEmpty()) return here
        val cars = contracts.filter { !it.gone && it.client.isNotEmpty() }.groupBy { it.client }
        return here.mapNotNull { c ->
            val more = cars[c.id].orEmpty().joinToString(" ") { "${it.vehicle} ${it.vehicle.replace("-", "")} ${it.number} ${it.type} ${it.insurer}" }
            val all = "${c.name} ${c.house} ${c.place} ${c.pin} ${c.phones.joinToString(" ")} ${c.note} $more".lowercase()
            if (words.all { it in all }) c to (if (c.name.lowercase().startsWith(words[0])) 0 else if (words[0] in c.name.lowercase()) 1 else 2) else null
        }.sortedBy { it.second }.map { it.first }
    }

    /** One or two letters that stand for a client without a picture. */
    fun letters(name: String): String = name.split(' ', '.').filter { it.firstOrNull()?.isLetter() == true && it.uppercase() !in setOf("MR", "MRS", "MS", "DR", "SMT") }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
}
