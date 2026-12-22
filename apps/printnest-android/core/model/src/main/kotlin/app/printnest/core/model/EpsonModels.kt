package app.printnest.core.model

/** Paper types that Epson inkjets know. [keyword] is the standard name, [code] the number in the print data. */
enum class EpsonPaperType(val keyword: String, val code: Int) {
    PLAIN("stationery", 0x00),
    MATTE("photographic-matte", 0x05),
    ULTRA_GLOSSY("photographic-high-gloss", 0x26),
    PREMIUM_GLOSSY("photographic-glossy", 0x0B),
    SEMI_GLOSSY("photographic-semi-gloss", 0x0C),
    GLOSSY("photographic", 0x34),
    ENVELOPE("envelope", 0x25);

    companion object {
        /** Photo sizes are nearly always photo paper. Everything else is plain until the user says otherwise. */
        fun automatic(paper: PaperSize): EpsonPaperType = when (paper.kind) {
            PaperKind.PHOTO -> PREMIUM_GLOSSY
            PaperKind.ENVELOPE -> ENVELOPE
            else -> PLAIN
        }

        fun of(keyword: String?, paper: PaperSize): EpsonPaperType = entries.firstOrNull { it.keyword == keyword } ?: automatic(paper)
    }
}

/** One Epson inkjet: the paper it takes and what it can do with it. */
class EpsonModel internal constructor(val name: String, val papers: List<PaperSize>, val borderless: List<PaperSize>, private val typeBits: Int, val blackOnly: Boolean) {
    val paperTypes: List<EpsonPaperType> = EpsonPaperType.entries.filter { typeBits shr (it.ordinal * 2) and 3 != 0 }

    val qualities: List<Quality> = listOfNotNull(
        Quality.DRAFT.takeIf { typeBits and DRAFT_BIT != 0 }, Quality.NORMAL, Quality.HIGH.takeIf { paperTypes.any { t -> hasBest(t) } },
    )

    private fun hasBest(type: EpsonPaperType) = typeBits shr (type.ordinal * 2 + 1) and 1 != 0

    /** The nearest quality that the printer offers for this paper type. */
    fun quality(type: EpsonPaperType, wanted: Quality): Quality = when (wanted) {
        Quality.HIGH -> if (hasBest(type)) Quality.HIGH else Quality.NORMAL
        Quality.DRAFT -> if (type == EpsonPaperType.PLAIN && Quality.DRAFT in qualities) Quality.DRAFT else Quality.NORMAL
        Quality.NORMAL -> Quality.NORMAL
    }

    private companion object {
        const val DRAFT_BIT = 1 shl 14
    }
}

/**
 * The Epson inkjets that take ESC/P-R data, which covers 586 models. The file lists for each one which
 * paper sizes, edge-to-edge sizes and paper types it accepts, as bit sets in the order of [SIZES].
 */
object EpsonModels {
    private val SIZES: List<PaperSize> = listOf(
        Papers.A4, Papers.LETTER, Papers.LEGAL, Papers.A5, Papers.A6, Papers.B5_JIS, Papers.B6_JIS, Papers.PHOTO_4X6, Papers.PHOTO_5X7, Papers.PHOTO_L, Papers.PHOTO_8X10,
        Papers.PHOTO_5X8, Papers.PHOTO_WIDE, Papers.POSTCARD, Papers.ENV_DL, Papers.ENV_10, Papers.ENV_C6, Papers.K16, Papers.EXECUTIVE, Papers.A3, Papers.A3_PLUS, Papers.B4_JIS,
    )

    private val models: Map<String, EpsonModel> by lazy {
        val stream = checkNotNull(EpsonModels::class.java.getResourceAsStream("epson-models.txt")) { "The list of Epson printers is missing" }
        stream.bufferedReader().useLines { lines -> lines.mapNotNull(::parse).associateBy { key(it.name) } }
    }

    /** Used for a printer that says it takes ESC/P-R but is newer than the list. */
    val general: EpsonModel = EpsonModel("Epson inkjet", SIZES.filter { it.kind != PaperKind.CARD && it.widthMm <= A4_WIDTH_MM && it != Papers.EXECUTIVE }, emptyList(), GENERAL_TYPES, blackOnly = false)

    val count: Int get() = models.size

    /** Finds a printer by the name it reports, for example `EPSON L3150 Series`. */
    fun find(name: String): EpsonModel? = models[key(name)]

    private fun key(name: String): String = name.uppercase().replace("SEIKO", "").replace("EPSON", "").removeSuffix("SERIES").replace("_", " ").trim().removeSuffix("SERIES").trim()

    private fun parse(line: String): EpsonModel? {
        val parts = line.split(';')
        if (parts.size != FIELDS) return null
        val (sizes, edge, types) = parts.subList(1, FIELDS - 1).map { it.toInt(HEX) }
        return EpsonModel(parts[0], pick(sizes), pick(edge), types, parts.last() == "1")
    }

    private fun pick(bits: Int): List<PaperSize> = SIZES.filterIndexed { i, _ -> bits shr i and 1 != 0 }

    private const val FIELDS = 5
    private const val HEX = 16
    private const val A4_WIDTH_MM = 216f

    /** Plain, premium glossy and matte paper and envelopes, each with normal and best quality. */
    private const val GENERAL_TYPES = 0b11_0000_1100_1111
}
