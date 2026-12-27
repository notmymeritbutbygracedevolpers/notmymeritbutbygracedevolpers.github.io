package app.printnest.render

import app.printnest.render.scan.PageView
import app.printnest.render.scan.carried
import org.junit.Assert.assertEquals
import org.junit.Test

/** What was written on a scanned page has to stay on the same place of the paper when the page is cut or turned. */
class CarryTest {
    private val slanted = Quad(listOf(0.12f, 0.83f, 0.91f, 0.05f), listOf(0.1f, 0.16f, 0.9f, 0.84f))
    private val wide = 1500
    private val high = 2000

    private fun view(quad: Quad, turns: Int) = PageView(quad, turns, wide, high)
    private fun near(expected: Pair<Float, Float>, found: Pair<Float, Float>, what: String) {
        assertEquals("$what x", expected.first, found.first, 0.002f)
        assertEquals("$what y", expected.second, found.second, 0.002f)
    }

    @Test
    fun aCutTurnsWithItsPicture() {
        val q = Quad(listOf(0.1f, 0.9f, 0.9f, 0.1f), listOf(0.2f, 0.2f, 0.7f, 0.7f))
        val t = q.turned()
        listOf(0.3f to 0.1f, 0.8f to 0.1f, 0.8f to 0.9f, 0.3f to 0.9f).forEachIndexed { i, c -> near(c, t.xs[i] to t.ys[i], "corner $i") }
        assertEquals("the whole picture stays the whole picture", Quad.FULL, Quad.FULL.turned())
        for (times in -5..5) (0..3).forEach { i -> near(q.xs[i] to q.ys[i], q.turned(times).turned(-times).let { it.xs[i] to it.ys[i] }, "there and back $times, corner $i") }
    }

    @Test
    fun placesAreFoundAgain() {
        for (turns in 0..3) for (quad in listOf(Quad.FULL, Quad.inset(0.1f), slanted)) {
            val v = view(quad, turns)
            near(0.3f to 0.8f, v.inPicture(0.3f, 0.8f).let { (x, y) -> v.onPage(x, y) }, "turned $turns")
        }
        // The corners of the page are the corners of the cut.
        near(slanted.xs[0] to slanted.ys[0], view(slanted, 0).inPicture(0f, 0f), "upper left")
        near(slanted.xs[2] to slanted.ys[2], view(slanted, 0).inPicture(1f, 1f), "lower right")
        // After a quarter to the right, the lower left corner of the paper is up on the left.
        near(slanted.xs[3] to slanted.ys[3], view(slanted, 1).inPicture(0f, 0f), "upper left of the turned page")
    }

    @Test
    fun aSignatureTurnsWithThePage() {
        val before = view(Quad.FULL, 0)
        val after = view(Quad.FULL, 1)
        val sign = PageMark(1, 0, MarkKind.PICTURE, listOf(0.6f, 0.8f, 0.9f, 0.86f), picture = "a.png")
        val turned = sign.carried(before, after)
        near(1 - 0.83f to 0.75f, (turned.left + turned.right) / 2 to (turned.top + turned.bottom) / 2, "middle")
        assertEquals(90f, turned.angle, 0.1f)
        // Its size on the paper stays: the page is 595 points wide in both cases, but it lies on its side now.
        val scale = wide / high.toFloat()
        assertEquals(0.3f * before.size.width * scale, (turned.right - turned.left) * after.size.width, 0.5f)
        assertEquals(0.06f * before.size.height * scale, (turned.bottom - turned.top) * after.size.height, 0.5f)
        // Four quarters are a whole turn.
        val round = (1..4).fold(sign) { m, i -> m.carried(view(Quad.FULL, (i - 1) % 4), view(Quad.FULL, i % 4)) }
        round.points.zip(sign.points).forEach { (a, b) -> assertEquals(b, a, 0.002f) }
        assertEquals(0f, round.angle, 0.1f)
        assertEquals(sign.size, round.size, 0.01f)
    }

    @Test
    fun marksStayOnTheirWordsWhenThePageIsCut() {
        val before = view(Quad.FULL, 0)
        val after = view(slanted, 3)
        val pen = PageMark(1, 0, MarkKind.PEN, listOf(0.3f, 0.4f, 0.5f, 0.45f, 0.6f, 0.7f), size = 3f)
        pen.points.chunked(2).zip(pen.carried(before, after).points.chunked(2)).forEach { (old, new) -> near(old[0] to old[1], after.inPicture(new[0], new[1]), "pen") }
        val under = PageMark(2, 0, MarkKind.UNDERLINE, listOf(0.3f, 0.4f, 0.5f, 0.45f)).carried(before, after)
        assertEquals("an underline on a turned page is a line", MarkKind.LINE, under.kind)
        near(0.3f to 0.45f, after.inPicture(under.points[0], under.points[1]), "left end")
        near(0.5f to 0.45f, after.inPicture(under.points[2], under.points[3]), "right end")
        assertEquals(MarkKind.STRIKE, PageMark(3, 0, MarkKind.STRIKE, listOf(0.3f, 0.4f, 0.5f, 0.45f)).carried(before, view(Quad.inset(0.1f), 0)).kind)
    }
}
