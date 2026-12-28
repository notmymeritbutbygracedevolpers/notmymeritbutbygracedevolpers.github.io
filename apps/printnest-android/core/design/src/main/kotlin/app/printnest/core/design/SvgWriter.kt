package app.printnest.core.design

/** A photo as it goes into an SVG file. */
class SvgPhoto(val aspect: Float, val base64: String, val mime: String = "image/jpeg")

/** Writes a page as an SVG file with real letters and lines, so it can be enlarged as far as anybody likes. */
class SvgWriter(private val photo: (String) -> SvgPhoto?, private val font: (Face) -> String?) {
    private val defs = StringBuilder()
    private var count = 0
    private val faces = LinkedHashSet<Face>()

    fun write(width: Float, height: Float, ops: List<Op>): String {
        val body = StringBuilder()
        ops.forEach { add(it, body) }
        val fonts = faces.mapNotNull { f -> font(f)?.let { "@font-face{font-family:'${f.family}';font-weight:${f.weight};src:url(data:font/ttf;base64,$it) format('truetype');}" } }
        val style = if (fonts.isEmpty()) "" else "<style>${fonts.joinToString("")}</style>"
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" xmlns:xlink=\"http://www.w3.org/1999/xlink\" width=\"${n(width)}mm\" height=\"${n(height)}mm\" viewBox=\"0 0 ${n(width)} ${n(height)}\"><defs>$style$defs</defs>$body</svg>"
    }

    private fun add(op: Op, out: StringBuilder) {
        when (op) {
            is Op.Fill -> out.append("<path d=\"${path(op.shape)}\" fill-rule=\"nonzero\" ${ink("fill", op.ink)}/>")
            is Op.Stroke -> {
                val dash = if (op.dash.isEmpty()) "" else " stroke-dasharray=\"${op.dash.joinToString(" ") { n(it) }}\""
                val ends = if (op.round) " stroke-linecap=\"round\" stroke-linejoin=\"round\"" else ""
                out.append("<path d=\"${path(op.shape)}\" fill=\"none\" ${ink("stroke", op.ink)} stroke-width=\"${n(op.width)}\"$dash$ends/>")
            }
            is Op.Text -> {
                faces += op.face
                val anchor = when (op.anchor) { Side.START -> ""; Side.MIDDLE -> " text-anchor=\"middle\""; Side.END -> " text-anchor=\"end\"" }
                val spacing = if (op.spacing == 0f) "" else " letter-spacing=\"${n(op.spacing * op.size)}\""
                val place = "x=\"${n(op.x)}\" y=\"${n(op.y)}\" font-family=\"'${op.face.family}'\" font-weight=\"${op.face.weight}\" font-size=\"${n(op.size)}\"$anchor$spacing xml:space=\"preserve\""
                if (op.outlineWidth > 0) out.append("<text $place fill=\"none\" ${ink("stroke", Ink.Plain(op.outline))} stroke-width=\"${n(op.outlineWidth * 2)}\" stroke-linejoin=\"round\">${escape(op.text)}</text>")
                out.append("<text $place ${ink("fill", op.ink)}>${escape(op.text)}</text>")
            }
            is Op.Picture -> {
                val p = photo(op.photo) ?: return
                val at = op.place(p.aspect)
                out.append("<g clip-path=\"url(#${clip(op.clip)})\"><image x=\"${n(at.x)}\" y=\"${n(at.y)}\" width=\"${n(at.w)}\" height=\"${n(at.h)}\" preserveAspectRatio=\"none\"${if (op.hue == 0) "" else " filter=\"url(#${hue(op.hue)})\""} xlink:href=\"data:${p.mime};base64,${p.base64}\"/></g>")
            }
            is Op.Group -> {
                val t = op.turn
                val move = if (t == Turn()) "" else " transform=\"matrix(${n(t.a, 5)} ${n(t.b, 5)} ${n(t.c, 5)} ${n(t.d, 5)} ${n(t.e)} ${n(t.f)})\""
                val see = if (op.opacity >= 1f) "" else " opacity=\"${n(op.opacity)}\""
                val cut = op.clip?.let { " clip-path=\"url(#${clip(it)})\"" }.orEmpty()
                out.append("<g$move$see$cut>")
                op.ops.forEach { add(it, out) }
                out.append("</g>")
            }
        }
    }

    private fun hue(degrees: Int): String {
        val id = "h$degrees"
        if ("id=\"$id\"" !in defs) defs.append("<filter id=\"$id\" color-interpolation-filters=\"sRGB\"><feColorMatrix type=\"hueRotate\" values=\"$degrees\"/></filter>")
        return id
    }

    private fun clip(shape: Shape): String {
        val id = "c${++count}"
        defs.append("<clipPath id=\"$id\"><path d=\"${path(shape)}\"/></clipPath>")
        return id
    }

    private fun path(shape: Shape): String = shape.steps.joinToString("") { s ->
        when (s) {
            is Shape.Move -> "M${p(s.p)}"
            is Shape.Line -> "L${p(s.p)}"
            is Shape.Curve -> "C${p(s.a)} ${p(s.b)} ${p(s.p)}"
            Shape.Close -> "Z"
        }
    }

    private fun p(s: Spot) = "${n(s.x)} ${n(s.y)}"

    private fun ink(what: String, ink: Ink): String = when (ink) {
        is Ink.Plain -> color(what, ink.color)
        is Ink.Linear -> {
            val id = "g${++count}"
            defs.append("<linearGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" x1=\"${n(ink.from.x)}\" y1=\"${n(ink.from.y)}\" x2=\"${n(ink.to.x)}\" y2=\"${n(ink.to.y)}\">${stops(ink.stops)}</linearGradient>")
            "$what=\"url(#$id)\""
        }
        is Ink.Radial -> {
            val id = "g${++count}"
            defs.append("<radialGradient id=\"$id\" gradientUnits=\"userSpaceOnUse\" cx=\"${n(ink.center.x)}\" cy=\"${n(ink.center.y)}\" r=\"${n(ink.radius)}\">${stops(ink.stops)}</radialGradient>")
            "$what=\"url(#$id)\""
        }
    }

    private fun stops(list: List<Stop>) = list.joinToString("") { "<stop offset=\"${n(it.at)}\" ${color("stop-color", it.color, "stop-opacity")}/>" }

    private fun color(what: String, c: Int, see: String = "$what-opacity"): String {
        val a = Tint.alpha(c)
        return "$what=\"#%06x\"".format(c and 0xFFFFFF) + if (a < 1f) " $see=\"${n(a)}\"" else ""
    }

    private fun escape(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")

    /** Numbers with a point and no more digits than needed, whatever the language of the phone is. */
    private fun n(v: Float, digits: Int = 3): String {
        var scale = 1L
        repeat(digits) { scale *= 10 }
        val whole = Math.round(v.toDouble() * scale)
        val sign = if (whole < 0) "-" else ""
        val abs = kotlin.math.abs(whole)
        val rest = (abs % scale).toString().padStart(digits, '0').trimEnd('0')
        return sign + abs / scale + if (rest.isEmpty()) "" else ".$rest"
    }
}
