package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class PhotoPagesTest {
    private val mm = POINTS_PER_MM

    /** Nothing cropped, nothing overlaps, everything inside the margins, and the gap is kept. */
    private fun check(ratios: List<Float>, setup: PhotoSetup, whole: Boolean = true): PhotoArrangement {
        val a = PhotoLayout.arrange(ratios, setup)
        assertEquals(ratios.size, a.places.size)
        val margin = setup.marginMm * mm
        a.places.forEachIndexed { i, p ->
            assertTrue("$setup", p.left >= margin - 0.1f && p.top >= margin - 0.1f && p.right <= a.sheet.width - margin + 0.1f && p.bottom <= a.sheet.height - margin + 0.1f)
            assertTrue(p.page in 0 until a.pageCount)
            if (whole) {
                val expected = if (i in a.turned) 1 / ratios[i] else ratios[i]
                assertEquals("photo $i keeps its shape", expected, p.width / p.height, expected * 0.002f)
            }
            for (o in a.places.drop(i + 1).filter { it.page == p.page }) {
                val dx = maxOf(o.left - p.right, p.left - o.right)
                val dy = maxOf(o.top - p.bottom, p.top - o.bottom)
                assertTrue("the gap is kept: $dx $dy", maxOf(dx, dy) >= setup.gapMm * mm - 0.1f)
            }
        }
        return a
    }

    /** The collage of the first version left wide white gaps, or cut the photos when they were told to fill. */
    @Test fun photosStandSideBySideWithoutCropping() {
        // Two portrait and two landscape photos, as in the picture that the user sent.
        val setup = PhotoSetup(gapMm = 2f)
        val a = check(listOf(0.75f, 0.75f, 1.5f, 1.5f), setup)
        assertEquals(1, a.pageCount)
        val lines = a.places.groupBy { (it.top * 10).toInt() }.values
        val used = a.places.sumOf { (it.width * it.height).toDouble() } / (a.sheet.width * a.sheet.height)
        assertTrue("most of the page is used, it was ${"%.2f".format(used)}", used > 0.6)
        for (line in lines.filter { it.size > 1 }) {
            val sorted = line.sortedBy { it.left }
            sorted.zipWithNext().forEach { (l, r) -> assertEquals("only the gap is between neighbours", setup.gapMm * mm, r.left - l.right, 0.05f) }
        }
    }

    private fun used(a: PhotoArrangement) = a.places.sumOf { (it.width * it.height).toDouble() } / (a.sheet.width * a.sheet.height)

    /** With rows alone, two upright and two wide photos of different shapes left a third of the paper white. */
    @Test fun mixedPhotosFillThePageLikeAMosaic() {
        val a = check(listOf(0.75f, 4 / 3f, 0.75f, 16 / 9f), PhotoSetup())
        assertTrue("used ${"%.2f".format(used(a))}", used(a) > 0.85)
        val random = Random(9)
        val average = List(60) { used(check(List(random.nextInt(3, 7)) { listOf(0.75f, 4 / 3f, 9 / 16f, 16 / 9f, 1f).random(random) }, PhotoSetup())) }.average()
        println("average use of the page: ${"%.3f".format(average)}")
        assertTrue("average $average", average > 0.76)
    }

    /** Photos must not jump around while a finger is on the slider for the spaces. */
    @Test fun photosKeepTheirPlacesWhileTheSpacesChange() {
        val ratios = listOf(0.75f, 4 / 3f, 0.75f, 16 / 9f, 1f)
        fun order(a: PhotoArrangement) = a.places.indices.flatMap { i -> a.places.indices.map { j -> a.places[i].let { p -> a.places[j].let { o -> Pair(o.left >= p.right - 1, o.top >= p.bottom - 1) } } } }
        val first = order(check(ratios, PhotoSetup(landscape = false, gapMm = 0f, marginMm = 0f)))
        for (gap in 1..12) for (margin in listOf(0, 5, 12)) assertEquals("space $gap, margin $margin", first, order(check(ratios, PhotoSetup(landscape = false, gapMm = gap.toFloat(), marginMm = margin.toFloat()))))
    }

    /** The user can ask for another arrangement. Each one looks different, and the photos stay whole in all of them. */
    @Test fun otherArrangementsAreOffered() {
        val ratios = listOf(0.75f, 0.75f, 4 / 3f, 4 / 3f)
        val all = (0..3).map { check(ratios, PhotoSetup(variant = it)) }
        assertEquals("the paper does not turn", 1, all.map { it.sheet }.distinct().size)
        assertEquals(4, all.map { a -> a.places.map { (it.width / 20).toInt() } }.distinct().size)
        assertTrue("the second one covers the most paper", all.all { used(it) <= used(all[1]) + 0.001 } && used(all[1]) > 0.8)
        check(ratios, PhotoSetup(variant = 1000))
        check(listOf(1.5f), PhotoSetup(variant = 3))
        assertTrue("two photos can stand beside or above each other", (0..1).map { v -> check(listOf(1f, 1.1f), PhotoSetup(variant = v, landscape = false)).places.let { it[1].left > it[0].right } }.toSet().size == 2)
    }

    @Test fun theMosaicIsFoundQuickly() {
        PhotoLayout.arrange(List(12) { 1f + it / 20f }, PhotoSetup(perPage = 12))
        val start = System.nanoTime()
        repeat(10) { n -> PhotoLayout.arrange(List(12) { 0.6f + (it * 7 + n) % 12 / 9f }, PhotoSetup(perPage = 12)) }
        val ms = (System.nanoTime() - start) / 10_000_000
        println("twelve photos take $ms ms")
        assertTrue("$ms ms", ms < 400)
    }

    @Test fun everyMixOfPhotosFits() {
        val random = Random(4)
        repeat(300) {
            val ratios = List(random.nextInt(1, 26)) { listOf(0.56f, 0.67f, 0.75f, 1f, 1.33f, 1.5f, 1.78f, 0.3f, 3f).random(random) }
            val setup = PhotoSetup(
                paper = listOf(Papers.A4, Papers.PHOTO_4X6, Papers.LEGAL, Papers.PHOTO_L).random(random), landscape = listOf(null, true, false).random(random), marginMm = random.nextInt(0, 16).toFloat(),
                gapMm = random.nextInt(0, 11).toFloat(), perPage = listOf(0, 0, 1, 2, 3, 6, 9).random(random), arrange = listOf(Arrange.ROWS, Arrange.GRID).random(random), variant = random.nextInt(0, 9), turnToFit = random.nextBoolean(),
            )
            check(ratios, setup)
        }
    }

    @Test fun photosAreSpreadEvenly() {
        assertEquals(listOf(4, 3), PhotoLayout.split(7, PhotoSetup()))
        assertEquals(listOf(6), PhotoLayout.split(6, PhotoSetup()))
        assertEquals("a number that the user picks is taken literally", listOf(4, 3), PhotoLayout.split(7, PhotoSetup(perPage = 4)))
        assertEquals(listOf(2, 2, 1), PhotoLayout.split(5, PhotoSetup(perPage = 2)))
        assertEquals(6, PhotoLayout.usualCount(Papers.A4))
        assertEquals(2, PhotoLayout.usualCount(Papers.PHOTO_4X6))
        val a = check(listOf(1.5f, 1.5f, 1.5f), PhotoSetup(perPage = 2))
        assertTrue("a single photo on the last page is not blown up", a.places[2].width <= a.places[0].width * 1.02f)
    }

    @Test fun boxesCanBeFilled() {
        val a = check(listOf(0.75f, 1.5f, 1f, 1.33f), PhotoSetup(arrange = Arrange.GRID, fillBoxes = true, perPage = 4), whole = false)
        assertEquals("all boxes are the same", 1, a.places.map { (it.width * 10).toInt() to (it.height * 10).toInt() }.distinct().size)
        val part = CropBox().shapedTo(a.places[0].width / a.places[0].height, 0.75f)
        assertEquals(a.places[0].width / a.places[0].height, part.width / part.height * 0.75f, 0.001f)
        assertTrue("the middle stays", abs((part.left + part.right) / 2 - 0.5f) < 0.001f && abs((part.top + part.bottom) / 2 - 0.5f) < 0.001f)
    }

    @Test fun exactSizesAreExact() {
        // Passport photos on a 4 x 6 card, and 10 x 15 cm photos on A4.
        val pass = check(List(8) { 35 / 45f }, PhotoSetup(paper = Papers.PHOTO_4X6, arrange = Arrange.SIZE, sizeMm = 35f to 45f, marginMm = 3f, gapMm = 2f))
        assertEquals(1, pass.pageCount)
        pass.places.forEach { assertEquals(45f * mm, maxOf(it.width, it.height), 0.01f) }
        val two = check(listOf(2 / 3f, 1.5f), PhotoSetup(arrange = Arrange.SIZE, marginMm = 3f, gapMm = 0f))
        assertEquals("both fit on one A4 page", 1, two.pageCount)
        assertEquals("the one that lies the other way is turned", 1, two.turned.size)
        two.places.forEach { assertEquals(152.4f * mm, maxOf(it.width, it.height), 0.05f) }
        val big = check(listOf(1f), PhotoSetup(paper = Papers.PHOTO_L, arrange = Arrange.SIZE, sizeMm = 200f to 250f))
        assertTrue("too large a size is limited by the page", big.places[0].width < big.sheet.width)
    }

    @Test fun turningPhotosMakesThemLarger() {
        val portrait = List(4) { 0.5f }
        val plain = PhotoLayout.arrange(portrait, PhotoSetup(landscape = true, perPage = 1))
        val turned = PhotoLayout.arrange(portrait, PhotoSetup(landscape = true, perPage = 1, turnToFit = true))
        assertEquals(setOf(0, 1, 2, 3), turned.turned)
        assertTrue(turned.places[0].width * turned.places[0].height > plain.places[0].width * plain.places[0].height * 1.5f)
    }

    @Test fun editsKeepTrackOfTheShape() {
        val file = 1.5f
        val crop = PhotoEdit(crop = CropBox(0f, 0f, 0.5f, 1f))
        assertEquals(0.75f, crop.ratio(file), 0.001f)
        assertEquals(1 / 0.75f, crop.turnedRight().ratio(file), 0.001f)
        assertEquals("four turns are none", crop, crop.turnedRight().turnedRight().turnedRight().turnedRight())
        assertEquals(crop, crop.mirrored().mirrored())
        assertEquals(CropBox(0f, 0f, 1f, 0.5f), crop.turnedRight().crop)
        val square = CropBox().shapedTo(1f, file)
        assertEquals(1f, square.width * file / square.height, 0.001f)
    }

    @Test fun theCropFrameFollowsTheFinger() {
        val whole = CropBox()
        assertEquals(CropBox(0.2f, 0f, 1f, 1f), whole.dragged(-1, 0, 0.2f, 0.7f))
        assertEquals("it cannot leave the photo", CropBox(0f, 0f, 1f, 1f), whole.dragged(1, 1, 0.4f, 0.4f))
        assertTrue("and never closes", whole.dragged(-1, -1, 5f, 5f).let { it.width > 0.05f && it.height > 0.05f })
        // A square on a picture of a very long chat is a thin strip. Pulling its edges at the end of the picture must not stop the app.
        val strip = CropBox().shapedTo(1f, 0.036f)
        val up = strip.dragged(0, 0, 0f, -1f)
        val down = strip.dragged(0, 0, 0f, 1f)
        for (step in listOf(-0.2f, -0.01f, 0f, 0.01f, 0.2f)) for (side in -1..1) for (b in listOf(strip, up, down)) {
            val pulled = b.dragged(0, side, step, step).dragged(side, side, step, step)
            assertTrue("$pulled", pulled.left >= 0 && pulled.top >= 0 && pulled.right <= 1 && pulled.bottom <= 1 && pulled.height > 0)
        }
        val part = CropBox(0.2f, 0.2f, 0.6f, 0.6f)
        assertEquals("moving keeps the size and stops at the edge", CropBox(0.6f, 0f, 1f, 0.4f).toString(), part.dragged(0, 0, 0.9f, -0.9f).let { b -> CropBox(r(b.left), r(b.top), r(b.right), r(b.bottom)) }.toString())
        for (sx in listOf(-1, 1)) for (sy in listOf(-1, 1)) for (step in listOf(-0.9f, -0.1f, 0.05f, 0.9f)) {
            val box = part.dragged(sx, sy, step * sx, step * sy, locked = 1f)
            assertEquals("a locked shape is kept", 1f, box.width / box.height, 0.001f)
            assertEquals("the other corner stays", if (sx > 0) part.left else part.right, if (sx > 0) box.left else box.right, 0.0001f)
            assertTrue(box.left >= -0.0001f && box.top >= -0.0001f && box.right <= 1.0001f && box.bottom <= 1.0001f)
        }
    }

    private fun r(v: Float) = Math.round(v * 1000) / 1000f

    /** Follows the corners of a photo file of 400 x 200 pixels through every edit. */
    @Test fun editsMoveThePixelsToTheRightPlace() {
        fun corner(e: PhotoEdit, x: Float, y: Float): Pair<Int, Int> {
            val ratio = e.ratio(2f)
            val t = e.transform(400, 200, 100f * ratio, 100f)
            return Math.round(t.mapX(x, y) / ratio) to Math.round(t.mapY(x, y))
        }
        val plain = PhotoEdit()
        assertEquals(-50 to -50, corner(plain, 0f, 0f))
        assertEquals(50 to 50, corner(plain, 400f, 200f))
        assertEquals("a turn to the right brings the top left corner to the top right", 50 to -50, corner(plain.turnedRight(), 0f, 0f))
        assertEquals("mirroring swaps left and right", 50 to -50, corner(plain.mirrored(), 0f, 0f))
        assertEquals("what is seen is mirrored, also after a turn", -50 to -50, corner(plain.turnedRight().mirrored(), 0f, 0f))
        assertEquals("and a mirrored photo still turns to the right", 50 to 50, corner(plain.mirrored().turnedRight(), 0f, 0f))
        val rightHalf = PhotoEdit(crop = CropBox(0.5f, 0f, 1f, 1f))
        assertEquals(-50 to -50, corner(rightHalf, 200f, 0f))
        assertEquals("the crop turns with the photo", 50 to -50, corner(rightHalf.turnedRight(), 200f, 0f))
        assertEquals("and is mirrored with it", 50 to -50, corner(rightHalf.mirrored(), 200f, 0f))
    }

    /** No white wedge may show in the corners of a photo that was straightened. */
    @Test fun straightenedPhotosFillTheirBox() {
        for (tilt in listOf(-15f, -3f, 7f, 15f)) for ((w, h) in listOf(400 to 200, 200 to 400, 300 to 300)) for (turns in 0..1) {
            val e = PhotoEdit(tilt = tilt, turns = turns)
            val ratio = e.ratio(w / h.toFloat())
            val t = e.transform(w, h, 100f * ratio, 100f)
            val det = t.a * t.d - t.b * t.c
            for (cx in listOf(-50f * ratio, 50f * ratio)) for (cy in listOf(-50f, 50f)) {
                val x = (t.d * (cx - t.tx) - t.c * (cy - t.ty)) / det
                val y = (t.a * (cy - t.ty) - t.b * (cx - t.tx)) / det
                assertTrue("corner lies inside the photo: $x $y of $w $h at $tilt", x >= -0.01f && x <= w + 0.01f && y >= -0.01f && y <= h + 0.01f)
            }
        }
    }

    @Test fun resizingKeepsTheOppositeCornerAndTheShape() {
        for (angle in listOf(0f, 30f, 90f, 200f)) for (cx in listOf(-1, 1)) for (cy in listOf(-1, 1)) {
            val p = Place(0, 300f, 400f, 120f, 80f, angle)
            val before = p.toPaper(-cx * 60f, -cy * 40f)
            val target = p.toPaper(cx * 90f, cy * 60f)
            val q = p.resized(cx, cy, target.first, target.second)
            val after = q.toPaper(-cx * q.width / 2, -cy * q.height / 2)
            assertEquals(before.first, after.first, 0.01f)
            assertEquals(before.second, after.second, 0.01f)
            assertEquals(150f, q.width, 0.05f)
            assertEquals(1.5f, q.width / q.height, 0.001f)
            assertTrue("never smaller than a finger can hold", p.resized(cx, cy, before.first, before.second).height >= Place.LEAST - 0.01f)
        }
    }

    @Test fun findsThePhotoUnderTheFinger() {
        val p = Place(0, 100f, 100f, 100f, 20f, 90f)
        assertTrue(p.contains(100f, 145f))
        assertFalse(p.contains(145f, 100f))
        assertTrue(p.contains(115f, 100f, slack = 6f))
        assertEquals(20f, p.bounds.width, 0.01f)
        assertEquals("the middle stays on the paper", 0f, p.copy(x = -50f).within(SizePt(500f, 500f)).x, 0f)
    }

    @Test fun photosSnapToThePageAndToEachOther() {
        val sheet = SizePt(600f, 800f)
        val other = Place(0, 100f, 100f, 100f, 100f)
        val (p, guides) = Snap.move(Place(0, 208f, 103f, 100f, 100f), listOf(other), sheet, margin = 20f, gap = 6f, reach = 5f)
        assertEquals("next to its neighbour, with the gap between", 156f, p.left, 0.01f)
        assertEquals("level with its neighbour", 50f, p.top, 0.01f)
        assertEquals(2, guides.size)
        val (free, none) = Snap.move(Place(0, 400f, 555f, 90f, 90f), listOf(other), sheet, 20f, 6f, 5f)
        assertEquals(400f, free.x, 0f)
        assertTrue(none.isEmpty())
        val (middle, _) = Snap.move(Place(0, 303f, 555f, 90f, 90f), emptyList(), sheet, 20f, 6f, 5f)
        assertEquals(300f, middle.x, 0f)
        val (alone, _) = Snap.move(Place(1, 208f, 103f, 100f, 100f), listOf(other), sheet, 20f, 6f, 5f)
        assertEquals("photos on other pages do not count", 208f, alone.x, 0f)
        assertEquals(90f, Snap.angle(87.5f), 0f)
        assertEquals(0f, Snap.angle(358f), 0f)
        assertEquals(80f, Snap.angle(80f), 0f)
    }
}
