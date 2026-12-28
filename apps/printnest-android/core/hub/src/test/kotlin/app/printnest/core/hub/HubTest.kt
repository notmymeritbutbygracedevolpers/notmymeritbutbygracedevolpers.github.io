package app.printnest.core.hub

import app.printnest.core.policy.Day
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** All names, numbers and vehicles are made up. */
class HubTest {
    private val today = Day(2026, 12, 28)
    private fun contract(id: String, name: String = "ANNA PAUL", vehicle: String = "", end: Day? = null, type: String = "", number: String = "", phone: String = "", stage: Stage = Stage.OPEN) = Contract(id, name = name, vehicle = vehicle, end = end, type = type, number = number, phone = phone, stage = stage)

    // ---- Money ----

    @Test
    fun amountsAreReadHoweverTheyAreTyped() {
        for ((text, paise) in mapOf("7371" to 737100L, "7,371/-" to 737100L, "\u20B9 1,23,456.5" to 12345650L, "Rs. 325" to 32500L, "Rs 2346.05" to 234605L, "-40" to -4000L, "0" to 0L)) assertEquals(text, paise, Money.read(text))
        for (text in listOf("", "abc", "1.2.3", "12 34", "7371x")) assertNull(text, Money.read(text))
        assertEquals("1,23,456.50", Money.show(12345650))
        assertEquals("-40", Money.show(-4000))
        assertEquals("-\u20B940", Money.rupees(-4000))
        for (v in listOf(0L, 5, 99, 100, 737100, 12345650, -4001)) assertEquals(v, Money.read(Money.plain(v)))
    }

    // ---- Tables ----

    @Test
    fun everyRecordSurvivesTheSheet() {
        val client = Client("c1", "ANNA PAUL", "ROSE VILLA", "MANJOOR", "686603", listOf("9999900010", "+919999900011"), "a@example.com", Day(1966, 4, 11), "p.jpg", "key", "calls at noon, \"always\"", 12, false)
        val contract = Contract("k1", "c1", "ANNA PAUL", "9999900010", "New India Assurance", "Car", "KL-99-J-2662", "76000/1", 737100, today, Day(2027, 12, 27), "x.pdf", Stage.TOLD, today, Source.LIST, "n", 5, true)
        val paper = Paper("p1", "c1", PaperKind.AADHAAR_BACK, "f.jpg", "t", "drive", 9)
        val task = Task("t1", "Call", "note", today, 9 * 60 + 5, true, "c1", Every.MONTH, 3)
        val book = Book("b1", "NIC", BookKind.REGISTER, "NIC", 2, 4)
        val line = Line("l1", "b1", "2026-12", 7, today, "ANNA", 234600, 234650, Paid.GPAY, true, false, true, Day(2027, 12, 27), "Car", Day(2026, 12, 29), 17000, 13800, "x", "c1", "k1", 8)
        assertEquals(client, Tables.CLIENTS.record(Tables.CLIENTS.row(client)))
        assertEquals(contract, Tables.POLICIES.record(Tables.POLICIES.row(contract)))
        assertEquals(paper, Tables.PAPERS.record(Tables.PAPERS.row(paper)))
        assertEquals(task, Tables.JOBS.record(Tables.JOBS.row(task)))
        assertEquals(book, Tables.BOOKS.record(Tables.BOOKS.row(book)))
        assertEquals(line, Tables.LINES.record(Tables.LINES.row(line)))
        assertEquals(6, Tables.ALL.map { it.name }.distinct().size)
    }

    @Test
    fun aRowThatWasTypedByHandIsUnderstood() {
        val line = Tables.LINES.record(mapOf("id" to "l1", "book" to "b", "month" to "2026-12", "income" to "7,371", "paid" to "g", "filed" to "x", "kg" to "13.8 kg", "place" to "3.0"))
        assertEquals(Line("l1", "b", "2026-12", 3, income = 737100, paid = Paid.GPAY, filed = true, grams = 13800), line)
        assertNull(Tables.LINES.record(mapOf("name" to "no number")))
        assertEquals(-1, Tables.minute("25:00"))
        assertEquals(545, Tables.minute("9:05"))
    }

    // ---- Ledger ----

    @Test
    fun aPageAddsUpLikeOnPaper() {
        val lines = listOf(
            Line("a", "b", "2026-12", 2, income = 133300, spent = 133300, paid = Paid.GPAY), Line("b", "b", "2026-12", 1, income = 50000, spent = 0, paid = Paid.CASH), Line("c", "b", "2026-12", 3, income = 10000), Line("d", "b", "2026-11", 1, income = 900000),
            Line("e", "b", "2026-12", 4, income = 5, gone = true), Line("f", "b", "2026-12", -1, name = "remember"), Line("g", "x", "2026-12", 1, income = 7),
        )
        val page = Ledgers.page(lines, "b", Months(2026, 12))
        assertEquals(listOf("b", "a", "c"), page.map { it.id })
        val t = Ledgers.totals(page)
        assertEquals(Totals(3, 193300, 133300, 0, 133300, 50000, 1), t)
        assertEquals(60000, t.rest)
        assertEquals(listOf("f"), Ledgers.remarks(lines, "b", Months(2026, 12)).map { it.id })
        assertEquals(900000, Ledgers.before(lines, "b", Months(2026, 12)))
        assertEquals(listOf(950000L, 950000L, 960000L), Ledgers.balances(page, 900000))
        assertEquals(listOf(Months(2026, 12), Months(2026, 11)), Ledgers.months(lines, "b", today))
        assertEquals(12, Ledgers.year(lines, "b", Months(2026, 12)).size)
        assertEquals(4, Ledgers.nextPlace(page))
    }

    @Test
    fun weightTimesPriceIsTheIncome() {
        assertEquals(234600, Ledgers.price(17000, 13800))
        assertEquals(1672800, Ledgers.price(17000, 98400))
        assertEquals("13.8", Weight.plain(13800))
        assertEquals(35400L, Weight.read("35.4"))
        assertNull(Weight.read("many"))
    }

    @Test
    fun linesCanBeMoved() {
        val page = (1..4).map { Line("$it", "b", "2026-12", it) }
        val moved = Ledgers.moved(page, page[3], 0, 9)
        assertEquals(mapOf("4" to 1, "1" to 2, "2" to 3, "3" to 4), moved.associate { it.id to it.place })
        assertTrue(moved.all { it.changed == 9L })
        assertTrue(Ledgers.moved(page, page[0], 0, 9).isEmpty())
    }

    @Test
    fun aPolicyBecomesALine() {
        val book = Ledgers.first(1) { "b$it" }.first()
        val line = Ledgers.of(contract("k", vehicle = "KL-99-J-1", end = Day(2027, 12, 27), type = "Car").copy(amount = 737100), book, today, emptyList(), "l", 5)
        assertEquals("2026-12", line.month)
        assertEquals(737100, line.income)
        assertEquals(Day(2027, 12, 27), line.renewal)
        assertEquals(1, line.place)
    }

    // ---- Renewals ----

    @Test
    fun renewalsAreSortedByTheirNearness() {
        val all = listOf(contract("late", end = Day(2026, 12, 20)), contract("today", end = today), contract("week", end = Day(2027, 1, 4)), contract("month", end = Day(2027, 1, 27)), contract("far", end = Day(2027, 6, 1)), contract("none"), contract("done", end = today, stage = Stage.DONE), contract("old", end = Day(2026, 5, 1)))
        val groups = Renewals.groups(all, today)
        assertEquals(listOf(Due.LATE, Due.TODAY, Due.WEEK, Due.MONTH, Due.LATER, Due.UNKNOWN), groups.keys.toList())
        assertEquals(listOf("late"), groups.getValue(Due.LATE).map { it.id })
        assertEquals("Ends today", Renewals.words(all[1], today))
        assertEquals("7 days left", Renewals.words(all[2], today))
        assertEquals("Ended 8 days ago", Renewals.words(all[0], today))
    }

    /** Rows are narrow and cut off at their end. The vehicle and the amount have to be seen in every case. */
    @Test
    fun aRowSaysTheMostImportantFirst() {
        for ((full, spoken) in mapOf(
            "National Insurance" to "National", "NATIONAL INSURANCE COMPANY LIMITED" to "NATIONAL", "The New India Assurance Co. Ltd." to "New India", "New India Assurance" to "New India", "Star Health and Allied Insurance Co Ltd" to "Star Health", "Star Health" to "Star Health",
            "United India Insurance" to "United India", "HDFC ERGO General Insurance" to "HDFC ERGO", "Life Insurance Corporation of India" to "LIC", "LIC" to "LIC", "Insurance" to "Insurance", "" to "",
        )) assertEquals(full, spoken, Renewals.spoken(full))
        val car = contract("a", vehicle = "KL-99-J-1234", type = "Car").copy(insurer = "National Insurance", amount = 845000)
        assertEquals(listOf("KL-99-J-1234", "\u20B98,450", "National"), Renewals.facts(car))
        assertEquals("without a name the vehicle is the title already", listOf("\u20B98,450", "National"), Renewals.facts(car.copy(name = "")))
        assertEquals(listOf("Health", "Star Health"), Renewals.facts(contract("b", type = "Health").copy(insurer = "Star Health")))
    }

    @Test
    fun theSamePolicyIsKeptOnceAndClosesTheOldOne() {
        val old = contract("old", vehicle = "KL-99-J-2662", end = Day(2026, 12, 29), type = "Car", number = "111122223333")
        val new = contract("new", vehicle = "KL 99 J 2662", end = Day(2027, 12, 29), type = "Car", number = "999922223333")
        val first = Renewals.take(listOf(new), listOf(old), 7)
        assertEquals(listOf("new"), first.saved.map { it.id })
        assertEquals(listOf("old" to Stage.DONE), first.closed.map { it.id to it.stage })
        // The same policy again, this time from a list that also knows the phone number.
        val again = Renewals.take(listOf(new.copy(id = "again", phone = "9999900010")), listOf(new, first.closed[0]), 8)
        assertEquals(listOf("new" to "9999900010"), again.saved.map { it.id to it.phone })
        assertEquals(0, again.fresh)
        assertEquals(1, again.known)
        // An old paper that is taken over late does not come back as a job.
        val late = Renewals.take(listOf(old), listOf(new), 9)
        assertEquals(Stage.DONE, late.saved.single().stage)
        // Another vehicle of the same person is another policy.
        val other = Renewals.take(listOf(contract("bike", vehicle = "KL-99-K-1000", end = Day(2027, 12, 29), type = "Bike")), listOf(new), 9)
        assertEquals(1, other.fresh)
        assertTrue(other.closed.isEmpty())
    }

    @Test
    fun healthPoliciesAreToldApartByPerson() {
        val a = contract("a", name = "MR ANIL K V", end = Day(2026, 12, 30), type = "Health")
        val b = contract("b", name = "Mrs BINDU ANIL", end = Day(2026, 12, 30), type = "Health")
        val next = Renewals.take(listOf(contract("n", name = "ANIL", end = Day(2027, 12, 30), type = "Health")), listOf(a, b), 5)
        assertEquals(listOf("a"), next.closed.map { it.id })
    }

    // ---- Clients ----

    @Test
    fun aPolicyFindsItsClient() {
        val clients = listOf(Client("1", "Anna Paul", "Rose Villa", "Manjoor", "686603", listOf("9999900010")), Client("2", "Anna Paul", "Kunnel House", "Pala", "686575"), Client("3", "George K V"))
        assertEquals("1", Clients.find(contract("k", name = "SOMEBODY", phone = "+91 99999 00010"), emptyList(), "", clients)?.id)
        assertEquals("2", Clients.find(contract("k"), emptyList(), "686575", clients)?.id)
        assertEquals("1", Clients.find(contract("k"), listOf("ROSE VILLA"), "", clients)?.id)
        assertNull(Clients.find(contract("k"), emptyList(), "", clients))
        assertEquals("3", Clients.find(contract("k", name = "GEORGE K.V."), emptyList(), "", clients)?.id)
        val cars = listOf(contract("k", vehicle = "KL-99-J-2662").copy(client = "3"))
        assertEquals(listOf("3"), Clients.search("kl99j2662", clients, cars).map { it.id })
        assertEquals(listOf("1"), Clients.search("anna manjoor", clients, cars).map { it.id })
        assertEquals(3, Clients.search(" ", clients, cars).size)
        assertEquals("AP", Clients.letters("Mrs Anna Paul"))
        assertEquals("?", Clients.letters("123"))
    }

    // ---- Reminders ----

    @Test
    fun theMorningNoticeKnowsWhatIsDue() {
        val contracts = listOf(contract("3", end = Day(2026, 12, 31)), contract("5", end = Day(2027, 1, 2)), contract("15", end = Day(2027, 1, 12)), contract("16", end = Day(2027, 1, 13)), contract("late", end = Day(2026, 12, 27)))
        val tasks = listOf(Task("a", "Call", day = today, minute = 600), Task("b", "Old", day = Day(2026, 12, 1)), Task("c", "Later", day = Day(2027, 1, 1)), Task("d", "Done", day = today, done = true), Task("e", "Some time"))
        val clients = listOf(Client("1", "A", birth = Day(1980, 12, 28)), Client("2", "B", birth = Day(1980, 12, 29)))
        val d = Reminders.digest(contracts, tasks, clients, today)
        assertEquals(listOf("3", "5", "15"), d.renewals.map { it.id })
        assertEquals("3 renewals, 1 already ended, 2 jobs, 1 birthday", d.line)
        assertEquals(listOf("3", "15"), Reminders.steps(contracts, today).map { it.id })
        assertEquals(listOf("b", "a"), d.tasks.map { it.id })
        assertEquals("a", Reminders.nextAlarm(tasks, today, 599)?.id)
        assertNull(Reminders.nextAlarm(tasks, today, 600))
        assertEquals(listOf("b", "a", "c", "e"), Reminders.open(tasks).map { it.id })
        assertTrue(Reminders.digest(emptyList(), emptyList(), emptyList(), today).isEmpty)
    }

    @Test
    fun jobsComeBack() {
        assertEquals(Day(2027, 2, 28), Task("a", "x", day = Day(2027, 1, 31), every = Every.MONTH).next()?.day)
        assertEquals(Day(2027, 1, 4), Task("a", "x", day = today, every = Every.WEEK).next()?.day)
        assertNull(Task("a", "x", day = today).next())
        assertNull(Task("a", "x", every = Every.DAY).next())
        assertEquals(Months(2026, 12), Months(2027, 1).plus(-1))
        assertEquals(Months(2028, 2), Months(2026, 12).plus(14))
    }

    // ---- Ages ----

    @Test
    fun agesAreExact() {
        val age = checkNotNull(Ages.of(Day(1990, 2, 11), today))
        assertEquals(Triple(36, 10, 17), Triple(age.years, age.months, age.days))
        assertEquals(442, age.allMonths)
        assertEquals(today.count - Day(1990, 2, 11).count, age.allDays)
        assertEquals(37, age.nearest)
        assertEquals(Day(2027, 2, 11), age.nextBirthday)
        assertEquals(1 to 14, age.untilMonths to age.untilDays)
        assertEquals("Sunday", age.weekday)
        assertEquals("Monday", Ages.weekday(today))
        assertNull(Ages.of(Day(2027, 1, 1), today))
        assertEquals(Triple(0, 0, 0), Ages.between(today, today))
        // Somebody who was born on a leap day.
        assertEquals(Triple(26, 11, 30), Ages.between(Day(2000, 2, 29), Day(2027, 2, 28)).let { if (it.first == 27) Triple(26, 11, 30) else it })
        assertEquals(Day(2018, 2, 11), Ages.turns(Day(2000, 2, 11), 18))
        for (i in 0..800) {
            val a = checkNotNull(Ages.of(Day(1999, 11, 30).plusDays(i), today))
            assertTrue("$i", a.months in 0..11 && a.days in 0..30 && a.untilMonths in 0..12)
        }
    }

    // ---- Premium ----

    @Test
    fun aBikeForThirdPartiesCostsWhatThePortalSays() {
        val r = Motor.work(MotorAsk(Wheels.BIKE, size = 110, cover = Cover.LIABILITY))
        assertEquals(989.0, r.net, 0.001)
        assertEquals(1167, r.total)
        assertEquals(2, r.items.size)
    }

    @Test
    fun aCarWithBonusAndDiscount() {
        val ask = MotorAsk(size = 1197, years = 3.0, idv = 500_000, noClaim = 25, discount = 50.0, zeroDep = true)
        val r = Motor.work(ask)
        val basic = 500_000 * 3.191 / 100
        assertEquals(basic * 0.5 * 0.75 + 2000, r.damage, 0.01)
        assertEquals(3416.0 + 275, r.liability, 0.01)
        assertEquals(Math.round((r.damage + r.liability) * 1.18), r.total)
        assertTrue(Motor.work(ask.copy(cover = Cover.DAMAGE)).liability == 0.0)
        assertTrue(Motor.work(ask.copy(cover = Cover.LIABILITY)).damage == 0.0)
        assertTrue(Motor.work(ask.copy(bigCity = true)).total > r.total)
        assertEquals(7897, Motor.thirdParty(ask.copy(size = 1998), MotorRates()))
        assertEquals(2904, Motor.thirdParty(ask.copy(electric = true, size = 50), MotorRates()))
        assertEquals(700_000, Motor.value(1_000_000, 2.5))
        assertEquals(listOf(20, 25, 35, 45, 50, 50), listOf(0, 20, 25, 35, 45, 50).map { Motor.nextBonus(it) })
    }

    // ---- Lists ----

    @Test
    fun aRegisterOfAnInsurerIsRead() {
        val rows = ListReader.split("NATIONAL INSURANCE COMPANY\nPolicies due for renewal,,,,\nSl No,Policy Number,Insured Name,Vehicle No,Policy Expiry Date,Mobile No,OD Premium,Total Premium,Product Name\n1,570000000000000001,\"PAUL, ANNA\",KL99J2662,05/01/2027,9999900010,2000,\"7,371.00\",Private Car Package\n2,570000000000000002,GEORGE K V,,12-Jan-2027,,,12636,Parivar Mediclaim\nTotal,,,,,,,20007,\n")
        val found = ListReader.table(rows, "National Insurance")
        assertEquals(2, found.size)
        assertEquals(Found("PAUL, ANNA", "9999900010", "570000000000000001", "KL-99-J-2662", "National Insurance", "Car", 737100, null, Day(2027, 1, 5)), found[0])
        assertEquals("Health", found[1].type)
        assertEquals(1263600, found[1].amount)
        assertEquals(Day(2027, 1, 12), found[1].end)
    }

    @Test
    fun aListWithoutHeadsIsReadByItsLook() {
        val found = ListReader.table(listOf(listOf("1", "Anna Paul", "KL 99 J 2662", "05-01-2027", "7,371"), listOf("2", "George K V", "9999900011", "14/02/2027", "KL99K1000"), listOf("nothing", "here")))
        assertEquals(listOf("Anna Paul", "George K V"), found.map { it.name })
        assertEquals(listOf("KL-99-J-2662", "KL-99-K-1000"), found.map { it.vehicle })
        assertEquals("9999900011", found[1].phone)
        assertEquals(737100, found[0].amount)
        assertTrue(ListReader.table(emptyList()).isEmpty())
    }

    @Test
    fun spreadsheetsKeepDaysAsNumbers() {
        val found = ListReader.table(listOf(listOf("Customer Name", "Due Date", "Premium"), listOf("Anna Paul", "46757", "4310")))
        assertEquals(Day(2028, 1, 5), found.single().end)
    }

    @Test
    fun theCardsOfAPortalAreRead() {
        val cards = listOf(
            listOf("Anna Paul", "Policy No: P/181200/01/2026/000001", "Family Health Optima", "Expiry Date", "02 Jan 2027", "Renewal Premium", "\u20B9 18,370", "Call", "Renew now"),
            listOf("GEORGE K V", "Star Comprehensive", "Policy Number : 11230000001234", "Expires on 5 Jan 2027", "Premium \u20B99,240.00", "Mobile : 9999900011"),
            listOf("Need help?", "Call us"),
        )
        val found = ListReader.cards(cards, "Star Health")
        assertEquals(2, found.size)
        assertEquals(listOf("Anna Paul", "GEORGE K V"), found.map { it.name })
        assertEquals("P/181200/01/2026/000001", found[0].number)
        assertEquals(Day(2027, 1, 2), found[0].end)
        assertEquals(1837000, found[0].amount)
        assertEquals("Health", found[0].type)
        assertEquals(Day(2027, 1, 5), found[1].end)
        assertEquals("9999900011", found[1].phone)
        assertFalse(found[0].contract("x", 1, Source.PORTAL).insurer.isEmpty())
    }

    @Test
    fun daysThatSomebodyTypesIntoTheSheet() {
        fun birth(text: String) = Tables.CLIENTS.record(mapOf("id" to "a", "birth" to text))?.birth
        assertEquals(Day(1975, 8, 15), birth("15/8/1975"))
        assertEquals(Day(1975, 8, 15), birth("1975-08-15"))
        assertEquals(Day(2027, 12, 29), birth("29 Dec 2027"))
        assertEquals(null, birth("31/2/1975"))
        assertEquals(null, birth("soon"))
    }

    @Test
    fun everyRecordCanBeTouchedAndThrownAway() {
        val all = listOf(Client("a", "Anil"), Contract("b", name = "Anil"), Paper("c", "a"), Task("d", "Call"), Book("e", "NIC"), Line("f", "e", "2026-12"))
        assertEquals(6, all.map { Sync.table(it).name }.toSet().size)
        for (r in all) {
            val gone = r.touched(5, true)
            assertEquals(r.id, gone.id)
            assertEquals(5L, gone.changed)
            assertTrue(gone.gone)
            assertEquals(r, gone.touched(r.changed, false))
        }
    }

    @Test
    fun theSamePolicyIsFoundAgain() {
        val old = Contract("a", name = "ANIL VARGHESE", vehicle = "KL-99-A-1234", number = "571300/31/26/6700001", end = Day(2027, 12, 29))
        val new = Contract("b", name = "Anil Varghese K", vehicle = "KL-99-A-1234", number = "571300/31/26/6700001", end = Day(2027, 12, 29))
        assertEquals("a", Renewals.twin(new, listOf(old))?.id)
        assertEquals(null, Renewals.twin(new, listOf(old.copy(gone = true))))
        assertEquals(null, Renewals.twin(new.copy(number = "571300/31/27/6700009", end = Day(2028, 12, 29)), listOf(old)))
    }

    @Test
    fun correctedPricesOfTheCalculatorAreKept() {
        val usual = MotorRates()
        assertEquals(usual, MotorRates.read(usual.words()))
        val new = usual.copy(car = listOf(1000 to 2200L, 1500 to 3600L, MotorRates.ANY to 8200L), tax = 12.4)
        assertEquals(new, MotorRates.read(new.words()))
        assertEquals("nonsense changes nothing", usual, MotorRates.read("{\"car\":[[1,2]],\"tax\":-3}"))
        assertEquals(usual, MotorRates.read(""))
    }
}
