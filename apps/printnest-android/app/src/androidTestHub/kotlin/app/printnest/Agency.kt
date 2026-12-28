package app.printnest

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import app.printnest.core.hub.BookKind
import app.printnest.core.hub.Client
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Every
import app.printnest.core.hub.Line
import app.printnest.core.hub.Months
import app.printnest.core.hub.Paid
import app.printnest.core.hub.Paper
import app.printnest.core.hub.PaperKind
import app.printnest.core.hub.Stage
import app.printnest.core.hub.Task
import app.printnest.core.policy.Day
import app.printnest.hub.data.newId
import app.printnest.hub.data.today
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.runBlocking

/** An agency with invented customers, policies and papers. The faces come out of ci/people.py, and the cards are drawn here. */
object Agency {
    val hooks: HubHooks by lazy { EntryPointAccessors.fromApplication(Support.context.applicationContext, HubHooks::class.java) }

    private val PEOPLE = listOf(
        listOf("Leela Nair", "Lotus House", "Pala", "686575", "9000000201"), listOf("Mathew Varghese", "Hill View", "Erattupetta", "686121", "9000000202"), listOf("Asha Thomas", "Vellarapallil House", "Parathode", "686512", "9000000203"),
        listOf("Rahim Khan", "Star Villa", "Thodupuzha", "685584", "9000000204"), listOf("Sunil Das", "River Side", "Pala", "686575", "9000000205"), listOf("Mary Kurian", "Rose Cottage", "Ettumanoor", "686631", "9000000206"),
        listOf("Tony Jacob", "Palm Grove", "Vaikom", "686141", "9000000207"),
    )

    /** Empties the hub and fills it anew, so that every test finds the same. */
    fun fill() = runBlocking {
        val store = hooks.store()
        val old = store.open()
        store.remove(old.clients + old.contracts + old.papers + old.tasks + old.lines)
        val now = today()
        val clients = PEOPLE.mapIndexed { i, (name, house, place, pin, phone) -> Client("client-$i", name, house, place, pin, listOf(phone), photo = hooks.files().keep(Uri.fromFile(Support.file("face-$i.jpg"))), birth = if (i == 2) Day(1980, now.month, now.day.coerceAtMost(28)) else null) }
        val cards = listOf(PaperKind.RC_FRONT to 0xFF1E88E5, PaperKind.RC_BACK to 0xFF5C6BC0, PaperKind.AADHAAR_FRONT to 0xFFEF6C00, PaperKind.PAN to 0xFF00897B, PaperKind.MEDICLAIM to 0xFFC2185B)
        val papers = cards.map { (kind, color) -> Paper("paper-${kind.name}", "client-0", kind, hooks.files().keep(card(kind.label, color.toInt()))) }
        fun contract(i: Int, client: Int, insurer: String, type: String, vehicle: String, amount: Long, days: Int, stage: Stage = Stage.OPEN) =
            Contract("contract-$i", "client-$client", PEOPLE[client][0], PEOPLE[client][4], insurer, type, vehicle, "5704003126010000$i$i$i", amount * 100, now.plusDays(days - 364), now.plusDays(days), stage = stage)
        val contracts = listOf(
            contract(1, 0, "National Insurance", "Car", "KL-35-A-1201", 8450, 0), contract(2, 1, "New India Assurance", "Bike", "KL-35-C-4411", 1632, 3), contract(3, 2, "Star Health", "Health", "", 18760, 12),
            contract(4, 3, "National Insurance", "Goods vehicle", "KL-38-B-7070", 32110, 25), contract(5, 4, "National Insurance", "Car", "KL-35-D-9034", 7845, -6), contract(6, 5, "LIC", "Life", "", 12000, 140),
        )
        val tasks = listOf(
            Task("task-1", "Call Leela Nair", "She wants a cheaper quotation", now, 10 * 60 + 30, client = "client-0"), Task("task-2", "Vehicle inspection", "", now.plusDays(1), 9 * 60, client = "client-3"),
            Task("task-3", "PD deposit", "", now.plusDays(-1)), Task("task-4", "Post the covers", ""), Task("task-5", "Bank", "", now, done = true, every = Every.ONCE),
        )
        val book = store.open().books.first { it.kind == BookKind.REGISTER }
        val month = Months.of(now)
        fun line(i: Int, of: Months, day: Int, client: Int, income: Long, spent: Long, paid: Paid, ticks: Int) =
            Line("line-${of.key}-$i", book.id, of.key, i, Day(of.year, of.month, day), PEOPLE[client][0], income * 100, spent * 100, paid, ticks > 0, ticks > 1, ticks > 2, now.plusDays(360 - i), listOf("Car", "Bike", "Health")[i % 3], client = "client-$client")
        val lines = listOf(line(1, month, 2, 5, 9000, 8450, Paid.GPAY, 3), line(2, month, 5, 1, 1650, 1632, Paid.CASH, 2), line(3, month, 11, 2, 19000, 18760, Paid.GPAY, 1), line(4, month, 17, 6, 7900, 7845, Paid.NONE, 0)) +
            (1..5).flatMap { back -> (1..3 + back % 3).map { line(it, month.plus(-back), it * 6, it % 7, 5200L + 900 * it + 1700 * back, 5000L + 880 * it + 1650 * back, Paid.GPAY, 3) } }
        store.save(clients + papers + clients.map { Paper("photo-${it.id}", it.id, PaperKind.PHOTO, it.photo) } + contracts + tasks + lines)
    }

    /** Something in the shape of a card. It says that it is a sample, and it looks like no real one. */
    private fun card(name: String, color: Int): Bitmap {
        val b = Bitmap.createBitmap(1012, 638, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(Color.WHITE)
        c.drawRect(0f, 0f, 1012f, 130f, pen.also { it.color = color })
        c.drawText("SAMPLE", 40f, 90f, pen.also { it.color = Color.WHITE; it.textSize = 70f; it.isFakeBoldText = true })
        c.drawRect(50f, 190f, 290f, 500f, pen.also { it.color = 0xFFE0E0E0.toInt() })
        c.drawText(name, 340f, 260f, pen.also { it.color = 0xFF263238.toInt(); it.textSize = 52f })
        for (i in 0..4) c.drawRect(340f, 310f + i * 52, 900f - i * 60, 330f + i * 52, pen.also { it.color = 0xFFB0BEC5.toInt() })
        return b
    }

    /** A job at this very minute, for the test of the notices. */
    fun jobNow(minute: Int): Task = Task(newId(), "Send the policy to Mary", "Her cover is on the desk", today(), minute, client = "client-5")
}
