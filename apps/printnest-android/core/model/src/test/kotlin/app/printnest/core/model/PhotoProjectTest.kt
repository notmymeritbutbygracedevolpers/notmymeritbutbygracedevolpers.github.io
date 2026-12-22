package app.printnest.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoProjectTest {
    private val four = PhotoProject().adding(listOf(0 to 0.75f, 1 to 0.75f, 2 to 1.5f, 3 to 1.5f), 0)
    private fun sizes(p: PhotoProject) = p.drawn.map { it.place.width to it.place.height }

    @Test fun goingOnByHandChangesNothingAtFirst() {
        for (arrange in listOf(Arrange.ROWS, Arrange.GRID, Arrange.SIZE)) {
            val auto = four.with(four.setup.copy(arrange = arrange, fillBoxes = arrange != Arrange.ROWS, turnToFit = true))
            val hand = auto.byHand()
            assertEquals(auto.sheet, hand.sheet)
            assertEquals(auto.pageCount, hand.pageCount)
            assertEquals(auto.drawn.map { it.place }, hand.drawn.map { it.place })
            assertEquals("turned and cropped photos look the same", auto.drawn.map { it.edit }, hand.drawn.map { it.edit })
            hand.photos.forEach { assertEquals("the box still has the shape of its photo", it.place!!.width / it.place!!.height, hand.ratio(it), 0.002f) }
        }
    }

    @Test fun movedPhotosStayWhereTheyWerePut() {
        val hand = four.byHand()
        val id = hand.photos[1].id
        val moved = hand.placing(id, hand.placeOf(id)!!.copy(x = 111f, y = 222f))
        assertEquals(111f, moved.placeOf(id)!!.x, 0f)
        assertEquals("the others do not move", hand.drawn.filter { it.id != id }.map { it.place }, moved.drawn.filter { it.id != id }.map { it.place })
        assertEquals("a photo cannot get lost", moved.sheet.width, moved.placing(id, moved.placeOf(id)!!.copy(x = 9999f)).placeOf(id)!!.x, 0f)
        val back = moved.with(moved.setup.copy(arrange = Arrange.ROWS))
        assertTrue("automatic layouts start fresh", back.photos.all { it.place == null })
    }

    @Test fun croppingKeepsPhotosWhole() {
        val hand = four.byHand()
        val id = hand.photos[2].id
        val before = hand.placeOf(id)!!
        val square = hand.editing(id, PhotoEdit(crop = CropBox().shapedTo(1f, 1.5f)))
        val after = square.placeOf(id)!!
        assertEquals(1f, after.width / after.height, 0.001f)
        assertEquals("same area, same middle", before.width * before.height, after.width * after.height, 1f)
        assertEquals(before.x, after.x, 0f)
        val turned = four.editing(four.photos[2].id, PhotoEdit().turnedRight())
        assertEquals(1 / 1.5f, turned.drawn[2].place.let { it.width / it.height }, 0.002f)
    }

    @Test fun theTopmostThingIsPicked() {
        val hand = four.byHand()
        val (a, b) = hand.photos[0].id to hand.photos[1].id
        val over = hand.placing(b, hand.placeOf(a)!!)
        val at = over.placeOf(a)!!
        assertEquals(b, over.at(0, at.x, at.y))
        assertEquals(a, over.toFront(a).at(0, at.x, at.y))
        assertEquals(b, over.toFront(a).toBack(a).at(0, at.x, at.y))
        assertNull(over.at(5, at.x, at.y))
        val words = over.saying("Happy birthday", 0, true, 0, 6f)
        val w = words.words.single()
        assertEquals("words lie on top", w.id, words.at(0, w.place.x, w.place.y))
    }

    @Test fun copiesAndPagesAddUp() {
        val id = four.photos[0].id
        val five = four.copying(id)
        assertEquals(5, five.photos.size)
        assertEquals("the copy stands next to its original", listOf(0, 0, 1, 2, 3), five.photos.map { it.source })
        assertEquals(5, five.photos.map { it.id }.distinct().size)
        assertEquals(4, five.removing(id).photos.size)
        assertEquals(2, four.addingPage().pageCount)
        assertEquals("swapping changes the order only", listOf(2, 1, 0, 3), four.swapping(id, four.photos[2].id).photos.map { it.source })
    }

    @Test fun otherPaperTakesThePhotosAlong() {
        val hand = four.byHand()
        val small = hand.with(hand.setup.copy(paper = Papers.A5))
        for ((a, b) in sizes(hand).zip(sizes(small))) assertEquals(a.first / a.second, b.first / b.second, 0.001f)
        small.drawn.forEach { assertTrue(it.place.left >= -0.5f && it.place.right <= small.sheet.width + 0.5f) }
        val sized = hand.widening(hand.photos[0].id, 50f)
        assertEquals(50f * POINTS_PER_MM, sized.placeOf(hand.photos[0].id)!!.width, 0.01f)
        val left = sized.aligning(hand.photos[0].id, Align.LEFT).aligning(hand.photos[0].id, Align.BOTTOM)
        val place = left.placeOf(hand.photos[0].id)!!
        assertEquals(hand.setup.marginMm * POINTS_PER_MM, place.left, 0.01f)
        assertEquals(hand.sheet.height - hand.setup.marginMm * POINTS_PER_MM, place.bottom, 0.01f)
    }

    @Test fun anEmptyPageIsFine() {
        val none = PhotoProject()
        assertEquals(1, none.pageCount)
        assertTrue(none.isEmpty)
        assertNotNull(none.page(0))
        assertEquals(1, none.byHand().adding(listOf(0 to 1f), 0).drawn.size)
    }
}
