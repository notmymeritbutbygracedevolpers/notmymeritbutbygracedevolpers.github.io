package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class MatteTest {
    private val w = 240
    private val h = 300
    private val blue = 0xFF3C78C8.toInt()
    private val skin = 0xFFC8966E.toInt()

    /** A round face in front of a blue wall. */
    private val photo = IntArray(w * h) { k -> if (hypot(k % w - 120f, k / w - 150f) < 70f) skin else blue }

    /** What the finder of people gives: about right, but too soft and a little too large. */
    private val rough = FloatArray(w * h) { k -> ((84f - hypot(k % w - 120f, k / w - 150f)) / 24f).coerceIn(0f, 1f) }

    @Test fun theRoughMaskIsPulledOntoTheRealEdge() {
        val m = Mattes.refine(photo, w, h, rough)
        assertTrue("the middle stays: ${m[120, 150]}", m[120, 150] > 250)
        assertTrue("just inside: ${m[120 + 66, 150]}", m[120 + 66, 150] > 225)
        assertTrue("just outside: ${m[120 + 74, 150]}", m[120 + 74, 150] < 30)
        assertTrue("the wall goes: ${m[5, 5]}", m[5, 5] < 5)
    }

    @Test fun noBlueRimStaysOnWhitePaper() {
        val m = Mattes.refine(photo, w, h, rough)
        // At the edge the colours of face and wall are mixed, as a camera sees them.
        val seen = photo.copyOf()
        for (y in 0 until h) for (x in 0 until w) {
            val a = m[x, y] / 255f
            var c = 0
            for (s in intArrayOf(16, 8, 0)) c = c or (((skin ushr s and 0xFF) * a + (blue ushr s and 0xFF) * (1 - a)).toInt() shl s)
            seen[y * w + x] = c or (0xFF shl 24)
        }
        val spill = Mattes.Spill(seen, w, h, m)
        val row = IntArray(w)
        for (y in 80..220 step 10) {
            seen.copyInto(row, 0, y * w, (y + 1) * w)
            Mattes.compose(row, y, w, h, m, spill, 0xFFFFFFFF.toInt())
            for (x in 0 until w) {
                val red = row[x] ushr 16 and 0xFF
                val blueness = (row[x] and 0xFF) - red
                assertTrue("dot $x in row $y is bluer than white and skin: ${row[x].toUInt().toString(16)}", blueness <= 12)
            }
            assertEquals(0xFFFFFFFF.toInt(), row[2])
        }
    }

    @Test fun withoutPaperTheRestIsClear() {
        val m = Mattes.refine(photo, w, h, rough)
        val row = photo.copyOfRange(150 * w, 151 * w)
        Mattes.compose(row, 150, w, h, m, null, null)
        assertEquals(0, row[3])
        assertEquals(skin, row[120])
    }

    @Test fun theWandTakesOnlyWhatHangsTogether() {
        val marked = Mattes.wand(photo, w, h, 3, 3, 20)
        assertTrue(marked[0] && marked[w * h - 1])
        assertTrue(!marked[150 * w + 120])
        val inside = Mattes.wand(photo, w, h, 120, 150, 20)
        assertEquals(photo.count { it == skin }, inside.count { it })
        // The wall behind a closed ring is another part.
        val ring = IntArray(w * h) { k -> val d = hypot(k % w - 120f, k / w - 150f); if (d in 40f..60f) skin else blue }
        val outer = Mattes.wand(ring, w, h, 0, 0, 10)
        assertTrue(!outer[150 * w + 120])
    }

    @Test fun theBrushBringsBackAndTakesAway() {
        val m = Matte(100, 100)
        m.stroke(20f, 50f, 80f, 50f, 10f, keep = true)
        assertTrue(m[50, 50] == 255 && m[50, 57] > 0 && m[50, 65] == 0)
        m.brush(50f, 50f, 6f, keep = false)
        assertTrue(m[50, 50] == 0 && m[30, 50] == 255)
    }

    @Test fun theEdgeCanBeMoved() {
        val m = Matte(100, 100)
        for (y in 0 until 100) for (x in 50 until 100) m[x, y] = 255
        fun edge(matte: Matte) = (0 until 100).first { matte[it, 50] >= 128 }
        assertEquals(50, edge(m.moved(0f)))
        assertTrue("inwards: ${edge(m.moved(-3f))}", edge(m.moved(-3f)) in 52..54)
        assertTrue("outwards: ${edge(m.moved(3f))}", edge(m.moved(3f)) in 46..48)
    }

    @Test fun theMeanOfASquareIsRightAtTheRim() {
        val v = FloatArray(35) { it.toFloat() }
        val b = Mattes.blur(v, 7, 5, 1)
        assertEquals((0 + 1 + 7 + 8) / 4f, b[0], 0.001f)
        assertEquals(v[2 * 7 + 3], b[2 * 7 + 3], 0.001f)
        assertEquals((26 + 27 + 33 + 34) / 4f, b[34], 0.001f)
    }
}
