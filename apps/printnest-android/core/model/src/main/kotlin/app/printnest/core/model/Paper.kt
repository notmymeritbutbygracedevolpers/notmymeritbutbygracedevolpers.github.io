package app.printnest.core.model

import kotlin.math.abs
import kotlin.math.roundToInt

/** Points per millimetre: PDF points are 1/72 inch, an inch is 25.4 mm. */
const val POINTS_PER_MM: Float = 72f / 25.4f

enum class PaperKind { SHEET, PHOTO, CARD, ENVELOPE, ROLL, LABEL, CUSTOM }

/**
 * A paper size in its feed orientation (short edge first for sheets).
 *
 * [pwgName] is the self-describing PWG 5101.1 media name that IPP printers use.
 * Roll papers have [heightMm] = 0 because their length follows the content.
 */
data class PaperSize(
    val id: String,
    val label: String,
    val widthMm: Float,
    val heightMm: Float,
    val pwgName: String,
    val kind: PaperKind = PaperKind.SHEET,
) {
    val widthPt: Float get() = widthMm * POINTS_PER_MM
    val heightPt: Float get() = heightMm * POINTS_PER_MM
    val isRoll: Boolean get() = kind == PaperKind.ROLL

    val dimensionsLabel: String
        get() = if (isRoll) "${trim(widthMm)} mm wide" else "${trim(widthMm)} x ${trim(heightMm)} mm"

    /** True when both papers are the same physical size, whatever their names are. */
    fun sameSizeAs(other: PaperSize, toleranceMm: Float = 1.5f): Boolean =
        abs(widthMm - other.widthMm) <= toleranceMm && abs(heightMm - other.heightMm) <= toleranceMm

    private fun trim(value: Float): String {
        val tenths = (value * 10).roundToInt()
        return if (tenths % 10 == 0) (tenths / 10).toString() else "${tenths / 10}.${tenths % 10}"
    }
}

object Papers {
    val A4 = PaperSize("a4", "A4", 210f, 297f, "iso_a4_210x297mm")
    val A3 = PaperSize("a3", "A3", 297f, 420f, "iso_a3_297x420mm")
    val A5 = PaperSize("a5", "A5", 148f, 210f, "iso_a5_148x210mm")
    val A6 = PaperSize("a6", "A6", 105f, 148f, "iso_a6_105x148mm")
    val B5 = PaperSize("b5", "B5", 176f, 250f, "iso_b5_176x250mm")
    val B5_JIS = PaperSize("b5jis", "B5 JIS", 182f, 257f, "jis_b5_182x257mm")
    val B4_JIS = PaperSize("b4jis", "B4 JIS", 257f, 364f, "jis_b4_257x364mm")
    val B6_JIS = PaperSize("b6jis", "B6 JIS", 128f, 182f, "jis_b6_128x182mm")
    val K16 = PaperSize("16k", "16K", 195f, 270f, "om_16k_195x270mm")
    val A3_PLUS = PaperSize("a3plus", "A3+ / Super B", 329f, 483f, "na_super-b_13x19in")
    val LETTER = PaperSize("letter", "Letter", 215.9f, 279.4f, "na_letter_8.5x11in")
    val LEGAL = PaperSize("legal", "Legal", 215.9f, 355.6f, "na_legal_8.5x14in")
    val FOOLSCAP = PaperSize("foolscap", "Foolscap / F4", 210f, 330f, "om_folio_210x330mm")
    val EXECUTIVE = PaperSize("executive", "Executive", 184.15f, 266.7f, "na_executive_7.25x10.5in")
    val PHOTO_4X6 = PaperSize("4x6", "4 x 6 in photo", 101.6f, 152.4f, "na_index-4x6_4x6in", PaperKind.PHOTO)
    val PHOTO_5X7 = PaperSize("5x7", "5 x 7 in photo", 127f, 177.8f, "na_5x7_5x7in", PaperKind.PHOTO)
    val PHOTO_8X10 = PaperSize("8x10", "8 x 10 in photo", 203.2f, 254f, "na_govt-letter_8x10in", PaperKind.PHOTO)
    val PHOTO_L = PaperSize("3.5x5", "3.5 x 5 in photo", 89f, 127f, "oe_photo-l_3.5x5in", PaperKind.PHOTO)
    val PHOTO_5X8 = PaperSize("5x8", "5 x 8 in photo", 127f, 203.2f, "na_index-5x8_5x8in", PaperKind.PHOTO)
    val PHOTO_WIDE = PaperSize("wide", "4 x 7 in wide photo", 101.6f, 180.6f, "custom_wide-photo_101.6x180.6mm", PaperKind.PHOTO)
    val POSTCARD = PaperSize("postcard", "Postcard", 100f, 148f, "jpn_hagaki_100x148mm", PaperKind.CARD)
    val ENV_DL = PaperSize("dl", "DL envelope", 110f, 220f, "iso_dl_110x220mm", PaperKind.ENVELOPE)
    val ENV_10 = PaperSize("env10", "No. 10 envelope", 104.8f, 241.3f, "na_number-10_4.125x9.5in", PaperKind.ENVELOPE)
    val ENV_C5 = PaperSize("c5", "C5 envelope", 162f, 229f, "iso_c5_162x229mm", PaperKind.ENVELOPE)
    val ENV_C6 = PaperSize("c6", "C6 envelope", 114f, 162f, "iso_c6_114x162mm", PaperKind.ENVELOPE)
    val ROLL_58 = PaperSize("roll58", "58 mm receipt", 58f, 0f, "om_roll-58mm_58x0mm", PaperKind.ROLL)
    val ROLL_80 = PaperSize("roll80", "80 mm receipt", 80f, 0f, "om_roll-80mm_80x0mm", PaperKind.ROLL)
    val LABEL_4X6 = PaperSize("label4x6", "100 x 150 mm label", 100f, 150f, "om_label_100x150mm", PaperKind.LABEL)
    val LABEL_50X25 = PaperSize("label50x25", "50 x 25 mm label", 50f, 25f, "om_label_50x25mm", PaperKind.LABEL)

    val sheets: List<PaperSize> = listOf(
        A4, LETTER, LEGAL, A5, A6, A3, B5, B5_JIS, FOOLSCAP, EXECUTIVE,
        PHOTO_4X6, PHOTO_5X7, PHOTO_8X10, PHOTO_L, PHOTO_5X8, PHOTO_WIDE, POSTCARD, ENV_DL, ENV_10, ENV_C5, ENV_C6,
        A3_PLUS, B4_JIS, B6_JIS, K16,
    )
    val rolls: List<PaperSize> = listOf(ROLL_58, ROLL_80)
    val labels: List<PaperSize> = listOf(LABEL_4X6, LABEL_50X25)
    val all: List<PaperSize> = sheets + rolls + labels

    private val letterRegions = setOf("US", "CA", "MX", "PH", "CL", "CO", "VE", "PR", "GT", "CR", "PA", "DO", "SV", "NI")

    /** A4 everywhere except the regions that use US Letter. */
    fun defaultFor(countryCode: String): PaperSize = if (countryCode.uppercase() in letterRegions) LETTER else A4

    fun byId(id: String): PaperSize? = all.firstOrNull { it.id == id } ?: customFromId(id)

    fun custom(widthMm: Float, heightMm: Float): PaperSize {
        val w = widthMm.coerceIn(CUSTOM_MIN_MM, CUSTOM_MAX_MM)
        val h = heightMm.coerceIn(CUSTOM_MIN_MM, CUSTOM_MAX_MM)
        val name = "${fmt(w)}x${fmt(h)}mm"
        return PaperSize("custom_$name", "Custom", w, h, "custom_printnest-${name.lowercase()}_$name", PaperKind.CUSTOM)
    }

    /** Parses names such as `iso_a4_210x297mm` or `na_letter_8.5x11in`. Returns null for anything else. */
    fun fromPwgName(name: String): PaperSize? {
        val known = all.firstOrNull { it.pwgName == name }
        if (known != null) return known
        val dims = name.substringAfterLast('_', "")
        val unit = when {
            dims.endsWith("mm") -> 1f
            dims.endsWith("in") -> 25.4f
            else -> return null
        }
        val parts = dims.dropLast(2).split('x')
        if (parts.size != 2) return null
        val w = parts[0].toFloatOrNull() ?: return null
        val h = parts[1].toFloatOrNull() ?: return null
        if (w <= 0f || h <= 0f) return null
        val candidate = PaperSize(name, prettyName(name), w * unit, h * unit, name)
        val match = sheets.firstOrNull { it.sameSizeAs(candidate, 0.6f) }
        return match?.copy(pwgName = name) ?: candidate.copy(kind = PaperKind.SHEET)
    }

    private fun prettyName(name: String): String {
        val middle = name.substringAfter('_').substringBeforeLast('_')
        return middle.replace('-', ' ').replace('_', ' ').split(' ').joinToString(" ") { word ->
            word.replaceFirstChar { it.uppercase() }
        }
    }

    private fun customFromId(id: String): PaperSize? {
        if (!id.startsWith("custom_")) return null
        val parts = id.removePrefix("custom_").removeSuffix("mm").split('x')
        val w = parts.getOrNull(0)?.toFloatOrNull() ?: return null
        val h = parts.getOrNull(1)?.toFloatOrNull() ?: return null
        return custom(w, h)
    }

    private fun fmt(value: Float): String =
        if (value == value.toInt().toFloat()) value.toInt().toString() else ((value * 10).roundToInt() / 10f).toString()

    const val CUSTOM_MIN_MM = 20f
    const val CUSTOM_MAX_MM = 1200f
}
