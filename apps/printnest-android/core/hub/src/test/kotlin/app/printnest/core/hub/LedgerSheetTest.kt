package app.printnest.core.hub

import app.printnest.core.design.Face
import app.printnest.core.design.Op
import app.printnest.core.policy.Day
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pages of the books. All names and amounts are invented. */
class LedgerSheetTest {
    private val sheet = LedgerSheet { text, face -> text.length * if (face.weight >= 600) 0.60f else 0.56f }
    private val register = Book("b1", "Motor register", BookKind.REGISTER, "NIC")
    private val names = listOf("Anil Kumar", "Bindu Joseph", "Cyriac Mathew Puthenpurackal Thekkekara House", "Dileep S", "Elsamma Thomas", "Faisal K A", "Gopika Nair", "Hari Das")

    private fun lines(count: Int) = (1..count).map { i ->
        Line(
            "l$i", "b1", "2026-12", i, Day(2026, 12, 1 + i % 28), names[i % names.size], 100L * (640 + i * 37), 100L * (600 + i * 37), Paid.entries[i % 4], i % 3 == 0, i % 2 == 0, i % 5 == 0, Day(2027, 12, 1 + i % 28), listOf("Car", "Bike", "Mediclaim", "Goods carrying")[i % 4],
            paidOn = Day(2026, 12, 2 + i % 28),
        )
    }

    private fun texts(ops: List<Op>): List<Op.Text> = ops.filterIsInstance<Op.Text>()

    @Test fun aLongMonthRunsOverSeveralPagesAndTheSumsStandOnTheLastOne() {
        val all = lines(80)
        val pages = sheet.month(register, Months(2026, 12), all)
        assertEquals(3, pages.size)
        val total = Money.show(all.sumOf { it.income })
        assertTrue(texts(pages[2]).any { it.text == total })
        assertEquals("the sum in the foot is only on the last page", 0, texts(pages[0]).count { it.text == "80 entries" })
        assertEquals(1, texts(pages[2]).count { it.text == "80 entries" })
        // Every line keeps its number, also on the next page.
        assertTrue(texts(pages[1]).any { it.text == "37" })
    }

    @Test fun nothingLeavesThePaperAndNoTextLeavesItsColumn() {
        for (kind in BookKind.entries) for (count in listOf(0, 5, 31, 36, 37)) {
            val book = register.copy(kind = kind)
            for (page in sheet.month(book, Months(2026, 12), lines(count), lines(3), empty = count == 0)) for (t in texts(page)) {
                val wide = t.text.length * (if (t.face.weight >= 600) 0.60f else 0.56f) * t.size
                val left = when (t.anchor) { app.printnest.core.design.Side.START -> t.x; app.printnest.core.design.Side.MIDDLE -> t.x - wide / 2; app.printnest.core.design.Side.END -> t.x - wide }
                assertTrue("$kind $count: '${t.text}' starts at $left", left >= 7.9f)
                assertTrue("$kind $count: '${t.text}' ends at ${left + wide}", left + wide <= 202.6f)
                assertTrue("$kind $count: '${t.text}' stands at ${t.y}", t.y in 9f..292f)
            }
        }
    }

    @Test fun anEmptyPageForThePenHasLinesButNoSums() {
        val page = sheet.month(register, Months(2027, 1), emptyList(), empty = true).single()
        assertTrue(texts(page).any { it.text == "31" })
        assertTrue(texts(page).none { it.text.endsWith("entries") || it.text.startsWith("\u20b9") })
    }

    @Test fun theYearAddsUp() {
        val months = (1..12).map { Months(2026, it) to Ledgers.totals(lines(it)) }
        val page = sheet.year(register, months)
        assertTrue(texts(page).any { it.text == Money.show(months.sumOf { m -> m.second.income }) })
        assertTrue(texts(page).any { it.text == "December 2026" })
    }

    /** Only when a folder is named: writes the pages as pictures with letters, to look at them. */
    @Test fun pagesToLookAt() {
        val dir = System.getProperty("ledger.out") ?: return
        val writer = app.printnest.core.design.SvgWriter({ null }, { null })
        fun put(name: String, ops: List<Op>) = File(dir, "$name.svg").writeText(writer.write(210f, 297f, ops))
        val real = LedgerSheet { text, face -> Widths.of(text, face) }
        put("register", real.month(register, Months(2026, 12), lines(31), lines(3).map { it.copy(note = "to be paid after the harvest") })[0])
        put("life", real.month(Book("b2", "Life insurance", BookKind.LIFE, "LIC"), Months(2026, 12), lines(18))[0])
        put("cash", real.month(Book("b3", "House cash book", BookKind.CASH, ""), Months(2026, 12), lines(22).mapIndexed { i, l -> if (i % 3 == 0) l.copy(spent = 0) else l.copy(income = 0) }, before = 1_250_000)[0])
        put("trade", real.month(Book("b4", "Rubber", BookKind.TRADE, ""), Months(2026, 12), lines(12).map { it.copy(rate = 18_650, grams = 23_400, income = Ledgers.price(18_650, 23_400), spent = 0) })[0])
        put("blank", real.month(register, Months(2027, 1), emptyList(), empty = true)[0])
        put("year", real.year(register, (1..12).map { Months(2026, it) to Ledgers.totals(lines(it * 3)) }))
    }

    private object Widths {
        fun of(text: String, face: Face): Float = text.sumOf { c -> (if (c.isDigit()) 0.62 else if (c.isUpperCase()) 0.68 else if (c in " .,il|-") 0.28 else 0.55) * if (face.weight >= 600) 1.04 else 1.0 }.toFloat()
    }
}
