package app.printnest.core.design

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Letters of one width, so that results are easy to foresee. */
private object Ruler : Studio {
    override fun width(text: String, face: Face) = text.length * 0.5f
    override fun aspect(photo: String): Float? = if (photo == "p") 1.5f else null
    override fun code(text: String, shape: CodeShape): Array<BooleanArray>? = if (text.isEmpty()) null else arrayOf(booleanArrayOf(true, true, false), booleanArrayOf(false, true, true))
}

class DesignTest {
    private fun flat(ops: List<Op>): List<Op> = ops.flatMap { if (it is Op.Group) flat(it.ops) else listOf(it) }
    private fun texts(d: Design, page: Int = 0) = flat(Scene(Ruler).page(d, page)).filterIsInstance<Op.Text>()

    @Test fun longNamesShrinkIntoTheirFrame() {
        val look = TextLook(size = 10f, wrap = false)
        val (size, lines) = Scene(Ruler).fitted("A NAME THAT IS MUCH TOO LONG FOR THIS", look, Box(0f, 0f, 60f, 20f))
        assertEquals(1, lines.size)
        assertTrue("$size", size * 37 * 0.5f <= 60.1f && size > 2.9f)
        val (same, _) = Scene(Ruler).fitted("SHORT", look, Box(0f, 0f, 60f, 20f))
        assertEquals(10f, same)
    }

    @Test fun textBreaksBetweenWordsAndKeepsItsLines() {
        val (_, lines) = Scene(Ruler).fitted("one two three\nfour", TextLook(size = 4f), Box(0f, 0f, 15f, 40f))
        assertEquals(listOf("one two", "three", "four"), lines)
    }

    @Test fun everyTemplateDrawsOnEverySheetAndSurvivesSaving() {
        val templates = Memorials.ALL + CardSheets.ALL
        assertEquals(templates.size, templates.map { it.id }.toSet().size)
        for (t in templates) for (sheet in listOf(Sheets.A4, Sheets.CARD_4X6.turned, Sheets.SQUARE, Sheets.STATUS)) {
            val d = t.on(sheet)
            assertTrue(t.id, flat(Scene(Ruler).page(d, 0)).size > 3)
            assertEquals(t.id, d, DesignCodec.read(DesignCodec.write(d)))
            for (item in d.pages[0].items.filterIsInstance<TextItem>()) {
                assertTrue("${t.id} ${item.role} ${item.frame} on ${sheet.label}", item.frame.x >= -0.1f && item.frame.y >= -0.1f && item.frame.x + item.frame.w <= sheet.width + 0.1f && item.frame.y + item.frame.h <= sheet.height + 0.1f)
            }
        }
    }

    @Test fun calendarsHaveEveryDayOfTheYear() {
        for (style in CalendarStyle.entries) for (perPage in listOf(1, 3, 12)) {
            val plan = CalendarPlan(2028, perPage = perPage, notes = Calendars.usualDays(2028))
            val d = Calendars.make(style, plan, if (perPage == 3) Sheets.A4.turned else Sheets.A4)
            assertEquals(12 / perPage, d.pages.size)
            assertEquals((1..12).toList(), d.pages.flatMap { p -> p.items.filterIsInstance<MonthItem>().map { it.month } })
            assertEquals("$style", d, DesignCodec.read(DesignCodec.write(d)))
        }
        val february = Design("", 70f, 70f, listOf(DesignPage(listOf(MonthItem(1, Frame(0f, 0f, 70f, 70f), 2028, 2, MonthLook())))))
        val days = texts(february).mapNotNull { it.text.toIntOrNull() }
        assertEquals((1..29).toList(), days)
        // The first of February 2028 is a Tuesday, so it stands in the third column when weeks begin on Sunday.
        assertEquals(25f, texts(february).first { it.text == "1" }.x)
    }

    @Test fun severalNotesOnOneDayAreAllShown() {
        val notes = listOf(DayNote(3, 5, "Renew policy", 1), DayNote(3, 5, "Pay LIC", 2), DayNote(3, 9, "Only in 2030", 3, year = 2030))
        val month = Design("", 140f, 100f, listOf(DesignPage(listOf(MonthItem(1, Frame(0f, 0f, 140f, 100f), 2027, 3, MonthLook(corner = true))))), notes)
        val shown = texts(month).map { it.text }
        assertTrue(shown.containsAll(listOf("Renew policy", "Pay LIC")))
        assertFalse("Only in 2030" in shown)
        val legend = Design("", 140f, 20f, listOf(DesignPage(listOf(LegendItem(1, Frame(0f, 0f, 140f, 20f), 2027, 3, TextLook(size = 4f))))), notes)
        assertEquals(listOf("5  Renew policy", "5  Pay LIC"), texts(legend).map { it.text })
    }

    @Test fun datesAreRight() {
        assertEquals(5, Days.weekday(2027, 1, 1))
        assertEquals(7, Days.weekday(2026, 12, 27))
        assertEquals(2, Days.weekday(2028, 2, 29))
        assertEquals(3 to 28, Days.easter(2027))
        assertEquals(4 to 16, Days.easter(2028))
        assertEquals(Triple(2027, 3, 1), Days.plus(2027, 2, 26, 3))
        assertEquals(Triple(2026, 12, 30), Days.plus(2027, 1, 1, -2))
    }

    @Test fun aPhotoAlwaysCoversItsFrame() {
        val box = Box(10f, 10f, 40f, 30f)
        for (aspect in listOf(0.4f, 1f, 2.5f)) for (crop in listOf(Crop(), Crop(2f, 3f, -3f), Crop(1.4f, -0.2f, 0.1f))) {
            val p = crop.place(box, aspect)
            assertTrue("$aspect $crop $p", p.x <= box.x + 0.01f && p.y <= box.y + 0.01f && p.right >= box.right - 0.01f && p.bottom >= box.bottom - 0.01f)
            assertEquals(aspect, p.w / p.h, 0.001f)
        }
    }

    /** A photo of exactly the shape of its frame is a hair smaller after rounding. That stopped the drawing of a whole page once. */
    @Test fun roundingNeverStopsAPhoto() {
        for (n in 1..4_000) {
            val box = Box(n * 0.37f, n * 0.11f, 3f + n * 0.0713f, 2f + n * 0.0531f)
            for (zoom in listOf(1f, 1.0000001f, 3f)) for (aspect in listOf(box.w / box.h, 4f / 3, 0.7071f)) {
                val p = Crop(zoom, 0.3f, -0.3f).place(box, aspect)
                assertTrue("$box $aspect $p", p.x <= box.x + 0.01f && p.right >= box.right - 0.01f && p.y <= box.y + 0.01f && p.bottom >= box.bottom - 0.01f)
            }
        }
    }

    @Test fun namesStayClearOfTheWreath() {
        var seen = 0
        for (t in Memorials.ALL) for (sheet in listOf(Sheets.A4.turned, Sheets.CARD_4X6.turned)) {
            val items = t.on(sheet).pages[0].items
            val name = items.filterIsInstance<TextItem>().first { it.role.contains("Name") }.frame
            for (wreath in items.filterIsInstance<ArtItem>().filter { it.art == Ornament.WREATH || it.art == Ornament.LAUREL }) {
                assertTrue("${t.id}: ${name.x} ${wreath.frame}", name.x >= wreath.frame.x + wreath.frame.w - 0.5f)
                seen++
            }
            for (photo in items.filterIsInstance<PhotoItem>()) if (photo.frame.y < name.y + name.h && name.y < photo.frame.y + photo.frame.h) assertTrue(t.id, name.x >= photo.frame.x + photo.frame.w)
        }
        assertTrue("$seen", seen >= 6)
    }

    @Test fun turnedPartsAreFoundWithAFinger() {
        val f = Frame(10f, 10f, 40f, 10f, 90f)
        assertTrue(f.holds(30f, 30f))
        assertFalse(f.holds(12f, 15f))
        assertTrue(f.holds(24f, 15f, 2f))
    }

    @Test fun passportSheetsHoldAsManyAsFit() {
        val passport = Passports.SIZES[0]
        assertEquals(30, Passports.room(passport, Sheets.A4))
        assertEquals("the usual eight on a photo card", 8, Passports.room(passport, Sheets.CARD_4X6))
        for (size in Passports.SIZES) for (paper in listOf(Sheets.CARD_4X6, Sheets.A4, Sheets.PHOTO_5X7, Sheets.A5)) {
            val most = Passports.room(size, paper)
            val d = Passports.make(size, paper, most + 1, photo = "p", caption = "NAME")
            assertEquals("${size.label} on ${paper.label}", listOf(most, 1), d.pages.map { p -> p.items.count { it is PhotoItem } })
            val photos = d.pages[0].items.filterIsInstance<PhotoItem>().map { it.frame }
            for (f in photos) {
                assertEquals(size.width to size.height, f.w to f.h)
                assertTrue("${size.label} on ${paper.label}: $f", f.x > 2.9f && f.y > 2.9f && f.x + f.w < d.width - 2.9f && f.y + f.h < d.height - 2.9f)
            }
            for (a in photos) for (b in photos) assertTrue(a === b || a.x + a.w <= b.x || b.x + b.w <= a.x || a.y + a.h <= b.y || b.y + b.h <= a.y)
        }
    }

    @Test fun copiesChangeTogetherUntilTheyAreSetApart() {
        val sheet = Passports.make(Passports.SIZES[0], Sheets.CARD_4X6, 8, photo = "a", caption = "ASHA")
        fun texts(d: Design) = d.pages.flatMap { it.items }.filterIsInstance<TextItem>().map { it.text }
        fun photos(d: Design) = d.pages.flatMap { it.items }.filterIsInstance<PhotoItem>()
        val text = sheet.pages[0].items.filterIsInstance<TextItem>()[2]
        assertEquals(List(8) { "SUNIL" }, texts(sheet.edit(0, text.copy(text = "SUNIL"))))
        val photo = sheet.pages[0].items.filterIsInstance<PhotoItem>()[3]
        val framed = photos(sheet.edit(0, photo.copy(borderWidth = 2f, frame = photo.frame.moved(1f, 0f))))
        assertEquals(List(8) { 2f }, framed.map { it.borderWidth })
        assertEquals("only one was moved", 1, framed.zip(photos(sheet)).count { (now, before) -> now.frame != before.frame })
        val apart = sheet.inStep(false)
        assertEquals(1, photos(apart.edit(0, photo.copy(photo = "b"))).count { it.photo == "b" })
        assertTrue(apart.hasCopies && !apart.inStep && apart.inStep(true) == sheet)
        val card = Memorials.ALL[0].on(Sheets.CARD_4X6)
        assertFalse(card.hasCopies || card.inStep(false).inStep)
    }

    @Test fun addressesGetAPageEach() {
        val d = Post.make("ME", listOf("A\nB", "C"), PostStyle.STRIPE, Sheets.DL.turned)
        assertEquals(2, d.pages.size)
        assertTrue(texts(d, 1).any { it.text == "C" })
        assertEquals(2, Post.labels(List(15) { "x$it" }, 2, 7, Sheets.A4).pages.size)
    }

    @Test fun svgFilesAreCompleteAndUseAPointInNumbers() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            val d = Memorials.ALL.first().on(Sheets.CARD_4X6).let { x -> x.edit(0) { p -> p.copy(items = p.items.map { if (it is PhotoItem) it.copy(photo = "p") else if (it is TextItem) it.copy(text = "a < b & c") else it }) } }
            val svg = SvgWriter({ SvgPhoto(1.5f, "QUJD") }, { "Rk9OVA==" }).write(d.width, d.height, Scene(Ruler).page(d, 0))
            assertTrue(svg.startsWith("<svg xmlns=") && svg.endsWith("</svg>"))
            assertTrue("a &lt; b &amp; c" in svg && "data:image/jpeg;base64,QUJD" in svg && "@font-face" in svg)
            assertNull(Regex("\\d,\\d").find(svg.replace(Regex("base64,"), "")))
            assertNotNull(javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(svg.byteInputStream()))
            val used = Regex("url\\(#(\\w+)\\)").findAll(svg).map { it.groupValues[1] }.toSet()
            val made = Regex("id=\"(\\w+)\"").findAll(svg).map { it.groupValues[1] }.toList()
            assertEquals(used, made.toSet())
            assertEquals(made.size, made.toSet().size)
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test fun ornamentsAndGuidesAreTheSameEachTime() {
        val box = Box(0f, 0f, 100f, 70f)
        for (o in Ornament.entries) {
            assertTrue(o.name, o.draw(box).isNotEmpty())
            assertEquals(o.name, o.draw(box), o.draw(box))
        }
        for (g in Guide.entries) for (t in listOf(0f, 0.3f, 0.66f, 1f)) assertTrue(g.name, g.draw(t).isNotEmpty())
    }

    @Test fun jsonKeepsWhatItIsGiven() {
        val value = mapOf("a" to listOf(1.0, -2.5, true, null, "x\"\\\n\u0D05"), "b" to emptyMap<String, Any>())
        assertEquals(value, Json.read(Json.write(value)))
        for (bad in listOf("", "{", "[1,", "{\"a\"}", "tru", "\"abc", "[1] x", "{\"a\":\"\\u12\"}")) assertNull(bad, Bag.of(bad))
        assertNull(DesignCodec.read("{\"w\":10,\"h\":10,\"pages\":[]}"))
    }
}
