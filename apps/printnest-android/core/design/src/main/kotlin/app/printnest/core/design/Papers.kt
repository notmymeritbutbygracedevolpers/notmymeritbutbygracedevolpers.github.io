package app.printnest.core.design

enum class PostStyle(val label: String) { CLASSIC("Classic"), LARGE("Large letters"), FRAMED("Framed"), ELEGANT("Elegant"), STRIPE("Colour stripe") }

/** Envelopes, sheets and cards with the address of the sender and of the receiver. */
object Post {
    private val INK = Tint.of(0x17212B)
    private val BLUE = Tint.of(0x1D4ED8)

    /** One page for each address in [to]. */
    fun make(from: String, to: List<String>, style: PostStyle, sheet: Sheet): Design =
        Design("Address", sheet.width, sheet.height, to.ifEmpty { listOf("") }.map { page(from, it, style, sheet) }, template = "post:${style.name}")

    private fun page(from: String, to: String, style: PostStyle, sheet: Sheet): DesignPage {
        val b = Board(sheet.width, sheet.height)
        val w = b.w
        val h = b.h
        val wide = w > h
        val m = b.unit * 0.07f
        val sender = if (wide) Box(m, m, w * 0.42f, h * 0.34f) else Box(m, m, w * 0.56f, h * 0.17f)
        val receiver = if (wide) Box(w * 0.44f, h * 0.42f, w * 0.56f - m, h * 0.58f - m) else Box(w * 0.2f, h * 0.36f, w * 0.8f - m, h * 0.32f)
        val size = b.unit * if (style == PostStyle.LARGE) 0.078f else 0.06f
        val face = if (style == PostStyle.ELEGANT) Face.PLAYFAIR else Face.INTER_BOLD
        val small = if (style == PostStyle.ELEGANT) Face.PLAYFAIR else Face.INTER
        val accent = if (style == PostStyle.ELEGANT) Tint.of(0x9A6B12) else BLUE
        when (style) {
            PostStyle.FRAMED -> {
                b.form(receiver.x - m * 0.35f, receiver.y - m * 0.25f, receiver.w + m * 0.6f, receiver.h + m * 0.5f, null, b.unit * 0.03f, INK, b.unit * 0.005f)
                b.form(sender.x - m * 0.25f, sender.y - m * 0.2f, sender.w + m * 0.4f, sender.h + m * 0.3f, null, b.unit * 0.02f, Tint.of(0x8A97A5), b.unit * 0.0025f, dashed = true)
            }
            PostStyle.STRIPE -> {
                val step = w / 26
                for (i in 0..26) for (y in listOf(0f, h - b.unit * 0.022f)) b.form(i * step, y, step * 0.52f, b.unit * 0.022f, Paint(if (i % 2 == 0) Tint.of(0xDC2626) else BLUE))
            }
            PostStyle.ELEGANT -> b.art(Ornament.FLOURISH, receiver.x, receiver.y - m * 0.75f, receiver.w * 0.6f, receiver.w * 0.1f, accent)
            PostStyle.CLASSIC, PostStyle.LARGE -> Unit
        }
        b.text("From", "From", Box(sender.x, sender.y, sender.w, size * 0.9f), TextLook(face, size * 0.62f, Paint(accent), Side.START, wrap = false))
        b.text("Sender", from, Box(sender.x, sender.y + size * 0.9f, sender.w, sender.h - size * 0.9f), TextLook(small, size * 0.66f, Paint(INK), Side.START, Side.START, 1.32f))
        b.text("To", "To", Box(receiver.x, receiver.y, receiver.w, size * 1.25f), TextLook(face, size * 0.9f, Paint(accent), Side.START, wrap = false))
        b.text("Receiver", to, Box(receiver.x + size * 0.6f, receiver.y + size * 1.25f, receiver.w - size * 0.6f, receiver.h - size * 1.25f), TextLook(face, size, Paint(INK), Side.START, Side.START, 1.34f))
        return b.page(Paint(Tint.WHITE))
    }

    /** Stickers: the addresses fill a sheet of [columns] x [rows]. */
    fun labels(addresses: List<String>, columns: Int, rows: Int, sheet: Sheet, cutLines: Boolean = true): Design {
        val m = 8f
        val cw = (sheet.width - 2 * m) / columns
        val ch = (sheet.height - 2 * m) / rows
        val pages = addresses.ifEmpty { listOf("") }.chunked(columns * rows).map { part ->
            val b = Board(sheet.width, sheet.height)
            part.forEachIndexed { i, text ->
                val x = m + i % columns * cw
                val y = m + i / columns * ch
                if (cutLines) b.form(x, y, cw, ch, null, 0f, Tint.of(0xB6C2CE), 0.15f, dashed = true)
                b.text("Address ${i + 1}", text, Box(x + 4f, y + 3f, cw - 8f, ch - 6f), TextLook(Face.INTER_BOLD, minOf(ch * 0.14f, 5.6f), Paint(INK), Side.START, line = 1.3f))
            }
            b.page(Paint(Tint.WHITE))
        }
        return Design("Address labels", sheet.width, sheet.height, pages, template = "labels")
    }
}

/** Sheets with places for pictures of cards and papers: vehicle papers, identity cards, bank books. */
object CardSheets {
    const val CARD_W = 85.6f
    const val CARD_H = 54f

    /** A place is given in parts of the space inside the margins. */
    private class Slot(val role: String, val x: Float, val y: Float, val w: Float, val h: Float)

    private fun sheet(id: String, label: String, vararg slots: Slot) = Template(id, label, "Card copies") { s ->
        val b = Board(s.width, s.height)
        val m = 8f
        val foot = 12f
        val w = s.width - 2 * m
        val h = s.height - 2 * m - foot
        for (slot in slots) b.photo(slot.role, Box(m + slot.x * w, m + slot.y * h, slot.w * w, slot.h * h), PhotoShape.BOX)
        b.text("Line at the bottom", "", Box(m, s.height - m - foot, w, foot), TextLook(Face.INTER_BOLD, 4.2f, Paint(Tint.BLACK), wrap = false))
        Design(label, s.width, s.height, listOf(b.page(Paint(Tint.WHITE))))
    }

    /** Two places in each row. A single one at the end stands in the middle. */
    private fun pairs(vararg roles: String, from: Float, step: Float): Array<Slot> = Array(roles.size) { i -> Slot(roles[i], if (i == roles.size - 1 && i % 2 == 0) 0.255f else if (i % 2 == 0) 0f else 0.51f, from + i / 2 * step, 0.49f, 0.235f) }

    /**
     * Any pictures one after the other, each in its own proportions, over as many pages as they need. [columns] stand side
     * by side. Pictures of cards keep the size of a card when [real] is set.
     */
    fun flow(photos: List<Pair<String, Float>>, sheet: Sheet, columns: Int, real: Boolean = false, margin: Float = 8f, gap: Float = 6f): Design {
        val pages = ArrayList<DesignPage>()
        var b = Board(sheet.width, sheet.height)
        val room = (sheet.width - 2 * margin - (columns - 1) * gap) / columns
        var y = margin
        for (row in photos.chunked(columns)) {
            val wide = if (real) minOf(room, CARD_W) else room
            // In real size a picture that stands upright is the same card turned around.
            val sizes = row.map { (_, ratio) -> val w = if (real && ratio < 1f) minOf(room, CARD_H) else wide; w to minOf(w / ratio, sheet.height - 2 * margin) }
            val high = sizes.maxOf { it.second }
            if (y > margin && y + high > sheet.height - margin) {
                pages += b.page(Paint(Tint.WHITE))
                b = Board(sheet.width, sheet.height)
                y = margin
            }
            row.forEachIndexed { i, (name, _) ->
                val (w, h) = sizes[i]
                b.add(PhotoItem(0, Frame(margin + i * (room + gap) + (room - w) / 2, y + (high - h) / 2, w, h), name, role = "Picture ${pages.sumOf { it.items.size } + b.items.size + 1}", cutLine = real))
            }
            y += high + gap
        }
        pages += b.page(Paint(Tint.WHITE))
        return Design("Papers", sheet.width, sheet.height, pages, template = "papers")
    }

    /** Cards in their real size, with thin lines to cut along. */
    private fun real(id: String, label: String, columns: Int, rows: Int, role: (Int) -> String) = Template(id, label, "Card copies") { s ->
        val b = Board(s.width, s.height)
        val turn = columns * CARD_W > s.width - 6
        val cw = if (turn) CARD_H else CARD_W
        val ch = if (turn) CARD_W else CARD_H
        val c = minOf(columns, ((s.width - 6) / cw).toInt().coerceAtLeast(1))
        val r = minOf(rows, ((s.height - 6) / ch).toInt().coerceAtLeast(1))
        val gx = minOf(8f, (s.width - c * cw) / (c + 1))
        val gy = minOf(8f, (s.height - 14 - r * ch) / (r + 1))
        val left = (s.width - c * cw - (c - 1) * gx) / 2
        for (i in 0 until c * r) b.photo(role(i), Box(left + i % c * (cw + gx), 8f + i / c * (ch + gy), cw, ch), PhotoShape.BOX, cut = true)
        b.text("Line at the bottom", "", Box(8f, s.height - 14f, s.width - 16, 9f), TextLook(Face.INTER_BOLD, 4f, Paint(Tint.BLACK), wrap = false))
        Design(label, s.width, s.height, listOf(b.page(Paint(Tint.WHITE))))
    }

    val ALL: List<Template> = listOf(
        sheet("card-rc-aadhaar", "RC and Aadhaar", *pairs("RC book, front", "RC book, back", "Aadhaar, front", "Aadhaar, back", from = 0.12f, step = 0.33f)),
        sheet("card-aadhaar-pan", "Aadhaar and PAN", *pairs("Aadhaar, front", "Aadhaar, back", "PAN card", from = 0.12f, step = 0.33f)),
        sheet("card-rc-aadhaar-pan", "RC, Aadhaar, PAN", *pairs("RC book, front", "RC book, back", "Aadhaar, front", "Aadhaar, back", "PAN card", from = 0.06f, step = 0.30f)),
        sheet("card-everything", "RC, Aadhaar, PAN, licence", *pairs("RC book, front", "RC book, back", "Aadhaar, front", "Aadhaar, back", "PAN card", "Driving licence", from = 0.06f, step = 0.30f)),
        sheet("card-photo-papers", "Photo, Aadhaar, PAN", Slot("Passport photo", 0.40f, 0.01f, 0.20f, 0.18f), *pairs("Aadhaar, front", "Aadhaar, back", "PAN card", from = 0.24f, step = 0.30f)),
        sheet("card-mediclaim", "Mediclaim cards", *Array(8) { i -> Slot("Mediclaim card ${i + 1}", if (i % 2 == 0) 0f else 0.51f, i / 2 * 0.253f, 0.49f, 0.235f) }),
        sheet("card-large", "Front and back, large", Slot("Front", 0.09f, 0.02f, 0.82f, 0.455f), Slot("Back", 0.09f, 0.525f, 0.82f, 0.455f)),
        sheet("card-two", "Large card and a second one", Slot("Card 1, front", 0.13f, 0f, 0.74f, 0.36f), Slot("Card 1, back", 0.13f, 0.375f, 0.74f, 0.36f), Slot("Card 2, front", 0f, 0.76f, 0.49f, 0.235f), Slot("Card 2, back", 0.51f, 0.76f, 0.49f, 0.235f)),
        sheet("card-pairs", "Two cards, front and back", Slot("Card 1, front", 0f, 0f, 0.49f, 0.235f), Slot("Card 1, back", 0.51f, 0f, 0.49f, 0.235f), Slot("Card 2, front", 0f, 0.255f, 0.49f, 0.235f), Slot("Card 2, back", 0.51f, 0.255f, 0.49f, 0.235f)),
        sheet("card-four", "Four cards, front and back", *Array(8) { i -> Slot("Card ${i / 2 + 1}, ${if (i % 2 == 0) "front" else "back"}", if (i % 2 == 0) 0f else 0.51f, i / 2 * 0.253f, 0.49f, 0.235f) }),
        real("card-real", "Front and back, real size", 1, 2) { if (it == 0) "Front" else "Back" },
        real("card-fill", "Same card many times", 2, 4) { if (it % 2 == 0) "Front" else "Back" },
        sheet("card-letter", "Letter with two cards", Slot("Letter", 0.06f, 0f, 0.88f, 0.73f), Slot("Card, front", 0f, 0.76f, 0.49f, 0.235f), Slot("Card, back", 0.51f, 0.76f, 0.49f, 0.235f)),
        sheet("card-book", "Bank book or open booklet", Slot("Page", 0f, 0f, 1f, 0.49f)),
        sheet("card-halves", "Two papers on one page", Slot("Paper 1", 0f, 0f, 1f, 0.49f), Slot("Paper 2", 0f, 0.51f, 1f, 0.49f)),
        sheet("card-page", "One paper, whole page", Slot("Paper", 0f, 0f, 1f, 1f)),
    )
}

/** A photo size that an office asks for. */
data class PassSize(val label: String, val width: Float, val height: Float, val hint: String = "")

/** Sheets with the same photo many times, ready to cut. */
object Passports {
    val SIZES = listOf(
        PassSize("India passport", 35f, 45f, "35 \u00D7 45 mm"), PassSize("Stamp size", 20f, 25f, "20 \u00D7 25 mm"), PassSize("PAN card", 25f, 35f, "25 \u00D7 35 mm"), PassSize("Visa 2 \u00D7 2 in", 50.8f, 50.8f, "51 \u00D7 51 mm"),
        PassSize("Exam form", 35f, 35f, "35 \u00D7 35 mm"), PassSize("School card", 30f, 40f, "30 \u00D7 40 mm"), PassSize("Wallet", 50f, 70f, "50 \u00D7 70 mm"),
    )

    /** How many photos fit on [sheet], whichever way round it lies. */
    fun room(size: PassSize, sheet: Sheet, gap: Float = GAP): Int = paper(size, sheet, gap).let { across(it.width, size.width, gap) * across(it.height, size.height, gap) }

    /** The way round in which more photos fit. A card of 4 x 6 inches takes six upright, and eight sideways. */
    private fun paper(size: PassSize, sheet: Sheet, gap: Float): Sheet = listOf(sheet, sheet.turned).maxBy { across(it.width, size.width, gap) * across(it.height, size.height, gap) }

    /** How many pieces of [length] have room next to each other. */
    private fun across(paper: Float, length: Float, gap: Float) = ((paper - 2 * MARGIN + gap) / (length + gap)).toInt().coerceAtLeast(1)

    /** [caption] is printed on a white strip at the foot of each photo, as some exams want the name and the day. */
    fun make(size: PassSize, sheet: Sheet, count: Int, gap: Float = GAP, border: Float = 0f, caption: String = "", photo: String = "", crop: Crop = Crop()): Design {
        val on = paper(size, sheet, gap)
        val columns = across(on.width, size.width, gap)
        val rows = across(on.height, size.height, gap)
        val top = (on.height - rows * size.height - (rows - 1) * gap) / 2
        val pages = (0 until count.coerceAtLeast(1)).chunked(columns * rows).map { part ->
            val b = Board(on.width, on.height)
            val used = minOf(columns, part.size)
            val left = (on.width - used * size.width - (used - 1) * gap) / 2
            part.indices.forEach { i ->
                val x = left + i % columns * (size.width + gap)
                val y = top + i / columns * (size.height + gap)
                b.add(PhotoItem(0, Frame(x, y, size.width, size.height), photo, crop, border = Paint(Tint.WHITE), borderWidth = border, role = "Photo", cutLine = true))
                if (caption.isNotBlank()) {
                    val high = size.height * 0.16f
                    b.form(x, y + size.height - high, size.width, high, Paint(Tint.WHITE))
                    b.text("Name and day", caption, Box(x + 0.5f, y + size.height - high, size.width - 1f, high), TextLook(Face.INTER_BOLD, high * 0.42f, Paint(Tint.BLACK), line = 1.1f))
                }
            }
            b.page(Paint(Tint.WHITE))
        }
        return Design("Photos ${size.label}", on.width, on.height, pages, template = "passport")
    }

    /** Ink printers leave 3 mm of the paper white. */
    private const val MARGIN = 3f
    private const val GAP = 2f
}
