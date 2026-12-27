package app.printnest

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.policy.AgentSeal
import app.printnest.core.policy.Cover
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.PolicyKind
import app.printnest.render.PdfOutput
import app.printnest.render.PdfPages
import app.printnest.render.PreviewLook
import app.printnest.render.SheetRenderer
import app.printnest.render.cover.CoverPainter
import app.printnest.render.design.Typefaces
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

/** The cover goes through the window of an envelope, so every word has to stand where it stood on the page that it was modelled on. */
@RunWith(AndroidJUnit4::class)
class CoverTest {
    /** The words of ci/cover-in-chrome.png, which Chrome has drawn from that page. */
    private val cover = Cover(
        mapOf(
            CoverField.AMOUNT to "\u20B9 14,267./-", CoverField.VEHICLE to "KL-99-J-1234", CoverField.EXPIRY to "Expiry Date\n22/12/2027", CoverField.TO to "To", CoverField.NAME to "ASHA THOMAS,",
            CoverField.ADDRESS1 to "VELLARAPALLIL HOUSE,", CoverField.ADDRESS2 to "PARATHODE P.O,", CoverField.ADDRESS3 to "KANJIRAPPALLY KOTTAYAM,", CoverField.REGION to CoverFiller.region("KERALA", "686512"),
            CoverField.MOBILE to "MOB: 99999 00010", CoverField.AGENT_TITLE to "Insurance Advisor\nAll kinds of policies", CoverField.AGENT_DETAILS to "AGENT PERSON\nMob:9400000001",
        ),
    )
    private val chrome: Bitmap by lazy { BitmapFactory.decodeFile(Support.file("cover-in-chrome.png").path) }

    private fun light(c: Int) = (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10

    /** The part of the ink of [a] that has no ink of [b] within [reach] dots. */
    private fun stray(a: Bitmap, b: Bitmap, reach: Int): Float {
        val w = minOf(a.width, b.width)
        val h = minOf(a.height, b.height)
        fun dots(m: Bitmap) = IntArray(w * h).also { m.getPixels(it, 0, w, 0, 0, w, h) }
        val near = BooleanArray(w * h)
        dots(b).forEachIndexed { i, c ->
            if (light(c) < 200) for (y in maxOf(0, i / w - reach)..minOf(h - 1, i / w + reach)) for (x in maxOf(0, i % w - reach)..minOf(w - 1, i % w + reach)) near[y * w + x] = true
        }
        var ink = 0
        var alone = 0
        dots(a).forEachIndexed { i, c ->
            if (light(c) < 150) {
                ink++
                if (!near[i]) alone++
            }
        }
        check(ink > 10_000) { "Only $ink dots of ink" }
        return alone / ink.toFloat()
    }

    private fun same(drawn: Bitmap, name: String) {
        Support.save(drawn, name)
        // The pictures have twice as many dots as the page, so three of them are 0.4 mm on paper.
        val missing = stray(chrome, drawn, 3)
        val extra = stray(drawn, chrome, 3)
        println("RAN: $name, ink of Chrome that is missing ${missing * 100} %, ink that Chrome does not have ${extra * 100} %")
        assertTrue("$name: missing $missing, extra $extra", missing < 0.01f && extra < 0.01f)
    }

    @Test
    fun itLooksLikeInTheBrowser() = same(CoverPainter(Typefaces(Support.context)).picture(cover, chrome.width), "cover-drawn")

    @Test
    fun itIsPrintedInItsTrueSize() = runBlocking {
        val document = Support.hooks.covers().document(listOf(cover, cover))
        assertEquals(2, document.pageCount)
        PdfPages.open(Support.hooks.documents().pdf(document.id)).use { pages ->
            val size = pages.sizes.first()
            assertTrue("$size", abs(size.width - 595.28f) < 0.5f && abs(size.height - 841.89f) < 0.5f)
            same(SheetRenderer.preview(pages, PdfOutput.wholePage(1, size), chrome.width, PreviewLook.Color), "cover-from-pdf")
        }
    }

    @Test
    fun aPolicyFillsTheCoverByItself() = runBlocking {
        val desk = Support.hooks.desk()
        val seal = AgentSeal("test", "Insurance Advisor\nAll kinds of policies", "AGENT PERSON\nMob:9400000001")
        Support.hooks.covers().change { it.copy(seals = listOf(seal), seal = seal.id) }
        val car = Support.open("policy.pdf").id
        val filled = desk.cover(checkNotNull(desk.policy(car)) { "not seen as a policy" }, car)
        for (field in CoverField.entries) assertEquals(field.name, cover.text(field), filled.text(field))
        val clinic = Support.open("policy-health.pdf").id
        val health = checkNotNull(desk.policy(clinic)) { "not seen as a health policy" }
        assertEquals(PolicyKind.HEALTH, health.kind)
        assertEquals("Mediclaim", desk.cover(health, clinic).text(CoverField.VEHICLE))
        assertEquals("a paper about something else", null, desk.policy(Support.open("ten.pdf").id))
    }
}
