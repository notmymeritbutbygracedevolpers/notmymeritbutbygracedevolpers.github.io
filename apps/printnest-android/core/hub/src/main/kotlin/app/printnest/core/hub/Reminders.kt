package app.printnest.core.hub

import app.printnest.core.policy.Day

/** What the morning brings. */
data class Digest(val day: Day, val renewals: List<Contract>, val late: List<Contract>, val tasks: List<Task>, val birthdays: List<Client>) {
    val isEmpty: Boolean get() = renewals.isEmpty() && late.isEmpty() && tasks.isEmpty() && birthdays.isEmpty()

    /** One line for the notice, such as "3 renewals, 1 job". */
    val line: String get() = listOfNotNull(
        count(renewals.size, "renewal"), if (late.isEmpty()) null else "${late.size} already ended", count(tasks.size, "job"), count(birthdays.size, "birthday"),
    ).joinToString(", ")

    private fun count(n: Int, word: String): String? = if (n == 0) null else "$n $word" + if (n == 1) "" else "s"
}

object Reminders {
    /** On so many days before the end somebody is reminded. */
    val STEPS = listOf(30, 15, 7, 3, 1, 0)

    /** Everything for [today]: policies that reach one of the [steps] or end within a week, open jobs, birthdays. */
    fun digest(contracts: List<Contract>, tasks: List<Task>, clients: List<Client>, today: Day, steps: Collection<Int> = STEPS): Digest {
        val open = Renewals.open(contracts, today)
        val near = open.filter { c -> Renewals.left(c, today)?.let { it in 0..7 || it in steps } == true }
        val late = open.filter { c -> Renewals.left(c, today)?.let { it in -30..-1 } == true }
        return Digest(today, near, late, due(tasks, today), clients.filter { c -> !c.gone && c.birth?.let { it.month == today.month && it.day == today.day } == true })
    }

    /** Those of which exactly today one step is reached. Each of them gets a notice of its own, and nobody is reminded twice. */
    fun steps(contracts: List<Contract>, today: Day, steps: Collection<Int> = STEPS): List<Contract> = Renewals.open(contracts, today).filter { Renewals.left(it, today) in steps }

    fun due(tasks: List<Task>, today: Day): List<Task> = tasks.filter { !it.gone && !it.done && it.day != null && it.day <= today }.sortedWith(compareBy({ it.day }, { if (it.minute < 0) 0 else it.minute }))

    /** Jobs in the order in which they are to be done: with a day first, the ones without a day last. */
    fun open(tasks: List<Task>): List<Task> = tasks.filter { !it.gone && !it.done }.sortedWith(compareBy({ it.day ?: Day(2199, 12, 31) }, { it.minute }, { it.title.lowercase() }))

    /** The next minute of the next days at which a job wants to be heard. */
    fun nextAlarm(tasks: List<Task>, today: Day, minute: Int): Task? = tasks.filter { t -> !t.gone && !t.done && t.day != null && t.minute >= 0 && (t.day > today || t.day == today && t.minute > minute) }.minWithOrNull(compareBy({ it.day }, { it.minute }))
}
