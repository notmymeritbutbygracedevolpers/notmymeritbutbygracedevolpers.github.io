package app.printnest.convert.office

import org.w3c.dom.Element

internal data class RunProps(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strike: Boolean? = null,
    val caps: Boolean? = null,
    val smallCaps: Boolean? = null,
    val colour: String? = null,
    val background: String? = null,
    val sizePt: Double? = null,
    val font: String? = null,
    val vertical: String? = null,
    val hidden: Boolean = false,
) {
    fun overlay(top: RunProps): RunProps = RunProps(
        top.bold ?: bold, top.italic ?: italic, top.underline ?: underline, top.strike ?: strike, top.caps ?: caps, top.smallCaps ?: smallCaps,
        top.colour ?: colour, top.background ?: background, top.sizePt ?: sizePt, top.font ?: font, top.vertical ?: vertical, top.hidden || hidden,
    )

    fun css(): String = buildString {
        bold?.let { append(if (it) "font-weight:bold;" else "font-weight:normal;") }
        italic?.let { append(if (it) "font-style:italic;" else "font-style:normal;") }
        val lines = listOfNotNull("underline".takeIf { underline == true }, "line-through".takeIf { strike == true })
        if (lines.isNotEmpty()) append("text-decoration:${lines.joinToString(" ")};")
        if (caps == true) append("text-transform:uppercase;")
        if (smallCaps == true) append("font-variant:small-caps;")
        colour?.let { append("color:$it;") }
        background?.let { append("background:$it;") }
        sizePt?.let { append("font-size:${fmt(it)}pt;") }
        font?.let { append("font-family:${fontStack(it)};") }
        when (vertical) {
            "superscript" -> append("vertical-align:super;font-size:70%;")
            "subscript" -> append("vertical-align:sub;font-size:70%;")
        }
    }

    companion object {
        private val HIGHLIGHTS = mapOf(
            "yellow" to "#ffff00", "green" to "#00ff00", "cyan" to "#00ffff", "magenta" to "#ff00ff", "blue" to "#0000ff",
            "red" to "#ff0000", "darkBlue" to "#000080", "darkCyan" to "#008080", "darkGreen" to "#008000", "darkMagenta" to "#800080",
            "darkRed" to "#800000", "darkYellow" to "#808000", "darkGray" to "#808080", "lightGray" to "#c0c0c0", "black" to "#000000",
        )

        fun read(rPr: Element?): RunProps {
            if (rPr == null) return RunProps()
            fun toggle(name: String): Boolean? = rPr.child(name)?.let { it.attr("val") !in setOf("0", "false", "off", "none") }
            return RunProps(
                bold = toggle("b"), italic = toggle("i"), underline = toggle("u"), strike = toggle("strike") ?: toggle("dstrike"),
                caps = toggle("caps"), smallCaps = toggle("smallCaps"),
                colour = hexColour(rPr.child("color")?.attr("val")),
                background = rPr.child("highlight")?.attr("val")?.let { HIGHLIGHTS[it] } ?: hexColour(rPr.child("shd")?.attr("fill")),
                sizePt = rPr.child("sz")?.attr("val")?.toDoubleOrNull()?.div(2),
                font = rPr.child("rFonts")?.let { it.attr("ascii") ?: it.attr("hAnsi") },
                vertical = rPr.child("vertAlign")?.attr("val"),
                hidden = toggle("vanish") == true,
            )
        }
    }
}

internal data class ParagraphProps(
    val align: String? = null,
    val beforeTwips: Int? = null,
    val afterTwips: Int? = null,
    val line: Double? = null,
    val leftTwips: Int? = null,
    val firstLineTwips: Int? = null,
    val hangingTwips: Int? = null,
    val pageBreakBefore: Boolean = false,
    val shade: String? = null,
    val bottomBorder: Boolean = false,
    val rightToLeft: Boolean = false,
) {
    fun overlay(top: ParagraphProps): ParagraphProps = ParagraphProps(
        top.align ?: align, top.beforeTwips ?: beforeTwips, top.afterTwips ?: afterTwips, top.line ?: line, top.leftTwips ?: leftTwips,
        top.firstLineTwips ?: firstLineTwips, top.hangingTwips ?: hangingTwips, top.pageBreakBefore || pageBreakBefore, top.shade ?: shade,
        top.bottomBorder || bottomBorder, top.rightToLeft || rightToLeft,
    )

    fun css(): String = buildString {
        when (align) {
            "center" -> append("text-align:center;")
            "right", "end" -> append("text-align:right;")
            "both", "distribute" -> append("text-align:justify;")
        }
        beforeTwips?.let { append("margin-top:${fmt(it / 20.0)}pt;") }
        afterTwips?.let { append("margin-bottom:${fmt(it / 20.0)}pt;") }
        line?.let { append("line-height:${fmt(it * 1.17)};") }
        shade?.let { append("background:$it;") }
        if (bottomBorder) append("border-bottom:.75pt solid #000;")
        if (rightToLeft) append("direction:rtl;")
    }

    companion object {
        fun read(pPr: Element?): ParagraphProps {
            if (pPr == null) return ParagraphProps()
            val spacing = pPr.child("spacing")
            val ind = pPr.child("ind")
            val hanging = ind?.intAttr("hanging")
            val autoLine = spacing?.attr("lineRule").let { it == null || it == "auto" }
            return ParagraphProps(
                align = pPr.child("jc")?.attr("val"),
                beforeTwips = spacing?.intAttr("before"),
                afterTwips = spacing?.intAttr("after"),
                line = spacing?.intAttr("line")?.takeIf { autoLine }?.div(240.0),
                leftTwips = ind?.intAttr("left") ?: ind?.intAttr("start"),
                firstLineTwips = ind?.intAttr("firstLine") ?: hanging?.let { -it },
                hangingTwips = hanging,
                pageBreakBefore = pPr.child("pageBreakBefore")?.let { it.attr("val") !in setOf("0", "false") } ?: false,
                shade = hexColour(pPr.child("shd")?.attr("fill")),
                bottomBorder = pPr.path("pBdr", "bottom")?.attr("val").let { it != null && it != "nil" && it != "none" },
                rightToLeft = pPr.child("bidi") != null,
            )
        }
    }
}

internal class ResolvedStyle(val paragraph: ParagraphProps, val run: RunProps, val numPr: Element?, val headingLevel: Int?)

internal class DocxStyles(root: Element?) {
    private val byId: Map<String, Element> = root?.children("style").orEmpty().associateBy { it.attr("styleId").orEmpty() }
    private val defaultParagraph = root?.children("style")?.firstOrNull { it.attr("type") == "paragraph" && it.attr("default") == "1" }?.attr("styleId")
    private val docDefaults = ParagraphProps.read(root?.child("docDefaults")?.path("pPrDefault", "pPr"))
    val defaults: RunProps = RunProps.read(root?.child("docDefaults")?.path("rPrDefault", "rPr"))
    private val cache = HashMap<String, ResolvedStyle>()

    fun paragraph(id: String?): ResolvedStyle {
        val key = id?.takeIf { it in byId } ?: defaultParagraph ?: return ResolvedStyle(docDefaults, RunProps(), null, null)
        return cache.getOrPut(key) {
            val chain = chain(key)
            val name = byId[key]?.child("name")?.attr("val")?.lowercase().orEmpty()
            ResolvedStyle(
                chain.fold(docDefaults) { acc, s -> acc.overlay(ParagraphProps.read(s.child("pPr"))) },
                chain.fold(RunProps()) { acc, s -> acc.overlay(RunProps.read(s.child("rPr"))) },
                chain.lastOrNull { it.path("pPr", "numPr") != null }?.path("pPr", "numPr"),
                Regex("heading (\\d)").matchEntire(name)?.groupValues?.get(1)?.toInt(),
            )
        }
    }

    fun character(id: String?): RunProps =
        if (id == null || id !in byId) RunProps() else chain(id).fold(RunProps()) { acc, s -> acc.overlay(RunProps.read(s.child("rPr"))) }

    /** Base style first. A visited set stops styles that point at each other. */
    private fun chain(id: String): List<Element> {
        val out = ArrayList<Element>()
        val seen = HashSet<String>()
        var at: String? = id
        while (at != null && seen.add(at)) {
            val style = byId[at] ?: break
            out += style
            at = style.child("basedOn")?.attr("val")
        }
        return out.reversed()
    }
}

internal data class ListLabel(val label: String, val leftTwips: Int, val hangingTwips: Int)

internal class DocxNumbering(root: Element?) {
    private val abstracts = root?.children("abstractNum").orEmpty().associateBy { it.attr("abstractNumId").orEmpty() }
    private val nums = root?.children("num").orEmpty().associateBy { it.attr("numId").orEmpty() }
    private val counters = HashMap<String, IntArray>()

    fun next(numPr: Element?): ListLabel? {
        val numId = numPr?.child("numId")?.attr("val") ?: return null
        val level = (numPr.child("ilvl")?.intAttr("val") ?: 0).coerceIn(0, LEVELS - 1)
        val num = nums[numId] ?: return null
        val abstractId = num.child("abstractNumId")?.attr("val") ?: return null
        val levels = abstracts[abstractId]?.children("lvl").orEmpty().associateBy { it.intAttr("ilvl") ?: 0 }
        val current = levels[level] ?: return null
        // Lists that share an abstract definition continue counting, unless the list restarts itself.
        val restarts = num.children("lvlOverride").any { it.child("startOverride") != null }
        val counter = counters.getOrPut(if (restarts) "num$numId" else "abs$abstractId") { IntArray(LEVELS) { UNSET } }
        counter[level] = if (counter[level] == UNSET) current.child("start")?.intAttr("val") ?: 1 else counter[level] + 1
        for (deeper in level + 1 until LEVELS) counter[deeper] = UNSET
        val ind = current.path("pPr", "ind")
        val left = ind?.intAttr("left") ?: ind?.intAttr("start") ?: (720 * (level + 1))
        return ListLabel(label(current, levels, counter), left, ind?.intAttr("hanging") ?: 360)
    }

    private fun label(current: Element, levels: Map<Int, Element>, counter: IntArray): String {
        val format = current.child("numFmt")?.attr("val")
        val text = current.child("lvlText")?.attr("val").orEmpty()
        if (format == "bullet") return bullet(text)
        if (format == "none") return ""
        return Regex("%(\\d)").replace(text) { m ->
            val index = m.groupValues[1].toInt() - 1
            val value = counter.getOrElse(index) { 1 }.let { if (it == UNSET) 1 else it }
            number(value, levels[index]?.child("numFmt")?.attr("val"))
        }
    }

    private fun bullet(text: String): String {
        val c = text.firstOrNull() ?: return "\u2022"
        return when {
            c == 'o' -> "\u25E6"
            c.code and 0xFF == 0xA7 && c.code >= 0xF000 -> "\u25AA"
            c.code and 0xFF == 0xFC && c.code >= 0xF000 -> "\u2713"
            c.code and 0xFF == 0xD8 && c.code >= 0xF000 -> "\u27A2"
            c.code in 0xE000..0xF8FF -> "\u2022"
            else -> text
        }
    }

    companion object {
        private const val LEVELS = 9
        private const val UNSET = Int.MIN_VALUE

        fun number(value: Int, format: String?): String = when (format) {
            "lowerLetter" -> letters(value)
            "upperLetter" -> letters(value).uppercase()
            "lowerRoman" -> roman(value).lowercase()
            "upperRoman" -> roman(value)
            "decimalZero" -> value.toString().padStart(2, '0')
            else -> value.toString()
        }

        private fun letters(value: Int): String =
            if (value < 1) "" else ('a' + (value - 1) % 26).toString().repeat((value - 1) / 26 + 1)

        private fun roman(value: Int): String {
            if (value !in 1..3999) return value.toString()
            val steps = listOf(1000 to "M", 900 to "CM", 500 to "D", 400 to "CD", 100 to "C", 90 to "XC", 50 to "L", 40 to "XL", 10 to "X", 9 to "IX", 5 to "V", 4 to "IV", 1 to "I")
            var left = value
            return buildString { for ((n, s) in steps) while (left >= n) { append(s); left -= n } }
        }
    }
}
