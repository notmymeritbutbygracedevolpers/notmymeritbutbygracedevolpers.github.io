package app.printnest.core.design

/** Keeps designs as text, so that they can be opened and changed again later. */
object DesignCodec {
    fun write(d: Design): String = Json.write(
        mapOf(
            "name" to d.name, "w" to d.width, "h" to d.height, "template" to d.template, "pages" to d.pages.map { p -> mapOf("paper" to paint(p.paper), "items" to p.items.map(::item)) },
            "notes" to d.notes.map { mapOf("m" to it.month, "d" to it.day, "y" to it.year, "text" to it.text, "color" to it.color, "mark" to it.mark.name) },
        ),
    )

    fun read(text: String): Design? {
        val b = Bag.of(text) ?: return null
        val pages = b.bags("pages").map { p -> DesignPage(p.bags("items").mapNotNull(::item), paint(p.inner("paper"))) }
        if (pages.isEmpty() || b.num("w") <= 0 || b.num("h") <= 0) return null
        return Design(b.text("name"), b.num("w"), b.num("h"), pages, b.bags("notes").map { DayNote(it.int("m", 1), it.int("d", 1), it.text("text"), it.int("color"), it.int("y"), it.choice("mark", DayMark.CIRCLE)) }, b.text("template"))
    }

    private fun paint(p: Paint) = mapOf("c" to p.colors, "dir" to p.direction, "round" to p.round)
    private fun paint(b: Bag?): Paint = if (b == null) Paint(Tint.WHITE) else Paint(b.ints("c").ifEmpty { listOf(Tint.WHITE) }, b.num("dir", 90f), b.flag("round"))

    private fun look(l: TextLook) = mapOf(
        "face" to l.face.name, "size" to l.size, "paint" to paint(l.paint), "align" to l.align.name, "vertical" to l.vertical.name, "line" to l.line, "spacing" to l.spacing, "wrap" to l.wrap,
        "outline" to l.outline, "outlineWidth" to l.outlineWidth, "shade" to l.shade, "capitals" to l.capitals, "effect" to l.effect.name, "effectColor" to l.effectColor,
    )

    private fun look(b: Bag?): TextLook = if (b == null) TextLook() else TextLook(
        b.choice("face", Face.INTER), b.num("size", 5f), paint(b.inner("paint")), b.choice("align", Side.MIDDLE), b.choice("vertical", Side.MIDDLE), b.num("line", 1.25f), b.num("spacing"), b.flag("wrap", true),
        b.int("outline"), b.num("outlineWidth"), b.int("shade"), b.flag("capitals"), b.choice("effect", TextEffect.NONE), b.int("effectColor"),
    )

    private fun item(i: Item): Map<String, Any?> {
        val f = i.frame
        val base = mapOf("id" to i.id, "f" to listOf(f.x, f.y, f.w, f.h, f.angle), "role" to i.role, "see" to i.opacity, "fixed" to i.fixed)
        return base + when (i) {
            is TextItem -> mapOf("is" to "text", "text" to i.text, "look" to look(i.look))
            is PhotoItem -> mapOf("is" to "photo", "photo" to i.photo, "zoom" to i.crop.zoom, "dx" to i.crop.dx, "dy" to i.crop.dy, "shape" to i.shape.name, "radius" to i.radius, "border" to paint(i.border), "borderWidth" to i.borderWidth, "look" to i.look, "cut" to i.cutLine, "rim" to i.rim?.let(::rim))
            is PictureItem -> mapOf("is" to "picture", "picture" to i.picture, "cover" to i.cover, "flip" to i.flip, "hue" to i.hue)
            is FormItem -> mapOf("is" to "form", "form" to i.form.name, "paint" to i.paint?.let(::paint), "line" to i.line, "lineWidth" to i.lineWidth, "radius" to i.radius, "dashed" to i.dashed)
            is ArtItem -> mapOf("is" to "art", "art" to i.art.name, "colors" to i.colors)
            is CodeItem -> mapOf("is" to "code", "text" to i.text, "code" to i.code.name, "color" to i.color)
            is MonthItem -> mapOf("is" to "month", "y" to i.year, "m" to i.month, "start" to i.weekStart, "look" to month(i.look))
            is LegendItem -> mapOf("is" to "legend", "y" to i.year, "m" to i.month, "look" to look(i.look))
        }
    }

    /** A frame that comes with the app is known by its name. For the user's own ones the opening is kept as well. */
    private fun rim(r: Rim): Map<String, Any?> = if (Reals.isBuiltIn(r.picture)) mapOf("picture" to r.picture) else mapOf("picture" to r.picture, "ratio" to r.ratio, "open" to listOf(r.open.x, r.open.y, r.open.w, r.open.h), "rays" to r.rays)

    private fun rim(b: Bag?): Rim? {
        val picture = b?.text("picture").orEmpty()
        if (b == null || picture.isEmpty()) return null
        if (Reals.isBuiltIn(picture)) return Reals.of(picture)?.rim
        val open = b.list("open").map { (it as? Number)?.toFloat() ?: 0f }
        return if (open.size < 4 || open[2] <= 0f || open[3] <= 0f || b.num("ratio") <= 0f) null else Rim(picture, b.num("ratio"), Box(open[0], open[1], open[2], open[3]), b.ints("rays"))
    }

    private fun month(l: MonthLook) = mapOf(
        "face" to l.face.name, "headFace" to l.headFace.name, "ink" to l.ink, "head" to l.head, "sunday" to l.sunday, "saturday" to l.saturday, "headFill" to l.headFill, "lines" to l.lines.name, "line" to l.line, "cell" to l.cell,
        "radius" to l.radius, "corner" to l.corner, "size" to l.size, "letters" to l.headLetters, "others" to l.others,
    )

    private fun month(b: Bag?): MonthLook = if (b == null) MonthLook() else MonthLook(
        b.choice("face", Face.INTER_BOLD), b.choice("headFace", Face.INTER_BOLD), b.int("ink"), b.int("head"), b.int("sunday"), b.int("saturday"), b.int("headFill"), b.choice("lines", GridLines.NONE), b.int("line"), b.int("cell"),
        b.num("radius"), b.flag("corner"), b.num("size", 0.5f), b.int("letters", 3), b.flag("others"),
    )

    private fun item(b: Bag): Item? {
        val f = b.list("f").map { (it as? Number)?.toFloat() ?: 0f }
        if (f.size < 5) return null
        val frame = Frame(f[0], f[1], f[2], f[3], f[4])
        val id = b.int("id")
        val role = b.text("role")
        val see = b.num("see", 1f)
        val fixed = b.flag("fixed")
        return when (b.text("is")) {
            "text" -> TextItem(id, frame, b.text("text"), look(b.inner("look")), role, see, fixed)
            "photo" -> PhotoItem(id, frame, b.text("photo"), Crop(b.num("zoom", 1f), b.num("dx"), b.num("dy")), b.choice("shape", PhotoShape.BOX), b.num("radius"), paint(b.inner("border")), b.num("borderWidth"), role, see, fixed, b.text("look"), b.flag("cut"), rim(b.inner("rim")))
            "picture" -> PictureItem(id, frame, b.text("picture"), b.flag("cover"), b.flag("flip"), b.int("hue"), role, see, fixed).takeIf { !Reals.isBuiltIn(it.picture) || Reals.of(it.picture) != null }
            "form" -> FormItem(id, frame, b.choice("form", FormShape.BOX), b.inner("paint")?.let { paint(it) }, b.int("line"), b.num("lineWidth"), b.num("radius"), b.flag("dashed"), role, see, fixed)
            "art" -> Ornament.entries.firstOrNull { it.name == b.text("art") }?.let { ArtItem(id, frame, it, b.ints("colors"), role, see, fixed) }
            "code" -> CodeItem(id, frame, b.text("text"), b.choice("code", CodeShape.QR), b.int("color"), role, see, fixed)
            "month" -> MonthItem(id, frame, b.int("y", 2027), b.int("m", 1), month(b.inner("look")), b.int("start", 7), role, see, fixed)
            "legend" -> LegendItem(id, frame, b.int("y", 2027), b.int("m", 1), look(b.inner("look")), role, see, fixed)
            else -> null
        }
    }
}
