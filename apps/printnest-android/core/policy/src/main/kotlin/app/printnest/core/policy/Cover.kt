package app.printnest.core.policy

/** The parts of a policy cover, in the order in which they are filled in. */
enum class CoverField(val key: String, val label: String, val lines: Int = 1) {
    AMOUNT("amount", "Amount"),
    VEHICLE("vehicleNo", "Vehicle number"),
    EXPIRY("expiryDate", "Expiry date", 2),
    TO("toText", "To"),
    NAME("name", "Customer name"),
    ADDRESS1("address1", "Address 1"),
    ADDRESS2("address2", "Address 2"),
    ADDRESS3("address3", "Address 3"),
    REGION("statePin", "State and PIN"),
    MOBILE("mobile", "Mobile"),
    AGENT_TITLE("agentTitle", "Seal, top lines", 2),
    AGENT_DETAILS("agentDetails", "Seal, name and phone", 2),
}

enum class CoverAlign { LEFT, CENTER, RIGHT }

/**
 * Where and how a part stands on the cover. [left] and [top] are percent of the page and mark the point that the text
 * hangs on: its middle, its left end or its right end. The text turns around this point. [size] is in the dots of the
 * page, which has 794 x 1123 of them, so that one dot is 1/96 inch on paper.
 */
data class CoverStyle(
    val left: Float, val top: Float, val size: Float, val bold: Boolean = false, val angle: Float = 0f, val color: Int = GREEN,
    val border: Boolean = false, val align: CoverAlign = CoverAlign.CENTER, val lineHeight: Float = 1.4f,
) {
    companion object {
        const val GREEN = 0xFF006666.toInt()
        const val PLUM = 0xFF330033.toInt()
        const val BLUE = 0xFF0000FF.toInt()
    }
}

/** A free text that the user has added to a cover. */
data class CoverNote(val id: String, val text: String, val style: CoverStyle)

/** The stamp of the agent. It is typed once and then stands on every cover. */
data class AgentSeal(val id: String, val title: String, val details: String)

data class Cover(
    val texts: Map<CoverField, String>, val styles: Map<CoverField, CoverStyle> = STYLES, val notes: List<CoverNote> = emptyList(),
) {
    fun text(field: CoverField): String = texts[field].orEmpty()
    fun style(field: CoverField): CoverStyle = styles[field] ?: STYLES.getValue(field)
    fun with(field: CoverField, text: String): Cover = copy(texts = texts + (field to text))
    fun with(field: CoverField, style: CoverStyle): Cover = copy(styles = styles + (field to style))
    fun with(seal: AgentSeal?): Cover = with(CoverField.AGENT_TITLE, seal?.title.orEmpty()).with(CoverField.AGENT_DETAILS, seal?.details.orEmpty())

    /** True as long as nobody could call the customer: no phone number yet, or one with stars. */
    val phoneMissing: Boolean get() = text(CoverField.MOBILE).count { it.isDigit() } < 10

    /** Everything that is to be drawn. */
    val parts: List<Pair<String, CoverStyle>> get() = CoverField.entries.map { text(it) to style(it) } + notes.map { it.text to it.style }

    /** A name for the file, the same as the web version uses. */
    val fileName: String get() = "PolicyCover_" + text(CoverField.VEHICLE).trim().ifEmpty { "Document" }.replace(Regex("\\s+"), "_").replace(Regex("[\\\\/:*?\"<>|]"), "-")

    companion object {
        const val WIDTH = 794
        const val HEIGHT = 1123
        const val LETTER_SPACING = -0.02f
        const val BORDER = 3f
        const val BORDER_PAD_X = 28f
        const val BORDER_PAD_Y = 12f
        const val BORDER_RADIUS = 16f

        /** The word PIN with the two Greek letters of the original, which look the same and keep its spacing. */
        const val PIN = "P\u0399\u039D"

        private fun line(left: Float, color: Int = CoverStyle.GREEN) = CoverStyle(left, 64f, 16f, angle = 90f, color = color, align = CoverAlign.LEFT, lineHeight = 1.12f)

        /** The places of the original cover. They fit the printed envelope, so they are not changed. */
        val STYLES: Map<CoverField, CoverStyle> = mapOf(
            CoverField.AMOUNT to CoverStyle(70.38f, 6.38f, 23f, angle = 45f),
            CoverField.VEHICLE to CoverStyle(68.40f, 39.78f, 22f, angle = 90f),
            CoverField.EXPIRY to CoverStyle(73.06f, 66.45f, 20f, angle = 90f, lineHeight = 1.3f),
            CoverField.TO to CoverStyle(44.94f, 62.63f, 20f, angle = 90f),
            CoverField.NAME to line(41.76f),
            CoverField.ADDRESS1 to line(39.36f),
            CoverField.ADDRESS2 to line(36.96f),
            CoverField.ADDRESS3 to line(34.56f),
            CoverField.REGION to line(32.16f),
            CoverField.MOBILE to line(29.76f, CoverStyle.PLUM),
            CoverField.AGENT_TITLE to CoverStyle(67.21f, 8.74f, 14f, bold = true, angle = 45f, color = CoverStyle.BLUE),
            CoverField.AGENT_DETAILS to CoverStyle(63.35f, 11.09f, 14f, bold = true, angle = 45f, color = CoverStyle.BLUE),
        )
        val EMPTY = Cover(mapOf(CoverField.TO to "To"))
    }
}

/** How the amount is written on the cover. */
enum class AmountStyle(val sample: String) { POINT("\u20B9 1,340./-"), SLASH("\u20B9 1,340/-"), PLAIN("\u20B9 1,340");

    fun write(amount: String): String = if (amount.isBlank()) "" else "\u20B9 $amount" + when (this) { POINT -> "./-"; SLASH -> "/-"; PLAIN -> "" }
}

object CoverFiller {
    /** Puts what a policy says on [cover]. What the policy does not tell stays empty instead of showing the last customer. */
    fun fill(cover: Cover, policy: Policy, amount: AmountStyle = AmountStyle.POINT): Cover {
        val lines = AddressPieces.lines(policy.address)
        val texts = mapOf(
            CoverField.AMOUNT to amount.write(policy.amount),
            CoverField.VEHICLE to policy.vehicle.ifEmpty { if (policy.kind == PolicyKind.HEALTH) "Mediclaim" else "" },
            CoverField.EXPIRY to policy.expiry?.let { "Expiry Date\n$it" }.orEmpty(),
            CoverField.TO to cover.text(CoverField.TO).ifEmpty { "To" },
            CoverField.NAME to policy.name.let { if (it.isEmpty()) "" else "$it," },
            CoverField.ADDRESS1 to lines[0], CoverField.ADDRESS2 to lines[1], CoverField.ADDRESS3 to lines[2],
            CoverField.REGION to region(policy.state, policy.pin),
            CoverField.MOBILE to mobile(policy.mobile),
        )
        return cover.copy(texts = cover.texts + texts)
    }

    /** The phone number that was picked for the same customer before, when [policy] shows only a part of it or nothing at all. */
    fun remembered(cover: Cover, policy: Policy, earlier: List<Cover>): Cover {
        if (!cover.phoneMissing) return cover
        fun same(old: Cover, field: CoverField) = old.text(field).isNotBlank() && old.text(field) == cover.text(field)
        val known = earlier.firstOrNull { old ->
            // Two people can share a name. The digits that are left, or the house or the vehicle, tell them apart.
            !old.phoneMissing && same(old, CoverField.NAME) && old.text(CoverField.MOBILE).filter { it.isDigit() }.endsWith(policy.mobileEnd) &&
                (policy.mobileEnd.length >= 2 || same(old, CoverField.ADDRESS1) || policy.vehicle.isNotEmpty() && same(old, CoverField.VEHICLE))
        } ?: return cover
        return cover.with(CoverField.MOBILE, known.text(CoverField.MOBILE))
    }

    /** The policy with what somebody has put right on its [cover], because that is newer than what was read. */
    fun corrected(policy: Policy, cover: Cover?): Policy {
        if (cover == null) return policy
        val phone = cover.text(CoverField.MOBILE).filter { it.isDigit() }.let { if (it.length > 10) it.takeLast(10) else it }
        return policy.copy(
            name = cover.text(CoverField.NAME).trim().trimEnd(',', '.').ifEmpty { policy.name }, mobile = if (phone.length == 10) phone else policy.mobile,
            amount = Amounts.first(cover.text(CoverField.AMOUNT))?.let { Amounts.commas(it) } ?: policy.amount, expiry = Dates.all(cover.text(CoverField.EXPIRY)).firstOrNull()?.second ?: policy.expiry,
            vehicle = if (policy.vehicle.isEmpty()) policy.vehicle else cover.text(CoverField.VEHICLE).trim().ifEmpty { policy.vehicle },
        )
    }

    fun region(state: String, pin: String): String = if (state.isEmpty() && pin.isEmpty()) "" else "${state.ifEmpty { "KERALA" }}.${Cover.PIN}. $pin."

    /** MOB: 99999 00010. Stars stay where the insurer has hidden digits. */
    fun mobile(number: String): String {
        val ten = number.filter { it.isDigit() || it == '*' }.takeLast(10)
        return if (ten.isEmpty()) "" else "MOB: " + if (ten.length == 10) ten.take(5) + " " + ten.drop(5) else ten
    }
}
