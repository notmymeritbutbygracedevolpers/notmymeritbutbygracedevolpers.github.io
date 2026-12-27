package app.printnest.core.policy

/** One post office of the directory. */
data class PinPlace(val name: String, val district: String, val pin: String)

/** The post offices of Kerala with their PIN codes. */
class PinDirectory(val places: List<PinPlace>) {
    private val byPin = places.groupBy { it.pin }

    fun district(pin: String): String? = byPin[pin]?.groupingBy { it.district }?.eachCount()?.maxByOrNull { it.value }?.key

    /** Places whose name, district or PIN contains [text]. Names that start with it come first. */
    fun search(text: String): List<PinPlace> {
        val term = text.trim().uppercase()
        if (term.isEmpty()) return places
        return places.filter { term in it.name || term in it.district || term in it.pin }.sortedBy { p -> if (p.name.startsWith(term) || p.pin.startsWith(term)) 0 else if (term in p.name) 1 else 2 }
    }

    companion object {
        /** Each line holds a district and its places: `IDUKKI|ADIMALI,685561;...` */
        fun parse(text: String): PinDirectory = PinDirectory(
            text.lineSequence().filter { '|' in it }.flatMap { line ->
                val district = line.substringBefore('|')
                line.substringAfter('|').split(';').filter { ',' in it }.map { PinPlace(it.substringBeforeLast(','), district, it.substringAfterLast(',')) }
            }.toList(),
        )

        val kerala: PinDirectory by lazy {
            val stream = checkNotNull(PinDirectory::class.java.getResourceAsStream("/app/printnest/pins.txt")) { "The list of post offices is missing" }
            parse(stream.use { String(it.readBytes(), Charsets.UTF_8) })
        }
    }
}

object States {
    /** The letters that number plates start with. */
    val PLATES = ("AN AP AR AS BR CG CH DD DL DN GA GJ HP HR JH JK KA KL LA LD MH ML MN MP MZ NL OD OR PB PY RJ SK TG TN TR TS UK UP WB").split(' ').toSet()

    private val NAMES = listOf(
        "ANDHRA PRADESH", "ARUNACHAL PRADESH", "ASSAM", "BIHAR", "CHHATTISGARH", "DELHI", "GOA", "GUJARAT", "HARYANA", "HIMACHAL PRADESH", "JHARKHAND", "KARNATAKA", "KERALA", "MADHYA PRADESH", "MAHARASHTRA", "MANIPUR", "MEGHALAYA",
        "MIZORAM", "NAGALAND", "ODISHA", "PUDUCHERRY", "PUNJAB", "RAJASTHAN", "SIKKIM", "TAMIL NADU", "TELANGANA", "TRIPURA", "UTTARAKHAND", "UTTAR PRADESH", "WEST BENGAL",
    )

    fun named(text: String): String? = NAMES.firstOrNull { it in text.uppercase() }

    fun ofPin(pin: String): String? = when (pin.take(2).toIntOrNull()) {
        11 -> "DELHI"
        12, 13 -> "HARYANA"
        in 14..15 -> "PUNJAB"
        17 -> "HIMACHAL PRADESH"
        in 20..23, in 25..28 -> "UTTAR PRADESH"
        24 -> "UTTARAKHAND"
        in 30..34 -> "RAJASTHAN"
        in 36..39 -> "GUJARAT"
        in 40..44 -> "MAHARASHTRA"
        in 45..48 -> "MADHYA PRADESH"
        49 -> "CHHATTISGARH"
        50 -> "TELANGANA"
        in 51..53 -> "ANDHRA PRADESH"
        in 56..59 -> "KARNATAKA"
        in 60..66 -> "TAMIL NADU"
        in 67..69 -> "KERALA"
        in 70..74 -> "WEST BENGAL"
        in 75..77 -> "ODISHA"
        78 -> "ASSAM"
        in 80..82, in 84..85 -> "BIHAR"
        83 -> "JHARKHAND"
        else -> null
    }
}
