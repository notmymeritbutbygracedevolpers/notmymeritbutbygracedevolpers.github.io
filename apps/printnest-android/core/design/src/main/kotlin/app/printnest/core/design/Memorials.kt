package app.printnest.core.design

/** Cards and posters for a funeral or a day of remembrance, in the style that is usual in Kerala. */
object Memorials {
    /** Texts to start with. The user writes over them. */
    internal const val TRIBUTE = "\u0D06\u0D26\u0D30\u0D3E\u0D1E\u0D4D\u0D1C\u0D32\u0D3F\u0D15\u0D7E"
    internal const val TEARS = "\u0D15\u0D23\u0D4D\u0D23\u0D40\u0D7C \u0D2A\u0D4D\u0D30\u0D23\u0D3E\u0D2E\u0D02"
    internal const val LOVE = "\u0D38\u0D4D\u0D28\u0D47\u0D39\u0D38\u0D4D\u0D2E\u0D30\u0D23\u0D2F\u0D4D\u0D15\u0D4D\u0D15\u0D4D"
    internal const val YEAR = "\u0D12\u0D28\u0D4D\u0D28\u0D3E\u0D02 \u0D1A\u0D30\u0D2E\u0D35\u0D3E\u0D7C\u0D37\u0D3F\u0D15\u0D02"
    internal const val THANKS = "\u0D28\u0D28\u0D4D\u0D26\u0D3F"
    val TITLES = listOf(TRIBUTE, TEARS, LOVE, YEAR, "\u0D05\u0D28\u0D41\u0D36\u0D4B\u0D1A\u0D28\u0D02", "\u0D2A\u0D4D\u0D30\u0D3E\u0D7C\u0D24\u0D4D\u0D25\u0D28\u0D2F\u0D4B\u0D1F\u0D46", "\u0D35\u0D3F\u0D1F", "In Loving Memory", "Rest in Peace", "Heartfelt Condolences")

    internal const val NAME = "\u0D2A\u0D47\u0D30\u0D4D \u0D07\u0D35\u0D3F\u0D1F\u0D46 (78)"
    internal const val HOUSE = "\u0D35\u0D40\u0D1F\u0D4D\u0D1F\u0D41\u0D2A\u0D47\u0D30\u0D4D, \u0D38\u0D4D\u0D25\u0D32\u0D02"
    internal const val DATES = "\u0D1C\u0D28\u0D28\u0D02 01-01-1949    \u0D2E\u0D30\u0D23\u0D02 27-12-2026"
    internal const val FUNERAL = "\u0D38\u0D02\u0D38\u0D4D\u0D15\u0D3E\u0D30\u0D02: \u0D24\u0D40\u0D2F\u0D24\u0D3F, \u0D26\u0D3F\u0D35\u0D38\u0D02, \u0D38\u0D2E\u0D2F\u0D02\n\u0D38\u0D4D\u0D25\u0D32\u0D02"
    internal const val GRIEF = "\u0D26\u0D41\u0D03\u0D16\u0D3E\u0D7C\u0D24\u0D4D\u0D24\u0D30\u0D3E\u0D2F \u0D15\u0D41\u0D1F\u0D41\u0D02\u0D2C\u0D3E\u0D02\u0D17\u0D19\u0D4D\u0D19\u0D7E"

    /**
     * The places of a card. They follow its shape: tall cards are set one below the other, wide ones side by side.
     * [rim] says how much wider the flowers around the photo are than the photo, and [start] where the words of a wide card begin at the earliest.
     */
    private class Places(b: Board, photoShare: Float = 1f, rim: Float = 1f, start: Float = 0f) {
        val wide = b.w > b.h * 1.18f
        val u = b.unit
        val photo: Box
        val title: Box
        val name: Box
        val house: Box
        val dates: Box
        val strip: Box

        init {
            val w = b.w
            val h = b.h
            if (wide) {
                val ph = h * 0.66f * photoShare
                val pw = ph * 0.8f
                val left = w * 0.06f + (w * 0.36f - pw).coerceAtLeast(0f) / 2
                photo = Box(left, h * 0.42f - ph / 2, pw, ph)
                // The words keep clear of the photo and of the flowers around it.
                val x = maxOf(photo.right + if (rim > 1f) pw * (rim - 1f) / 2 + w * 0.012f else w * 0.035f, w * start)
                val room = w * 0.96f - x
                title = Box(x, h * 0.07f, room, h * 0.2f)
                name = Box(x, h * 0.3f, room, h * 0.17f)
                house = Box(x, h * 0.48f, room, h * 0.14f)
                dates = Box(x, h * 0.625f, room, h * 0.15f)
                strip = Box(0f, h * 0.83f, w, h * 0.17f)
            } else {
                // A square has less height to share, so the photo makes room for the words.
                val square = h < w * 1.15f
                val top = h * if (square) 0.035f else 0.055f
                val titleH = h * 0.115f
                strip = Box(0f, h * if (square) 0.86f else 0.885f, w, h * if (square) 0.14f else 0.115f)
                val ph = minOf(h * 0.4f, w * 0.72f) * photoShare
                val pw = ph * 0.8f
                title = Box(w * 0.06f, top, w * 0.88f, titleH)
                photo = Box((w - pw) / 2, h * (if (square) 0.355f else 0.395f) - ph / 2, pw, ph)
                val below = maxOf(photo.bottom + h * 0.02f, h * if (square) 0.565f else 0.655f)
                val rest = strip.y - below
                name = Box(w * 0.05f, below, w * 0.9f, rest * 0.42f)
                house = Box(w * 0.07f, below + rest * 0.42f, w * 0.86f, rest * 0.3f)
                dates = Box(w * 0.07f, below + rest * 0.74f, w * 0.86f, rest * 0.18f)
            }
        }
    }

    private class Words(val title: String = TRIBUTE, val name: String = NAME, val house: String = HOUSE, val dates: String = DATES, val strip: String = FUNERAL)

    private class Colors(val title: List<Int>, val name: Int, val text: Int, val strip: List<Int>, val onStrip: Int = Tint.WHITE)

    private fun Board.words(p: Places, c: Colors, w: Words = Words(), titleFace: Face = Face.CHILANKA, nameFace: Face = Face.ANEK, outline: Int = Tint.WHITE, titleBox: Box = p.title) {
        text("Title", w.title, titleBox, TextLook(titleFace, titleBox.h * 0.78f, Paint(c.title, 0f), wrap = false, line = 1.2f, outline = outline, outlineWidth = if (Tint.alpha(outline) > 0) 0.045f else 0f))
        text("Name and age", w.name, p.name, TextLook(nameFace, p.name.h * 0.72f, Paint(c.name), line = 1.15f, wrap = false))
        text("House and place", w.house, p.house, TextLook(Face.MANJARI_BOLD, p.house.h * 0.56f, Paint(c.text), line = 1.2f))
        text("Dates", w.dates, p.dates, TextLook(Face.MANJARI_BOLD, if (p.wide) p.dates.h * 0.38f else p.dates.h * 0.72f, Paint(c.text), wrap = p.wide, line = 1.15f))
        if (c.strip.isNotEmpty()) form(p.strip.x, p.strip.y, p.strip.w, p.strip.h, Paint(c.strip, 0f))
        // Without a coloured strip there is a frame, and the text has to stay inside it.
        val foot = if (c.strip.isEmpty()) Box(p.strip.w * 0.13f, p.strip.y - p.strip.h * 0.28f, p.strip.w * 0.74f, p.strip.h * 0.86f) else p.strip.inset(p.strip.w * 0.04f, p.strip.h * 0.1f)
        text("Funeral", w.strip, foot, TextLook(Face.BALOO, p.strip.h * 0.34f, Paint(c.onStrip), line = 1.15f))
    }

    private fun Board.portrait(p: Places, shape: PhotoShape = PhotoShape.OVAL, border: Paint = Paint(Tint.WHITE), width: Float = 0.018f, role: String = "Photo") = photo(role, p.photo, shape, unit * width, border)

    /** A frame around the photo that is [grow] times as large. */
    private fun Board.around(p: Places, o: Ornament, grow: Float, vararg colors: Int) {
        val f = p.photo
        art(o, f.cx - f.w * grow / 2, f.cy - f.h * grow / 2, f.w * grow, f.h * grow, *colors)
    }

    private fun card(id: String, label: String, paper: Paint, draw: Board.() -> Unit) = Template(id, label, "Funeral") { s ->
        Design(label, s.width, s.height, listOf(Board(s.width, s.height).apply(draw).page(paper)))
    }

    private val GOLD = Tint.of(0xC9972B)

    val ALL: List<Template> = listOf(
        card("roses", "Roses", Paint(listOf(Tint.WHITE, Tint.of(0xFBF1F3)))) {
            val p = Places(this, 0.92f, rim = 1.36f)
            around(p, Ornament.WREATH, 1.36f)
            portrait(p)
            around(p, Ornament.RING, 1.045f)
            words(p, Colors(listOf(Tint.of(0xE4002B), Tint.of(0xB5179E), Tint.of(0x5A189A)), Tint.of(0x2B0A3D), Tint.of(0x3C3C46), listOf(Tint.of(0x6A1B9A), Tint.of(0xC2185B))))
        },
        card("heaven", "Heaven", Paint(listOf(Tint.of(0x5BA7DE), Tint.of(0xBFE1F6), Tint.WHITE))) {
            val p = Places(this)
            art(Ornament.RAYS, 0f, 0f, w, h, Tint.WHITE)
            art(Ornament.CLOUDS, 0f, h * 0.60f, w, h * 0.32f)
            around(p, Ornament.GLOW, 1.9f, Tint.WHITE)
            portrait(p)
            around(p, Ornament.RING, 1.045f)
            art(Ornament.DOVE, if (p.wide) w * 0.02f else w * 0.03f, h * 0.2f, unit * 0.22f, unit * 0.18f)
            words(p, Colors(listOf(Tint.of(0x003B73), Tint.of(0x0077B6)), Tint.of(0x00294D), Tint.of(0x17405F), listOf(Tint.of(0x003B73), Tint.of(0x0077B6))))
        },
        card("cross", "Cross and gold", Paint(listOf(Tint.of(0xFFFBF0), Tint.of(0xF6E7C5)), round = true)) {
            val p = Places(this, 0.94f)
            if (p.wide) art(Ornament.CROSS_LIGHT, p.photo.cx - h * 0.62f, -h * 0.2f, h * 1.24f, h * 1.24f, opacity = 0.4f) else art(Ornament.CROSS_LIGHT, w * 0.5f - unit * 0.62f, h * 0.02f, unit * 1.24f, unit * 1.24f, opacity = 0.45f)
            portrait(p, PhotoShape.ARCH, Paint(listOf(GOLD, Tint.of(0xF7E3A1), GOLD), 45f), 0.022f)
            words(p, Colors(listOf(Tint.of(0x7A4E00), Tint.of(0xB57A12), Tint.of(0x7A4E00)), Tint.of(0x4A2F00), Tint.of(0x5B4520), listOf(Tint.of(0x5B3A00), Tint.of(0x8C5E12))), titleFace = Face.GAYATHRI)
        },
        card("lilies", "White lilies", Paint(listOf(Tint.WHITE, Tint.of(0xE7F3E4)))) {
            val p = Places(this, 0.92f)
            val s = unit * 0.34f
            for ((x, y, k) in listOf(Triple(-0.08f, 0.4f, 0.95f), Triple(0.02f, 0.55f, 0.6f), Triple(-0.1f, 0.7f, 0.66f), Triple(0.75f, 0.12f, 0.85f), Triple(0.84f, 0.24f, 0.62f))) art(Ornament.LILY, w * x, h * y, s * k, s * k)
            portrait(p, border = Paint(Tint.of(0x3E8E41)), width = 0.012f)
            words(p, Colors(listOf(Tint.of(0x1B5E20), Tint.of(0x43A047)), Tint.of(0x12351A), Tint.of(0x2F4A35), listOf(Tint.of(0x1B5E20), Tint.of(0x388E3C))))
        },
        card("candles", "Candle light", Paint(listOf(Tint.of(0x0B1026), Tint.of(0x1B2450), Tint.of(0x3A2A4D)))) {
            val p = Places(this, 0.94f)
            val c = unit * 0.3f
            around(p, Ornament.GLOW, 1.9f, Tint.of(0xFFC75A))
            if (p.wide) art(Ornament.CANDLES, -h * 0.02f, p.strip.y - h * 0.27f, h * 0.27f, h * 0.27f) else { art(Ornament.CANDLES, -c * 0.12f, p.name.y - c, c, c); art(Ornament.CANDLES, w - c * 0.88f, p.name.y - c, c, c) }
            portrait(p)
            around(p, Ornament.RING, 1.045f)
            words(p, Colors(listOf(Tint.of(0xFFE082), Tint.of(0xFFB300)), Tint.WHITE, Tint.of(0xE4DCF2), listOf(Tint.of(0xB8860B), Tint.of(0xE0B040)), Tint.of(0x1B1200)), outline = 0)
        },
        card("classic", "Black and white", Paint(Tint.WHITE)) {
            val p = Places(this, 0.94f, rim = 1.32f)
            val m = unit * 0.03f
            form(m, m, w - 2 * m, h - 2 * m, null, unit * 0.02f, Tint.BLACK, unit * 0.008f)
            form(m * 1.5f, m * 1.5f, w - 3 * m, h - 3 * m, null, unit * 0.014f, Tint.BLACK, unit * 0.0025f)
            around(p, Ornament.LAUREL, 1.32f, Tint.of(0x5A5A5A))
            portrait(p, border = Paint(Tint.BLACK), width = 0.008f)
            words(p, Colors(listOf(Tint.BLACK), Tint.BLACK, Tint.of(0x222222), emptyList(), Tint.BLACK), titleFace = Face.NOTO_SERIF, nameFace = Face.NOTO_SERIF, outline = 0)
        },
        card("corners", "Rose corners", Paint(listOf(Tint.of(0xFFFDF8), Tint.of(0xFFF1E3)))) {
            val p = Places(this, 0.9f)
            val c = unit * 0.42f
            art(Ornament.CORNER_TR, w - c, 0f, c, c)
            art(Ornament.CORNER_BL, 0f, p.strip.y - c * 0.92f, c, c)
            portrait(p, PhotoShape.ROUND, Paint(Tint.WHITE), 0.03f)
            words(p, Colors(listOf(Tint.of(0x9B0F2E), Tint.of(0xE03050)), Tint.of(0x4A0A18), Tint.of(0x54333A), listOf(Tint.of(0x9B0F2E), Tint.of(0xC2183F))), titleBox = if (p.wide) p.title else Box(w * 0.04f, p.title.y, w * 0.72f, p.title.h))
        },
        card("waves", "Purple waves", Paint(listOf(Tint.WHITE, Tint.of(0xF6EEFB)))) {
            val p = Places(this, 0.95f)
            art(Ornament.WAVE_TOP, 0f, 0f, w, h * 0.15f, Tint.of(0x5E1A99), Tint.of(0xB5179E), Tint.of(0xF7B801))
            art(Ornament.WAVE_LOW, 0f, p.strip.y - h * 0.025f, w, p.strip.h + h * 0.03f, Tint.of(0x5E1A99), Tint.of(0xB5179E), Tint.of(0xF7B801))
            portrait(p, border = Paint(listOf(Tint.of(0xF7B801), Tint.of(0xB5179E)), 45f), width = 0.026f)
            words(p, Colors(listOf(Tint.of(0x5E1A99), Tint.of(0xD100A4)), Tint.of(0x32064E), Tint.of(0x4B3A57), listOf(Tint.of(0x5E1A99), Tint.of(0x8E1F9F))), titleBox = if (p.wide) Box(p.title.x, h * 0.13f, p.title.w, h * 0.17f) else Box(p.title.x, h * 0.1f, p.title.w, h * 0.1f))
        },
        card("teal", "Modern teal", Paint(Tint.of(0xF4FAFA))) {
            val p = Places(this)
            if (p.wide) form(0f, 0f, p.photo.right + w * 0.015f, h, Paint(listOf(Tint.of(0x004D51), Tint.of(0x00808A)), 60f)) else form(0f, 0f, w, h * 0.41f, Paint(listOf(Tint.of(0x004D51), Tint.of(0x00808A)), 60f))
            art(Ornament.MANDALA, w - unit * 0.55f, -unit * 0.2f, unit * 0.75f, unit * 0.75f, Tint.of(0x8FE3E0), opacity = 0.32f)
            portrait(p, PhotoShape.OVAL, Paint(Tint.WHITE), 0.034f)
            words(p, Colors(if (p.wide) listOf(Tint.of(0x00616A), Tint.of(0x00A0A8)) else listOf(Tint.WHITE), Tint.of(0x00363A), Tint.of(0x33565A), listOf(Tint.of(0x004D51), Tint.of(0x00808A))), titleFace = Face.BALOO, outline = 0)
        },
        card("lamp", "Oil lamps", Paint(listOf(Tint.of(0xFFF8E1), Tint.of(0xFFE0A3)))) {
            val p = Places(this, 0.9f)
            art(Ornament.GARLAND, 0f, 0f, w, w / 5.4f)
            val l = unit * 0.24f
            if (p.wide) art(Ornament.LAMP, w * 0.005f, p.strip.y - h * 0.42f, h * 0.21f, h * 0.42f) else { art(Ornament.LAMP, w * 0.01f, p.name.y - l * 1.95f, l, l * 1.95f); art(Ornament.LAMP, w * 0.99f - l, p.name.y - l * 1.95f, l, l * 1.95f) }
            portrait(p, border = Paint(listOf(GOLD, Tint.of(0xFFE9A8), GOLD), 45f), width = 0.026f)
            words(p, Colors(listOf(Tint.of(0xB23A00), Tint.of(0xE36A00)), Tint.of(0x5A1E00), Tint.of(0x6B3A12), listOf(Tint.of(0x8C2B00), Tint.of(0xD35400))), titleBox = if (p.wide) Box(p.title.x, h * 0.2f, p.title.w * 0.84f, h * 0.15f) else Box(p.title.x, h * 0.13f, p.title.w, h * 0.09f))
        },
        card("lotus", "Lotus", Paint(listOf(Tint.of(0xFFF5F9), Tint.of(0xFAD7E6)))) {
            val p = Places(this, 0.92f)
            around(p, Ornament.GLOW, 1.8f, Tint.WHITE)
            portrait(p, border = Paint(Tint.of(0xD8578F)), width = 0.014f)
            art(Ornament.LOTUS, p.photo.cx - unit * 0.17f, p.photo.bottom - unit * 0.17f, unit * 0.34f, unit * 0.225f)
            words(p, Colors(listOf(Tint.of(0xAD1457), Tint.of(0xEC407A)), Tint.of(0x5B0A2E), Tint.of(0x6A3A4E), listOf(Tint.of(0xAD1457), Tint.of(0xD81B60))), titleFace = Face.GAYATHRI)
        },
        card("crescent", "Crescent", Paint(listOf(Tint.of(0x013220), Tint.of(0x046A38)))) {
            val p = Places(this, 0.95f)
            art(Ornament.MANDALA, w / 2 - unit * 0.75f, h * 0.4f - unit * 0.75f, unit * 1.5f, unit * 1.5f, Tint.of(0xE5C869), opacity = 0.16f)
            art(Ornament.CRESCENT, w - unit * 0.2f, h * 0.035f, unit * 0.15f, unit * 0.15f)
            portrait(p, PhotoShape.ARCH, Paint(listOf(GOLD, Tint.of(0xFBECC0), GOLD), 45f), 0.02f)
            words(p, Colors(listOf(Tint.of(0xFFE9A8), Tint.of(0xE5B94A)), Tint.WHITE, Tint.of(0xD6EBDD), listOf(GOLD, Tint.of(0xE9C766)), Tint.of(0x10281A)), titleFace = Face.GAYATHRI, outline = 0, titleBox = if (p.wide) p.title else Box(w * 0.05f, p.title.y, w * 0.74f, p.title.h))
        },
        card("sunset", "Evening sky", Paint(listOf(Tint.of(0x3B1C5A), Tint.of(0xC2416B), Tint.of(0xFF9A5A), Tint.of(0xFFD59E)))) {
            val p = Places(this, 0.94f)
            art(Ornament.GLOW, w / 2 - unit * 0.6f, h * 0.3f, unit * 1.2f, unit * 1.2f, Tint.of(0xFFE3B0))
            art(Ornament.BIRDS, w * 0.02f, h * 0.2f, unit * 0.4f, unit * 0.2f, Tint.of(0x2B1238))
            art(Ornament.PALMS, w * 0.5f, p.strip.y - unit * 0.42f, unit * 0.6f, unit * 0.43f, Tint.of(0x2B1238), opacity = 0.35f)
            portrait(p, width = 0.024f)
            words(p, Colors(listOf(Tint.WHITE), if (p.wide) Tint.WHITE else Tint.of(0x2B1238), if (p.wide) Tint.WHITE else Tint.of(0x3A1838), listOf(Tint.of(0x2B1238), Tint.of(0x5A2350))), outline = 0)
        },
        card("laurel", "Quiet leaves", Paint(Tint.WHITE)) {
            val p = Places(this, 0.88f, rim = 1.4f)
            art(Ornament.LEAVES, w - unit * 0.45f, h * 0.0f, unit * 0.45f, unit * 0.6f, Tint.of(0xA5B68D), Tint.of(0xD6E0C6), angle = 180f, opacity = 0.6f)
            around(p, Ornament.LAUREL, 1.42f)
            portrait(p, border = Paint(Tint.of(0x7A8F3C)), width = 0.006f)
            words(p, Colors(listOf(Tint.of(0x4C5A22)), Tint.of(0x2B3312), Tint.of(0x565E42), listOf(Tint.of(0xEEF2E3)), Tint.of(0x2B3312)), titleFace = Face.NOTO_SERIF, nameFace = Face.NOTO_SERIF, outline = 0)
        },
        card("frame", "Flower frame", Paint(Tint.WHITE)) {
            val p = Places(this, 0.86f)
            val c = unit * 0.33f
            val m = unit * 0.05f
            form(m, m, w - 2 * m, h - 2 * m, null, unit * 0.02f, GOLD, unit * 0.007f)
            art(Ornament.CORNER_TL, 0f, 0f, c, c, Tint.of(0x7B2D8B), Tint.of(0xFFFFFF))
            art(Ornament.CORNER_TR, w - c, 0f, c, c, Tint.of(0x7B2D8B), Tint.of(0xFFFFFF))
            art(Ornament.CORNER_BL, 0f, h - c, c, c, Tint.of(0x7B2D8B), Tint.of(0xFFFFFF))
            art(Ornament.CORNER_BR, w - c, h - c, c, c, Tint.of(0x7B2D8B), Tint.of(0xFFFFFF))
            portrait(p, border = Paint(GOLD), width = 0.014f)
            words(p, Colors(listOf(Tint.of(0x5A1A68), Tint.of(0x9C3FB0)), Tint.of(0x35103E), Tint.of(0x51405A), emptyList(), Tint.of(0x5A1A68)), titleBox = if (p.wide) p.title else Box(w * 0.2f, p.title.y + h * 0.03f, w * 0.6f, p.title.h * 0.8f))
        },
        card("ribbon", "Red ribbon", Paint(listOf(Tint.of(0xFFFFFF), Tint.of(0xF1F1F1)))) {
            val p = Places(this, 0.92f, rim = 1.24f)
            around(p, Ornament.WREATH_LOW, 1.34f, Tint.of(0xFFFFFF), Tint.of(0xF7D046))
            portrait(p, border = Paint(Tint.of(0xB71C1C)), width = 0.016f)
            val t = p.title
            art(Ornament.RIBBON, t.x, t.y, t.w, t.h * 1.12f)
            words(p, Colors(listOf(Tint.WHITE), Tint.of(0x7F0000), Tint.of(0x3E2723), listOf(Tint.of(0x212121), Tint.of(0x424242))), titleFace = Face.BALOO, outline = 0, titleBox = Box(t.x + t.w * 0.13f, t.y + t.h * 0.02f, t.w * 0.74f, t.h * 0.78f))
        },
        card("year", "Day of remembrance", Paint(listOf(Tint.of(0xFFFFFF), Tint.of(0xE8EEF9)))) {
            val p = Places(this, 0.92f)
            art(Ornament.WATER, 0f, 0f, w, h * 0.7f, opacity = 0.8f)
            around(p, Ornament.RING, 1.045f)
            portrait(p)
            around(p, Ornament.RING, 1.045f)
            art(Ornament.CANDLE, if (p.wide) w * 0.012f else p.photo.right + unit * 0.02f, p.photo.bottom - unit * 0.3f, unit * 0.12f, unit * 0.29f)
            words(p, Colors(listOf(Tint.of(0x1A3A8F), Tint.of(0x4F74D9)), Tint.of(0x0E1F4D), Tint.of(0x36425F), listOf(Tint.of(0x1A3A8F), Tint.of(0x3F5FBF))), Words(YEAR, strip = GRIEF), titleFace = Face.GAYATHRI)
        },
        card("couple", "Two people", Paint(listOf(Tint.of(0xFFFDF7), Tint.of(0xF3E6CF)))) {
            val p = Places(this, 0.86f, start = 0.49f)
            val pw = if (p.wide) w * 0.2f else w * 0.4f
            val ph = pw * 1.22f
            val y = if (p.wide) h * 0.42f - ph / 2 else h * 0.4f - ph / 2
            val x1 = if (p.wide) w * 0.03f else w * 0.07f
            val x2 = if (p.wide) w * 0.25f else w * 0.53f
            for ((i, x) in listOf(x1, x2).withIndex()) {
                art(Ornament.WREATH_LOW, x - pw * 0.13f, y - ph * 0.1f, pw * 1.26f, ph * 1.26f, Tint.of(0xD9A441), Tint.of(0xFFFFFF))
                photo("Photo ${i + 1}", Box(x, y, pw, ph), PhotoShape.OVAL, unit * 0.016f, Paint(GOLD))
            }
            val names = if (p.wide) p.name else Box(p.name.x, maxOf(p.name.y, y + ph * 1.16f), p.name.w, p.name.h)
            val q = p.name.y.let { names.y - it }
            text("Title", LOVE, p.title, TextLook(Face.GAYATHRI, p.title.h * 0.72f, Paint(listOf(Tint.of(0x7A4E00), Tint.of(0xC58A1C)), 0f), wrap = false))
            text("Names", "\u0D2A\u0D47\u0D30\u0D4D 1   \u2665   \u0D2A\u0D47\u0D30\u0D4D 2", names, TextLook(Face.ANEK, names.h * 0.6f, Paint(Tint.of(0x4A2F00)), wrap = false))
            text("House and place", HOUSE, Box(p.house.x, p.house.y + q * 0.6f, p.house.w, p.house.h), TextLook(Face.MANJARI_BOLD, p.house.h * 0.44f, Paint(Tint.of(0x5B4520))))
            text("Dates", DATES, Box(p.dates.x, p.dates.y + q * 0.2f, p.dates.w, p.dates.h), TextLook(Face.MANJARI_BOLD, p.dates.h * 0.72f, Paint(Tint.of(0x5B4520)), wrap = false))
            form(p.strip.x, p.strip.y, p.strip.w, p.strip.h, Paint(listOf(Tint.of(0x6D4A0E), Tint.of(0xA9771F)), 0f))
            text("Message", GRIEF, p.strip.inset(p.strip.w * 0.04f, p.strip.h * 0.1f), TextLook(Face.BALOO, p.strip.h * 0.36f, Paint(Tint.WHITE)))
        },
        card("notice", "Newspaper notice", Paint(Tint.WHITE)) {
            val m = unit * 0.035f
            form(m, m, w - 2 * m, h - 2 * m, null, 0f, Tint.BLACK, unit * 0.012f)
            val pw = unit * 0.3f
            art(Ornament.CROSS, w - m - unit * 0.13f, m + unit * 0.04f, unit * 0.08f, unit * 0.12f, Tint.of(0x444444))
            photo("Photo", Box(m * 2, m * 2, pw, pw * 1.22f), PhotoShape.BOX, unit * 0.004f, Paint(Tint.BLACK))
            val x = m * 3 + pw
            text("Title", TRIBUTE, Box(x, m * 1.7f, w - x - m - unit * 0.15f, unit * 0.12f), TextLook(Face.NOTO_SERIF, unit * 0.085f, Paint(Tint.BLACK), Side.START, wrap = false))
            text("Name and age", NAME, Box(x, m * 1.7f + unit * 0.13f, w - x - m * 2, unit * 0.1f), TextLook(Face.ANEK, unit * 0.065f, Paint(Tint.BLACK), Side.START, wrap = false))
            text("House and place", HOUSE, Box(x, m * 1.7f + unit * 0.235f, w - x - m * 2, unit * 0.12f), TextLook(Face.MANJARI_BOLD, unit * 0.04f, Paint(Tint.of(0x222222)), Side.START, Side.START))
            val y = m * 2 + pw * 1.22f + unit * 0.05f
            form(m * 2, y - unit * 0.025f, w - 4 * m, unit * 0.003f, Paint(Tint.BLACK))
            text("Text", "$DATES\n\n$FUNERAL\n\n$GRIEF", Box(m * 2, y, w - 4 * m, h - y - m * 2), TextLook(Face.MANJARI_BOLD, unit * 0.05f, Paint(Tint.BLACK), line = 1.35f))
        },
        card("english", "In loving memory", Paint(listOf(Tint.of(0xFBF8F3), Tint.of(0xEFE7DA)))) {
            val p = Places(this, 0.9f)
            val c = unit * 0.34f
            art(Ornament.CORNER_TL, 0f, 0f, c, c, Tint.of(0xE8B4A0), Tint.of(0xFFF7F0), Tint.of(0x8A9A78))
            art(Ornament.CORNER_BR, w - c, p.strip.y - c, c, c, Tint.of(0xE8B4A0), Tint.of(0xFFF7F0), Tint.of(0x8A9A78))
            portrait(p, PhotoShape.ARCH, Paint(Tint.WHITE), 0.026f)
            words(
                p, Colors(listOf(Tint.of(0x6B4F3A)), Tint.of(0x3E2E22), Tint.of(0x6F6258), listOf(Tint.of(0x8A9A78), Tint.of(0xA9B797))),
                Words("In Loving Memory", "Full Name", "House name, Place", "1949 \u2013 2026", "Funeral service: day, date and time\nChurch and place"), titleFace = Face.VIBES, nameFace = Face.PLAYFAIR, outline = 0, titleBox = if (p.wide) p.title else Box(w * 0.14f, p.title.y, w * 0.82f, p.title.h),
            )
        },
        card("thanks", "Thank you", Paint(listOf(Tint.of(0xF3F6FB), Tint.of(0xDDE6F3)))) {
            val p = Places(this, 0.78f)
            art(Ornament.CLOUDS, 0f, h * 0.62f, w, h * 0.3f, Tint.WHITE, Tint.of(0xC4D5EA))
            art(Ornament.DOVE, w * 0.7f, h * 0.17f, unit * 0.24f, unit * 0.19f)
            portrait(p, width = 0.022f)
            words(p, Colors(listOf(Tint.of(0x23407A), Tint.of(0x4A6FB3)), Tint.of(0x1B2D55), Tint.of(0x435272), listOf(Tint.of(0x23407A), Tint.of(0x4A6FB3))), Words(THANKS, dates = "\u0D28\u0D3F\u0D19\u0D4D\u0D19\u0D33\u0D41\u0D1F\u0D46 \u0D2A\u0D4D\u0D30\u0D3E\u0D7C\u0D24\u0D4D\u0D25\u0D28\u0D15\u0D7E\u0D15\u0D4D\u0D15\u0D4D \u0D28\u0D28\u0D4D\u0D26\u0D3F", strip = GRIEF), titleFace = Face.GAYATHRI)
        },
    )
}
