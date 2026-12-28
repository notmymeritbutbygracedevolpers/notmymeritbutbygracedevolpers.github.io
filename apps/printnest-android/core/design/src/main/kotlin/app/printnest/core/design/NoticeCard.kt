package app.printnest.core.design

/** What a notice says with its large picture: a [title], a few [lines] below it, and a [tag] that stands out, such as a date. */
data class NoticeText(val title: String, val lines: List<String> = emptyList(), val tag: String = "")

/** The large picture of a notice: one of the guides on a coloured ground, with words beside it. The field is twice as wide as it is high. */
class NoticeCard(private val width: (String, Face) -> Float) {
    fun draw(guide: Guide, text: NoticeText, tint: Int, moment: Float = 0.97f): List<Op> {
        val out = ArrayList<Op>()
        val deep = Tint.mix(tint, Tint.of(0x0B1326), 0.62f)
        out += Op.Fill(Shape.box(Box(0f, 0f, WIDTH, HEIGHT)), Ink.Linear(Spot(0f, 0f), Spot(WIDTH, HEIGHT), listOf(Stop(0f, deep), Stop(1f, tint))))
        // The dots of a printed picture, which are the mark of the app. They grow towards the corner.
        for (r in 0 until ROWS) for (c in 0 until COLUMNS) {
            val near = (c.toFloat() / COLUMNS + r.toFloat() / ROWS - 0.72f) / 1.28f
            if (near > 0.03f) out += Op.Fill(Shape.circle(18f + c * STEP + if (r % 2 == 0) 0f else STEP / 2, 14f + r * STEP * 0.86f, near * 8.4f), Ink.Plain(Tint.fade(Tint.lighter(tint, 0.3f), 0.42f)))
        }
        val room = Box(22f, 46f, 288f, 228f)
        out += Op.Fill(Shape.box(Box(room.x + 3f, room.y + 7f, room.w, room.h), 26f), Ink.Plain(0x40000000))
        out += Op.Fill(Shape.box(room, 26f), Ink.Linear(Spot(0f, room.y), Spot(0f, room.bottom), listOf(Stop(0f, Tint.WHITE), Stop(1f, Tint.of(0xE6EFF7)))))
        val scale = 268f / Guide.WIDTH
        out += Op.Group(Turn.move(room.x + 10f, room.y + (room.h - Guide.HEIGHT * scale) / 2) * Turn.scale(scale), 1f, guide.draw(moment), Shape.box(Box(0f, -40f, Guide.WIDTH, Guide.HEIGHT + 80f), 20f))
        words(out, text)
        return out
    }

    private fun words(out: MutableList<Op>, text: NoticeText) {
        val x = 334f
        val wide = WIDTH - x - 20f
        val title = wrap(text.title, Face.INTER_BOLD, 33f, wide, 3)
        val lines = text.lines.filter { it.isNotBlank() }.take(3)
        val size = if (title.size > 2) 29f else 33f
        val high = title.size * size * 1.2f + lines.size * 29f + if (text.tag.isEmpty()) 0f else 54f
        var y = (HEIGHT - high) / 2 + size * 0.82f
        for (line in title) {
            out += Op.Text(line, x, y, Face.INTER_BOLD, size, Ink.Plain(Tint.WHITE), Side.START)
            y += size * 1.2f
        }
        y += 2f
        for (line in lines) {
            val fit = (wide / (width(line, Face.INTER) * 22f)).coerceIn(0.72f, 1f)
            out += Op.Text(cut(line, Face.INTER, 22f * fit, wide), x, y, Face.INTER, 22f * fit, Ink.Plain(Tint.fade(Tint.WHITE, 0.92f)), Side.START)
            y += 29f
        }
        if (text.tag.isNotEmpty()) {
            val tag = cut(text.tag, Face.INTER_BOLD, 23f, wide - 34f)
            out += Op.Fill(Shape.box(Box(x, y - 14f, width(tag, Face.INTER_BOLD) * 23f + 34f, 42f), 21f), Ink.Plain(Tint.of(0xFFD400)))
            out += Op.Text(tag, x + 17f, y + 15f, Face.INTER_BOLD, 23f, Ink.Plain(Tint.of(0x14213D)), Side.START)
        }
    }

    /** Breaks between words. What does not fit into [most] lines ends with dots. */
    private fun wrap(text: String, face: Face, size: Float, wide: Float, most: Int): List<String> {
        val out = ArrayList<String>()
        var line = ""
        for (word in text.split(' ').filter { it.isNotEmpty() }) {
            val next = if (line.isEmpty()) word else "$line $word"
            if (line.isEmpty() || width(next, face) * size <= wide) line = next else {
                out += line
                line = word
            }
        }
        if (line.isNotEmpty()) out += line
        if (out.size <= most) return out.map { cut(it, face, size, wide) }
        return out.take(most - 1).map { cut(it, face, size, wide) } + cut(out.drop(most - 1).joinToString(" "), face, size, wide)
    }

    private fun cut(text: String, face: Face, size: Float, wide: Float): String {
        if (width(text, face) * size <= wide) return text
        var end = text.length
        while (end > 1 && width(text.take(end) + "\u2026", face) * size > wide) end--
        return text.take(end).trimEnd() + "\u2026"
    }

    companion object {
        const val WIDTH = 640f
        const val HEIGHT = 320f
        private const val STEP = 24f
        private const val COLUMNS = 27
        private const val ROWS = 16
    }
}
