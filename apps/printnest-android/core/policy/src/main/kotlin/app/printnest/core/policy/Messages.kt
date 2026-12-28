package app.printnest.core.policy

enum class Tongue(val label: String) { ENGLISH("English"), MALAYALAM("\u0D2E\u0D32\u0D2F\u0D3E\u0D33\u0D02") }

/** The words that go with a policy to the customer, and the ones that remind of it a year later. */
object Messages {
    private const val POLICY_ML = "\u0D2A\u0D4B\u0D33\u0D3F\u0D38\u0D3F"
    private const val AMOUNT_ML = "\u0D24\u0D41\u0D15"
    private const val NEXT_ML = "\u0D05\u0D1F\u0D41\u0D24\u0D4D\u0D24 \u0D2A\u0D41\u0D24\u0D41\u0D15\u0D4D\u0D15\u0D7D"
    private const val VEHICLE_ML = "\u0D35\u0D3E\u0D39\u0D28\u0D02"
    private const val ATTACHED_ML = "\u0D28\u0D3F\u0D19\u0D4D\u0D19\u0D33\u0D41\u0D1F\u0D46 \u0D2A\u0D4B\u0D33\u0D3F\u0D38\u0D3F \u0D07\u0D24\u0D4B\u0D1F\u0D4A\u0D2A\u0D4D\u0D2A\u0D02 \u0D05\u0D2F\u0D15\u0D4D\u0D15\u0D41\u0D28\u0D4D\u0D28\u0D41."
    private const val ENDS_ML = "\u0D28\u0D3F\u0D19\u0D4D\u0D19\u0D33\u0D41\u0D1F\u0D46 \u0D07\u0D7B\u0D37\u0D41\u0D31\u0D7B\u0D38\u0D4D \u0D05\u0D35\u0D38\u0D3E\u0D28\u0D3F\u0D15\u0D4D\u0D15\u0D41\u0D28\u0D4D\u0D28 \u0D24\u0D40\u0D2F\u0D24\u0D3F"
    private const val PLEASE_ML = "\u0D05\u0D24\u0D3F\u0D28\u0D4D \u0D2E\u0D41\u0D2E\u0D4D\u0D2A\u0D4D \u0D2A\u0D41\u0D24\u0D41\u0D15\u0D4D\u0D15\u0D41\u0D15."

    /** 29-12-2027, as it is written in the paper register. */
    fun day(day: Day): String = "%02d-%02d-%04d".format(day.day, day.month, day.year)

    /** What the policy is about: the vehicle, or else the kind of insurance. */
    fun about(policy: Policy): String = policy.vehicle.ifEmpty { policy.type.ifEmpty { "Insurance" } }

    /** Rows of a label and a value. WhatsApp shows text between these marks in letters of the same width, so the columns stand straight. */
    fun columns(rows: List<Pair<String, String>>): String {
        val filled = rows.filter { it.second.isNotBlank() }
        val wide = filled.maxOfOrNull { it.first.length } ?: return ""
        return "```" + filled.joinToString("\n") { (label, value) -> label.padEnd(wide) + " : " + value } + "```"
    }

    /** Goes with the policy when it is sent. [paid] is how the amount was paid, [sender] stands at the end. */
    fun policy(policy: Policy, paid: String = "cash", tongue: Tongue = Tongue.ENGLISH, sender: String = "", link: Boolean = false): String {
        val amount = if (policy.amount.isBlank()) "" else "\u20B9${policy.amount}/-" + if (paid.isBlank()) "" else " $paid"
        val next = policy.expiry?.let { day(it) }.orEmpty()
        val body = if (tongue == Tongue.ENGLISH) {
            listOf(if (policy.name.isBlank()) "Your policy is attached." else "Dear ${policy.name},\nyour policy is attached.", columns(listOf("Policy" to about(policy), "Insurer" to policy.insurer, "Amount" to amount, "Next renewal" to next)))
        } else {
            val rows = listOf(POLICY_ML to about(policy), AMOUNT_ML to amount, NEXT_ML to next).filter { it.second.isNotBlank() }
            listOf(listOf(policy.name.ifBlank { null }?.let { "$it," }, ATTACHED_ML).filterNotNull().joinToString("\n"), rows.joinToString("\n") { (label, value) -> "*$label* : $value" })
        }
        val save = if (link && policy.expiry != null) "Reminder for your calendar:\n" + calendar(policy) else ""
        return (body + save + sender).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    /** Asks the customer to renew. */
    fun reminder(policy: Policy, today: Day, tongue: Tongue = Tongue.ENGLISH, sender: String = ""): String {
        val end = policy.expiry
        val left = end?.let { it.count - today.count }
        val body = if (tongue == Tongue.ENGLISH) {
            val whose = if (policy.vehicle.isNotEmpty()) "The insurance of your vehicle *${policy.vehicle}*" else "Your *${policy.type.ifEmpty { "insurance" }.let { if (it == "insurance") it else "$it insurance" }}*"
            val ends = when {
                end == null || left == null -> "is due for renewal."
                left < 0 -> "ended on *${day(end)}*. Please renew it soon, because there is no cover now."
                left == 0 -> "ends *today*. Please renew it today."
                else -> "ends on *${day(end)}*. Please renew it before that day."
            }
            listOf(if (policy.name.isBlank()) "Hello," else "Dear ${policy.name},", "$whose $ends", columns(listOf("Insurer" to policy.insurer, "Last amount" to if (policy.amount.isBlank()) "" else "\u20B9${policy.amount}/-")))
        } else {
            listOf(listOf(policy.name.ifBlank { null }?.let { "$it," }, "$VEHICLE_ML / $POLICY_ML: *${about(policy)}*", "$ENDS_ML: *${end?.let { day(it) }.orEmpty()}*", PLEASE_ML).filterNotNull().joinToString("\n"))
        }
        return (body + sender).filter { it.isNotBlank() }.joinToString("\n\n")
    }

    /** Title and text for an event, which people make by hand in WhatsApp, because no other app may do it for them. */
    fun event(policy: Policy): Pair<String, String> = "Insurance renewal ${about(policy)}" to listOf(policy.name, policy.insurer, policy.number, policy.expiry?.let { "Ends on ${day(it)}" }.orEmpty()).filter { it.isNotBlank() }.joinToString("\n")

    /** A web address that puts the reminder into a Google calendar with one tap. It is [before] days ahead of the end. */
    fun calendar(policy: Policy, before: Int = 7): String {
        val end = policy.expiry ?: return ""
        val from = end.plusDays(-before)
        val (title, text) = event(policy)
        return "https://calendar.google.com/calendar/render?action=TEMPLATE&text=${web(title)}&dates=${plain(from)}/${plain(from.plusDays(1))}&details=${web(text)}"
    }

    /** The same as a file that every calendar understands, with an alarm at nine in the morning. */
    fun calendarFile(policy: Policy, id: String, before: Int = 7): String {
        val end = checkNotNull(policy.expiry) { "Only a policy with an end has a reminder" }
        val from = end.plusDays(-before)
        val (title, text) = event(policy)
        fun safe(t: String) = t.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")
        return listOf(
            "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//PrintNest//Renewal//EN", "BEGIN:VEVENT", "UID:$id@printnest", "DTSTAMP:${plain(from)}T000000Z", "DTSTART;VALUE=DATE:${plain(from)}", "DTEND;VALUE=DATE:${plain(from.plusDays(1))}", "SUMMARY:${safe(title)}", "DESCRIPTION:${safe(text)}",
            "BEGIN:VALARM", "ACTION:DISPLAY", "DESCRIPTION:${safe(title)}", "TRIGGER:PT9H", "END:VALARM", "END:VEVENT", "END:VCALENDAR", "",
        ).joinToString("\r\n")
    }

    private fun plain(day: Day): String = day.iso.replace("-", "")
    private fun web(text: String): String = java.net.URLEncoder.encode(text, "UTF-8").replace("+", "%20")
}
