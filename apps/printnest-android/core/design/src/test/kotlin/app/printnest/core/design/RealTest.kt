package app.printnest.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class RealTest {
    /** A frame 40 dots thick around an oval or a square opening. */
    private fun frame(w: Int, h: Int, oval: Boolean): (Int, Int) -> Boolean = { x, y ->
        val dx = (x - w / 2f) / (w / 2f - 40)
        val dy = (y - h / 2f) / (h / 2f - 40)
        if (oval) dx * dx + dy * dy >= 1 else abs(dx) >= 1 || abs(dy) >= 1
    }

    @Test fun theOpeningOfAFrameIsFound() {
        val oval = checkNotNull(Rim.find("a", 400, 500, solid = frame(400, 500, oval = true)))
        assertEquals(0.1f, oval.open.x, 0.01f)
        assertEquals(0.08f, oval.open.y, 0.01f)
        assertEquals(0.8f, oval.open.w, 0.02f)
        assertEquals(0.84f, oval.open.h, 0.02f)
        assertTrue("an oval reaches equally far to all sides", oval.rays.all { it in 970..1030 })
        val square = checkNotNull(Rim.find("b", 400, 500, solid = frame(400, 500, oval = false)))
        assertTrue("a square reaches further into its corners", square.rays.max() > 1350 && square.rays.min() in 970..1030)
        assertNull("a picture without a hole is no frame", Rim.find("c", 400, 500) { _, _ -> true })
        assertNull("without anything around it neither", Rim.find("d", 400, 500) { _, _ -> false })
    }

    @Test fun theFrameLiesAroundThePhoto() {
        val rim = Rim("x", 0.8f, Box(0.2f, 0.1f, 0.6f, 0.8f), List(96) { 1000 })
        val all = rim.around(Box(50f, 60f, 60f, 80f))
        assertTrue("$all", abs(all.x - 30f) < 0.01f && abs(all.y - 50f) < 0.01f && abs(all.w - 100f) < 0.01f && abs(all.h - 100f) < 0.01f)
        val shape = rim.opening(Box(50f, 60f, 60f, 80f), 0f)
        val points = shape.steps.mapNotNull { (it as? Shape.Line)?.p ?: (it as? Shape.Move)?.p }
        assertEquals(50f, points.minOf { it.x }, 0.1f)
        assertEquals(140f, points.maxOf { it.y }, 0.1f)
    }

    @Test fun everyFrameOfTheAppHasAnOpening() {
        val frames = Reals.kind(RealKind.FRAME)
        assertTrue(frames.size >= 20)
        for (f in frames) {
            val rim = checkNotNull(f.rim) { f.id }
            assertEquals(f.id, 96, rim.rays.size)
            assertTrue(f.id, rim.open.x > 0 && rim.open.y > 0 && rim.open.right < 1 && rim.open.bottom < 1 && rim.open.w > 0.4f && rim.open.h > 0.4f)
        }
        assertEquals("names are used once", Reals.ALL.size, Reals.ALL.map { it.id }.toSet().size)
        assertTrue(Reals.ALL.filter { it.kind != RealKind.FRAME }.all { it.rim == null })
    }

    @Test fun realPicturesAreKeptWithTheDesign() {
        val own = Rim("photo-1.png", 0.75f, Box(0.1f, 0.2f, 0.7f, 0.6f), List(48) { 900 + it })
        val page = DesignPage(
            listOf(
                PhotoItem(1, Frame(10f, 20f, 60f, 80f), "photo-2.jpg", rim = checkNotNull(Reals.of("ring-gold")).rim), PhotoItem(2, Frame(10f, 20f, 60f, 80f), rim = own), PictureItem(3, Frame(0f, 0f, 90f, 50f, 12f), "real:swag-red", flip = true, hue = 40, role = "Flowers", opacity = 0.8f),
                PictureItem(4, Frame(0f, 0f, 210f, 297f), "real:sky", cover = true, fixed = true), TextItem(5, Frame(0f, 0f, 90f, 50f), "Name", TextLook(effect = TextEffect.LIFT, effectColor = Tint.of(0x112233))),
            ),
        )
        val design = Design("Card", 210f, 297f, listOf(page))
        assertEquals(design, DesignCodec.read(DesignCodec.write(design)))
        assertEquals("only the user's own files count", setOf("photo-1.png", "photo-2.jpg"), design.photos)
    }

    @Test fun aDesignWithAPictureThatIsNotThereAnyMoreStillOpens() {
        val design = Design("Card", 210f, 297f, listOf(DesignPage(listOf(PictureItem(1, Frame(0f, 0f, 10f, 10f), "real:never-made"), TextItem(2, Frame(0f, 0f, 9f, 5f), "Name", TextLook())))))
        assertEquals(listOf(2), DesignCodec.read(DesignCodec.write(design))?.pages?.single()?.items?.map { it.id })
    }

    private object Plain : Studio {
        override fun width(text: String, face: Face) = text.length * 0.6f
        override fun aspect(photo: String): Float? = Reals.of(photo)?.ratio
        override fun code(text: String, shape: CodeShape): Array<BooleanArray>? = null
    }

    @Test fun everyRealCardWorksOnEveryPaper() {
        assertTrue(Tributes.ALL.size >= 25)
        assertEquals(Tributes.ALL.size, (Tributes.ALL + Memorials.ALL).map { it.id }.toSet().size - Memorials.ALL.size)
        for (t in Tributes.ALL) for (s in Sheets.CARDS.flatMap { listOf(it, it.turned) }) {
            val d = t.on(s)
            val items = d.pages.single().items
            assertTrue("${t.id} on ${s.label} has a place for a photo", items.any { it is PhotoItem })
            for (i in items.filter { it is TextItem || it is PhotoItem }) {
                val f = i.frame
                assertTrue("${t.id} on ${s.label}: ${i.role} at $f", f.x >= -0.01f && f.y >= -0.01f && f.x + f.w <= s.width + 0.01f && f.y + f.h <= s.height + 0.01f)
            }
            for (i in items.filterIsInstance<PictureItem>()) assertNotNull("${t.id}: ${i.picture}", Reals.of(i.picture))
            assertTrue(Scene(Plain).page(d, 0).size >= items.size)
        }
    }

    /** The light around a flame needs room in the picture. The candle itself has to stand as high and as deep as it was meant to. */
    @Test fun candlesStandOnTheirFeet() {
        val card = Tributes.ALL.first { it.id == "real-marble" }.on(Sheets.A4).pages.single().items
        val rim = card.filterIsInstance<PhotoItem>().single().let { checkNotNull(it.rim).around(Box(it.frame.x, it.frame.y, it.frame.w, it.frame.h)) }
        val candles = card.filterIsInstance<PictureItem>().filter { it.picture == "real:candle" }
        assertEquals(2, candles.size)
        val real = checkNotNull(Reals.of("candle"))
        assertTrue("the picture is larger than the candle", real.body in 0.8f..0.9f)
        for (c in candles) {
            val tall = c.frame.h * real.body
            assertEquals("half as high as the frame", rim.h * 0.5f, tall, 0.5f)
            assertEquals("on one line with it", rim.bottom - rim.h * 0.02f, c.frame.y + c.frame.h / 2 + tall / 2, 0.5f)
        }
        assertEquals("other things have no light", 1f, checkNotNull(Reals.of("cross-gold")).body, 0f)
    }

    /** Leaves once reached into the dates, and the second ring into the first name. */
    @Test fun onAWideCardTheWordsStandBesideThePhoto() {
        val words = setOf("Title", "Name and age", "House and place", "Dates")
        for (t in Tributes.ALL) for (s in Sheets.CARDS.flatMap { listOf(it, it.turned) }.filter { it.width > it.height * 1.18f }) {
            val items = t.on(s).pages.single().items
            val left = items.filter { it is TextItem && it.role in words }.minOf { it.frame.x }
            // Where the photo goes over into the dark, a veil lies between it and the words.
            val things = items.filter { (it is PictureItem && !it.cover) || (it is PhotoItem && it.rim == null && t.id != "real-photo") }
            for (i in things) assertTrue("${t.id} on ${s.label}: ${(i as? PictureItem)?.picture ?: i.role} reaches ${i.frame.x + i.frame.w}, the words begin at $left", i.frame.x + i.frame.w <= left + s.width * 0.004f)
            for (i in items.filterIsInstance<PhotoItem>()) i.rim?.let { rim -> assertTrue("${t.id} on ${s.label}: the frame reaches into the words", rim.around(i.frame.box).right <= left + 0.01f) }
        }
    }

    @Test fun papersFindTheirPlaces() {
        val sheet = CardSheets.ALL.first { it.id == "card-rc-aadhaar-pan" }.on(Sheets.A4)
        val (full, left) = sheet.placed(listOf("PAN card" to "p", "RC book, front" to "r1", "Aadhaar, back" to "a2", "Bank book" to "b"))
        assertEquals(listOf("b"), left)
        val by = full.pages.single().items.filterIsInstance<PhotoItem>().associate { it.role to it.photo }
        assertEquals("p", by["PAN card"])
        assertEquals("r1", by["RC book, front"])
        assertEquals("", by["RC book, back"])
        val (cards, none) = CardSheets.ALL.first { it.id == "card-mediclaim" }.on(Sheets.A4).placed(List(3) { "Mediclaim card" to "m$it" })
        assertEquals(emptyList<String>(), none)
        assertEquals(listOf("m0", "m1", "m2"), cards.pages.single().items.filterIsInstance<PhotoItem>().map { it.photo }.filter { it.isNotEmpty() })
    }

    @Test fun picturesFlowOverThePages() {
        val d = CardSheets.flow(List(9) { "p$it" to if (it % 3 == 0) 0.7f else 1.58f }, Sheets.A4, 2)
        assertEquals(9, d.pages.sumOf { it.items.size })
        for (p in d.pages) for (i in p.items) assertTrue(i.frame.x >= 7.9f && i.frame.y >= 7.9f && i.frame.x + i.frame.w <= 202.1f && i.frame.y + i.frame.h <= 289.1f)
        val real = CardSheets.flow(List(4) { "p$it" to 1.585f }, Sheets.A4, 2, real = true).pages.single().items
        assertTrue(real.all { abs(it.frame.w - 85.6f) < 0.01f && abs(it.frame.h - 54f) < 0.1f })
    }

    @Test fun partsChangeTheirHeight() {
        val page = DesignPage(listOf(1, 2, 3).map { FormItem(it, Frame(0f, 0f, 1f, 1f)) })
        assertEquals(listOf(2, 3, 1), page.layered(1, 9).items.map { it.id })
        assertEquals(listOf(3, 1, 2), page.layered(3, 0).items.map { it.id })
        assertEquals(listOf(1, 2, 3), page.layered(7, 0).items.map { it.id })
        assertTrue(page.items[0].locked(true).fixed && page.items[0].faded(0.3f).opacity == 0.3f)
    }

    @Test fun aStyleLeavesTypefaceAndSizeAlone() {
        val look = TextLook(Face.DYUTHI, 12f, align = Side.END)
        for (s in TextStyles.ALL) {
            val styled = s.on(look)
            assertTrue(s.label, styled.face == Face.DYUTHI && styled.size == 12f && styled.align == Side.END && s.isOn(styled))
            assertEquals(s.label, 1, TextStyles.ALL.count { it.isOn(styled) })
        }
    }

    @Test fun effectsLieBelowTheLetters() {
        for (e in TextEffect.entries) {
            val design = Design("", 100f, 100f, listOf(DesignPage(listOf(TextItem(1, Frame(0f, 0f, 90f, 60f), "One\nTwo", TextLook(size = 10f, effect = e))))))
            val texts = (Scene(Plain).page(design, 0)[1] as Op.Group).ops.filterIsInstance<Op.Text>()
            assertEquals(e.name, listOf("One", "Two"), texts.takeLast(2).map { it.text })
            assertEquals(e.name, e == TextEffect.NONE, texts.size == 2)
        }
    }
}
