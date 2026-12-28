package app.printnest.core.design

/** Cards for a funeral or a day of remembrance with frames, flowers and candles that look like photographs. */
object Tributes {
    /** Where everything stands on a page of any shape. */
    private class Room(b: Board) {
        val wide = b.w > b.h * 1.18f
        val square = !wide && b.h < b.w * 1.18f
        val w = b.w
        val h = b.h
        val title: Box
        val frame: Box
        val name: Box
        val house: Box
        val dates: Box
        val strip: Box

        init {
            if (wide) {
                frame = Box(w * 0.005f, h * 0.005f, w * 0.47f, h * 0.81f)
                val x = w * 0.487f
                val r = w * 0.493f
                title = Box(x, h * 0.06f, r, h * 0.2f)
                name = Box(x, h * 0.3f, r, h * 0.17f)
                house = Box(x, h * 0.485f, r, h * 0.13f)
                dates = Box(x, h * 0.63f, r, h * 0.1f)
                strip = Box(0f, h * 0.835f, w, h * 0.165f)
            } else {
                title = Box(w * 0.05f, h * if (square) 0.025f else 0.03f, w * 0.9f, h * if (square) 0.115f else 0.095f)
                frame = Box(w * 0.04f, h * if (square) 0.12f else 0.112f, w * 0.92f, h * if (square) 0.49f else 0.515f)
                name = Box(w * 0.04f, h * if (square) 0.66f else 0.674f, w * 0.92f, h * 0.09f)
                house = Box(w * 0.06f, h * if (square) 0.75f else 0.764f, w * 0.88f, h * 0.068f)
                dates = Box(w * 0.06f, h * if (square) 0.82f else 0.834f, w * 0.88f, h * 0.036f)
                strip = Box(0f, h * if (square) 0.868f else 0.882f, w, h * if (square) 0.132f else 0.118f)
            }
        }
    }

    /** The colours of the letters: light ones for dark papers, dark ones for light papers. */
    private class Ink(val title: List<Int>, val name: List<Int>, val text: Int, val strip: List<Int>, val onStrip: Int, val outline: Int, val effect: TextEffect, val shade: Int, val edge: Int)

    private fun c(vararg hex: Long) = hex.map { Tint.of(it) }

    private val GOLD = c(0xFFF6D0, 0xEFC04F, 0xFFF3BF, 0xC98B1B)
    private val ON_DARK = Ink(GOLD, c(0xFFFFFF, 0xFFF3D6), Tint.of(0xFBEFD5), c(0xF7DD8A, 0xD9A02B, 0xF7DD8A), Tint.of(0x2B1500), 0, TextEffect.SHADOW, Tint.of(0x100404), Tint.of(0xF3D27A))
    private val MAROON = Ink(c(0xB3122F, 0xE03A4E, 0x8A0A22), c(0x7A0A20, 0xA5142F), Tint.of(0x33211F), c(0x7A0A20, 0xB3122F, 0x7A0A20), Tint.WHITE, Tint.WHITE, TextEffect.SHADOW, Tint.of(0x3A0A12), Tint.of(0xD9A441))
    private val NAVY = Ink(c(0x0B2E6B, 0x2F6FD0, 0x0B2E6B), c(0x081F4A, 0x1B4694), Tint.of(0x1E2A3A), c(0x081F4A, 0x1B4694, 0x081F4A), Tint.WHITE, Tint.WHITE, TextEffect.SHADOW, Tint.of(0x0A1830), Tint.of(0xD9B25A))
    private val PURPLE = Ink(c(0x5A1A7A, 0xB23BB8, 0x4A1268), c(0x43105E, 0x7B2A93), Tint.of(0x2E2338), c(0x43105E, 0x8B2FA0, 0x43105E), Tint.WHITE, Tint.WHITE, TextEffect.SHADOW, Tint.of(0x22082E), Tint.of(0xE0B65C))
    private val BROWN = Ink(c(0x6B3E0C, 0xC48A2A, 0x5A3208), c(0x4A2A08, 0x7A4A14), Tint.of(0x3A2A1A), c(0x4A2A08, 0x8A5A1C, 0x4A2A08), Tint.WHITE, Tint.WHITE, TextEffect.SHADOW, Tint.of(0x2A1604), Tint.of(0xF0CE7C))
    private val BLACK = Ink(c(0x1B1B1F, 0x55555C, 0x1B1B1F), c(0x0E0E10, 0x3A3A40), Tint.of(0x2A2A2E), c(0x111114, 0x3A3A40, 0x111114), Tint.WHITE, Tint.WHITE, TextEffect.SHADOW, Tint.of(0x000000), Tint.of(0xC9CDD3))

    private class Words(val title: String = Memorials.TRIBUTE, val name: String = Memorials.NAME, val house: String = Memorials.HOUSE, val dates: String = Memorials.DATES, val strip: String = Memorials.FUNERAL)

    private const val TENTH = "10-\u0D3E\u0D02 \u0D1A\u0D30\u0D2E\u0D35\u0D3E\u0D7C\u0D37\u0D3F\u0D15\u0D02"
    private const val MASS = "\u0D05\u0D28\u0D41\u0D38\u0D4D\u0D2E\u0D30\u0D23 \u0D2A\u0D4D\u0D30\u0D3E\u0D7C\u0D24\u0D4D\u0D25\u0D28: \u0D24\u0D40\u0D2F\u0D24\u0D3F, \u0D38\u0D2E\u0D2F\u0D02\n\u0D38\u0D4D\u0D25\u0D32\u0D02"

    private fun Board.words(r: Room, i: Ink, w: Words = Words(), titleFace: Face = Face.DYUTHI, nameFace: Face = Face.ANEK, titleBox: Box = r.title) {
        form(r.strip.x, r.strip.y, r.strip.w, r.strip.h, Paint(i.strip, 0f), opacity = 0.96f)
        form(r.strip.x, r.strip.y - r.strip.h * 0.02f, r.strip.w, r.strip.h * 0.035f, Paint(listOf(Tint.fade(i.edge, 0.15f), i.edge, Tint.fade(i.edge, 0.15f)), 0f))
        val rim = if (Tint.alpha(i.outline) > 0) 0.05f else 0f
        // Light letters on a lively dark paper need something that sets them off.
        val soft = if (rim > 0f) TextEffect.NONE else TextEffect.SHADOW
        text("Title", w.title, titleBox, TextLook(titleFace, titleBox.h * 0.74f, Paint(i.title, 90f), wrap = false, line = 1.2f, outline = i.outline, outlineWidth = rim, effect = i.effect, effectColor = i.shade))
        text("Name and age", w.name, r.name, TextLook(nameFace, r.name.h * 0.7f, Paint(i.name, 90f), line = 1.15f, wrap = false, outline = i.outline, outlineWidth = rim * 0.8f, effect = i.effect, effectColor = i.shade))
        text("House and place", w.house, r.house, TextLook(Face.MANJARI_BOLD, r.house.h * 0.58f, Paint(i.text), line = 1.2f, wrap = false, effect = soft, effectColor = i.shade))
        text("Dates", w.dates, r.dates, TextLook(Face.MANJARI_BOLD, r.dates.h * 0.72f, Paint(i.text), wrap = false, line = 1.15f, effect = soft, effectColor = i.shade))
        text("Funeral", w.strip, r.strip.inset(r.strip.w * 0.04f, r.strip.h * 0.12f), TextLook(Face.BALOO, r.strip.h * 0.32f, Paint(i.onStrip), line = 1.15f))
    }

    /** Flowers that lie on the lower rim of the frame. */
    private fun Board.below(all: Box, id: String, share: Float = 1.12f, sink: Float = 0.07f) = real(id, all.cx, all.bottom - all.h * sink, all.w * share, role = "")

    private fun tribute(id: String, label: String, draw: Board.(Room) -> Unit) = Template("real-$id", label, "Funeral") { s ->
        Design(label, s.width, s.height, listOf(Board(s.width, s.height).apply { draw(Room(this)) }.page(Paint(Tint.WHITE))))
    }

    /** One arrangement for most of the cards: paper, frame, flowers, and something at the sides. */
    private fun usual(
        id: String, label: String, paper: String, frame: String, flowers: String, ink: Ink, words: Words = Words(), titleFace: Face = Face.DYUTHI, nameFace: Face = Face.ANEK, share: Float = 1.12f, sink: Float = 0.07f, more: Board.(Room, Box) -> Unit = { _, _ -> },
    ) = tribute(id, label) { r ->
        ground(paper)
        val all = framed("Photo", frame, r.frame)
        more(r, all)
        // On a wide card the words begin where the leaves end.
        if (flowers.isNotEmpty()) below(all, flowers, if (r.wide) share * 0.93f else share, sink)
        words(r, ink, words, titleFace, nameFace)
    }

    /** The same thing at the left and at the right of the frame, standing on one line. A wide card has no room for them. */
    private fun Board.pair(id: String, r: Room, all: Box, high: Float, foot: Float = 0.98f, near: Float = 0.5f) {
        val real = Reals.of(id)
        if (real == null || r.wide) return
        // The size is that of the candle, not that of the light around it, and it is the foot of the candle that stands on the line.
        val tall = all.h * high / real.body
        val wide = tall * real.ratio
        val left = (all.x * near).coerceAtLeast((wide - tall * (1f - real.body)) * 0.46f)
        val middle = all.y + all.h * foot - all.h * high / 2
        real(id, left, middle, wide)
        real(id, w - left, middle, wide, flip = true)
    }

    val ALL: List<Template> = listOf(
        usual("ring", "Golden ring, white roses", "sky-soft", "ring-gold", "swag-white", MAROON),
        usual("palace", "Palace frame on maroon", "linen-maroon", "acanthus-gold", "swag-red", ON_DARK, sink = 0.09f),
        usual("marble", "Marble arch with candles", "marble-white", "arch-marble", "swag-white", BLACK, titleFace = Face.RACHANA) { r, all -> pair("candle", r, all, 0.5f) },
        usual("night", "Gold on black marble", "marble-black", "carved-gold", "swag-white", ON_DARK),
        usual("heaven", "Rays of light", "sky-rays", "pearl-gold", "swag-pink", NAVY) { r, all -> if (!r.wide) real("dove", all.right - all.w * 0.02f, all.y + all.h * 0.12f, all.w * 0.3f, flip = true) },
        usual("garland", "Photo with a jasmine garland", "linen-beige", "rect-walnut", "", BROWN, titleFace = Face.RACHANA) { r, all ->
            real("garland-jasmine", all.cx, all.y + all.h * 0.5f, all.w * 0.96f)
            pair("lamp", r, all, 0.56f)
        },
        usual("marigold", "Oak frame with marigolds", "paper-cream", "rect-oak", "", MAROON) { r, all ->
            real("garland-marigold", all.cx, all.y + all.h * 0.5f, all.w * 0.97f)
            pair("lamp", r, all, 0.56f)
        },
        usual("dawn", "Morning sky, lilies", "sky-dawn", "ring-rose", "swag-peach", PURPLE),
        usual("lilies", "Silver ring on blue", "wash-blue", "ring-silver", "swag-white", NAVY, titleFace = Face.GAYATHRI),
        usual("lilac", "Lilac roses", "bokeh-white", "circle-gold", "swag-lilac", PURPLE),
        usual("church", "Church window", "paper-cream", "arch-gothic", "swag-red", MAROON, titleFace = Face.RACHANA) { r, all -> pair("candles", r, all, 0.4f, near = 0.55f) },
        usual("wine", "Rose garland on wine silk", "silk-wine", "rect-carved", "", ON_DARK, titleFace = Face.RACHANA) { r, all ->
            real("garland-roses", all.cx, all.y + all.h * 0.5f, all.w * 0.97f)
            pair("candle", r, all, 0.5f)
        },
        usual("silk", "White silk and lilies", "silk-white", "pearl-gold", "", NAVY) { r, all ->
            real("corner-lily", all.x + all.w * 0.18f, all.bottom - all.h * 0.16f, all.w * 0.62f)
            if (!r.wide) real("corner-lily", all.right - all.w * 0.1f, all.y + all.h * 0.16f, all.w * 0.42f, angle = 180f)
        },
        usual("eastern", "Eastern arch", "linen-green", "arch-ogee", "swag-white", ON_DARK, titleFace = Face.GAYATHRI) { r, all -> pair("lamp", r, all, 0.55f) },
        usual("gallery", "Gallery frame", "linen-grey", "rect-carved", "swag-red", ON_DARK),
        usual("mourning", "Black frame, chrysanthemums", "paper-white", "rect-black", "swag-mums", BLACK, titleFace = Face.RACHANA, nameFace = Face.RACHANA) { r, all -> if (!r.wide) real("ribbon", all.right + (w - all.right) * 0.46f, all.y + all.h * 0.18f, all.w * 0.2f) },
        usual("wreath", "Flower wreath", "wash-rose", "wreath-soft", "", MAROON, titleFace = Face.GAYATHRI),
        usual("redwreath", "Red flower wreath", "silk-cream", "wreath-red", "", MAROON),
        tribute("cross", "Cross with roses") { r ->
            ground("sky-rays")
            val all = framed("Photo", "ring-gold", if (r.wide) r.frame else Box(r.frame.x + r.frame.w * 0.24f, r.frame.y, r.frame.w * 0.8f, r.frame.h))
            val tall = all.h * 0.66f
            if (!r.wide) real("cross-roses", w * 0.18f, all.cy + all.h * 0.12f, tall * (Reals.of("cross-roses")?.ratio ?: 0.7f))
            below(all, "swag-white", 0.9f)
            words(r, MAROON)
        },
        usual("rosary", "Rosary, day of remembrance", "wash-gold", "carved-gold", "swag-white", BROWN, Words(TENTH, strip = MASS), titleFace = Face.RACHANA) { r, all ->
            if (!r.wide) real("rosary", all.x * 0.62f, all.cy + all.h * 0.05f, all.w * 0.34f)
            if (!r.wide) real("cross-gold", w - all.x * 0.62f, all.y + all.h * 0.3f, all.w * 0.24f)
        },
        usual("candles", "Candle light", "marble-black", "ring-gold", "swag-red", ON_DARK, titleFace = Face.GAYATHRI) { r, all -> pair("candles", r, all, 0.42f, near = 0.55f) },
        usual("lotus", "Lotus ring", "wash-gold", "lotus-gold", "swag-mums", MAROON, titleFace = Face.GAYATHRI),
        usual("laurel", "Laurel, quiet and plain", "linen-navy", "laurel-gold", "", ON_DARK, titleFace = Face.RACHANA),
        tribute("two", "Two people") { r ->
            ground("bokeh-gold")
            val f = r.frame
            val half = if (r.wide) f.w * 0.54f else f.w * 0.56f
            val y = f.y + f.h * if (r.wide) 0.06f else 0.04f
            val high = if (r.wide) f.h * 0.8f else f.h * 0.86f
            val a = framed("Photo 1", "ring-gold", Box(if (r.wide) w * 0.005f else w * 0.01f, y, half, high))
            val b = framed("Photo 2", "ring-gold", Box(if (r.wide) w * 0.222f else w * 0.99f - half, y, half, high))
            real("swag-white", (a.cx + b.cx) / 2, maxOf(a.bottom, b.bottom) - a.h * 0.03f, (b.right - a.x) * 0.78f)
            words(r, ON_DARK, Words(Memorials.LOVE, "\u0D2A\u0D47\u0D30\u0D4D 1   \u2665   \u0D2A\u0D47\u0D30\u0D4D 2", strip = Memorials.GRIEF), titleFace = Face.GAYATHRI)
        },
        usual("heart", "Golden heart", "wash-rose", "heart-gold", "swag-pink", MAROON, Words(Memorials.LOVE, strip = Memorials.GRIEF), titleFace = Face.GAYATHRI, share = 0.9f, sink = 0.05f),
        usual("english", "In loving memory", "linen-beige", "ring-gold", "swag-peach", BROWN, Words("In Loving Memory", "Full Name", "House name, Place", "1949 \u2013 2026", "Funeral service: day, date and time\nChurch and place"), titleFace = Face.VIBES, nameFace = Face.PLAYFAIR),
        tribute("photo", "Photo over the whole page") { r ->
            // The photo fills the page, and the words stand on a dark veil. On a wide card it goes over into the dark at the right, so that no word lies on the face.
            val dark = Tint.of(0x14060A)
            if (r.wide) {
                form(0f, 0f, w, h, Paint(dark))
                photo("Photo", Box(0f, 0f, w * 0.56f, h), PhotoShape.BOX)
                form(w * 0.36f, 0f, w * 0.21f, h, Paint(listOf(Tint.fade(dark, 0f), dark), 0f))
            } else {
                photo("Photo", Box(0f, 0f, w, h), PhotoShape.BOX)
                form(0f, h * 0.48f, w, h * 0.52f, Paint(listOf(Tint.fade(dark, 0f), Tint.fade(dark, 0.88f), dark), 90f))
                form(0f, 0f, w, h * 0.2f, Paint(listOf(Tint.fade(dark, 0.72f), Tint.fade(dark, 0f)), 90f))
            }
            words(r, ON_DARK)
        },
        usual("thanks", "Thank you", "bokeh-white", "circle-rose", "swag-pink", PURPLE, Words(Memorials.THANKS, dates = "\u0D28\u0D3F\u0D19\u0D4D\u0D19\u0D33\u0D41\u0D1F\u0D46 \u0D2A\u0D4D\u0D30\u0D3E\u0D7C\u0D24\u0D4D\u0D25\u0D28\u0D15\u0D7E\u0D15\u0D4D\u0D15\u0D4D \u0D28\u0D28\u0D4D\u0D26\u0D3F", strip = Memorials.GRIEF), titleFace = Face.GAYATHRI),
    )
}
