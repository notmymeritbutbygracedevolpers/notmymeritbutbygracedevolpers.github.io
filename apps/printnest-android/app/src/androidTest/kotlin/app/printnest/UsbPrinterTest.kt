package app.printnest

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbManager
import android.os.SystemClock
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import app.printnest.core.model.JobState
import app.printnest.core.model.PageLanguage
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.Quality
import app.printnest.print.service.CableState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.FixMethodOrder
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.MethodSorters
import java.net.Socket
import java.util.regex.Pattern

/**
 * Prints over the USB port of the phone. ci/usb_printer.py plays an Epson L3150 there: Android sees it as a real device,
 * and everything goes through Android's own USB code. The steps depend on each other, so they run in the order of their names.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class UsbPrinterTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "usb") }

    /** Works the printer from outside: plug, unplug, pause, resume, save NAME, state. */
    private fun printer(command: String): String = Socket(HOST, 9200).use { s ->
        s.getOutputStream().write("$command\n".toByteArray())
        s.getInputStream().bufferedReader().readLine().orEmpty()
    }

    private val cable: CableState get() = Support.hooks.cable().state.value
    private fun waitForCable(seconds: Long, test: (CableState) -> Boolean) = runBlocking { withTimeout(seconds * 1000) { Support.hooks.cable().state.first(test) } }
    private fun ready(): Printer = runBlocking {
        val state = waitForCable(20) { it is CableState.Ready } as CableState.Ready
        checkNotNull(Support.hooks.printers().byId(state.printerId))
    }

    private fun start(name: String, printer: Printer, settings: PrintSettings = PrintSettings()): Long = runBlocking {
        val document = Support.open(name)
        Support.hooks.manager().submit(document.title, printer, Support.hooks.documents().pdf(document.id), document.pageCount, settings)
    }

    private fun job(id: Long, seconds: Long, test: (PrintJob) -> Boolean): PrintJob = runBlocking {
        try {
            withTimeout(seconds * 1000) { checkNotNull(Support.hooks.jobs().watch(id).first { it != null && test(it) }) }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw AssertionError("the job is ${Support.hooks.jobs().byId(id)}, the cable $cable, the printer ${printer("state")}", e)
        }
    }

    /** Presses the button of a question that Android itself asks. [always] ticks the box that makes Android remember the answer. */
    private fun answer(picture: String, always: Boolean) {
        val ok = checkNotNull(walk.device.wait(Until.findObject(By.res("android:id/button1")), 20_000)) { "Android asks nothing, the cable is $cable" }
        if (always) checkNotNull(walk.device.findObject(By.checkable(true))) { "no box to tick" }.click()
        Support.screenshot("usb-$picture")
        ok.click()
    }

    @Test
    fun step1_aNewPrinterIsReadyAfterOneQuestion() = walk.follow("1") {
        walk.start()
        waitForCable(20) { it is CableState.NeedsPermission }
        walk.wait("EPSON L3150 Series")
        walk.shot("01-home-plugged-in")
        val pressed = SystemClock.elapsedRealtime()
        walk.tap("Allow and connect")
        answer("02-android-asks", always = false)
        val found = ready()
        println("RAN: ready ${SystemClock.elapsedRealtime() - pressed} ms after the button")
        assertEquals("EPSON L3150 Series", found.capabilities.makeAndModel)
        assertEquals(PageLanguage.ESCPR, found.capabilities.language)
        assertTrue("colour", found.capabilities.color)
        walk.wait("On the USB cable")
        walk.shot("03-home-ready")
        walk.tap("Printers")
        walk.wait("EPSON L3150 Series")
        walk.shot("04-printers")
    }

    @Test
    fun step2_pagesArePrintedFromTheScreen() = walk.follow("2") {
        walk.start()
        ready()
        printer("save usb-nothing")
        Support.share(app.activity, Support.file("ten.pdf"))
        walk.wait("Copies", 60)
        Thread.sleep(2_000)
        walk.shot("05-preview")
        walk.tap("Print")
        printed(180)
        walk.wait(PRINTED, 60)
        walk.shot("06-printed")
        println("RAN: ${printer("save usb-text")}")
    }

    @Test
    fun step3_aBorderlessPhoto() {
        val printer = ready()
        val small = printer.capabilities.papers.first { it.widthMm in 101f..102f && it.heightMm in 152f..153f }
        val id = start("photo.jpg", printer, PrintSettings(paper = small, borderless = true, mediaType = "photographic-glossy", quality = Quality.HIGH))
        Support.expect(job(id, 120) { it.state.finished }, JobState.SENT)
        println("RAN: ${printer("save usb-photo")}")
    }

    /** Version 1.0.21 gave up after ten seconds without an answer, and sent the same data again. That spoiled the print. */
    @Test
    fun step4_anEmptyPaperTrayIsWaitedFor() = walk.follow("4") {
        walk.start()
        val printer = ready()
        val id = start("ten.pdf", printer, PrintSettings(pageRange = "1-4"))
        job(id, 60) { it.state == JobState.SENDING }
        printer("pause")
        val waiting = job(id, 60) { it.state == JobState.NEEDS_ATTENTION }
        walk.tap("Queue")
        walk.waitFor(waiting.errorTitle)
        walk.shot("07-no-paper")
        println("RAN: the app says ${waiting.errorTitle}")
        assertEquals("Out of paper", waiting.errorTitle)
        Thread.sleep(25_000)
        printer("resume")
        Support.expect(job(id, 180) { it.state.finished }, JobState.SENT)
        println("RAN: ${printer("save usb-paper")}")
    }

    @Test
    fun step5_aPulledCableIsExplainedAndTheJobCanBeRepeated() = walk.follow("5") {
        walk.start()
        val printer = ready()
        val id = start("ten.pdf", printer)
        job(id, 60) { it.state == JobState.SENDING }
        delayed(1_500) { printer("unplug") }
        val failed = job(id, 30) { it.state.finished }
        Support.expect(failed, JobState.FAILED)
        println("RAN: ${failed.errorTitle}. ${failed.errorMessage} ${failed.errorNextStep}")
        waitForCable(10) { it is CableState.Empty }
        walk.tap("Queue")
        walk.waitFor(failed.errorTitle)
        walk.shot("08-unplugged")
        println("RAN: ${printer("save usb-cut")}")
        // Now Android itself offers PrintNest for this printer. The box makes it remember.
        printer("plug")
        answer("09-android-offers", always = true)
        val again = ready()
        assertEquals("it is the same printer, not a second one", printer.id, again.id)
        walk.tap("Queue")
        walk.tap("Try again")
        Support.expect(job(id, 180) { it.state.finished && it.state != JobState.FAILED }, JobState.SENT)
        println("RAN: ${printer("save usb-again")}")
    }

    /** "Next time without any errors": no question any more, no tap, ready in seconds. */
    @Test
    fun step6_nextTimeItConnectsByItself() = walk.follow("6") {
        walk.start()
        printer("unplug")
        waitForCable(10) { it is CableState.Empty }
        val before = SystemClock.elapsedRealtime()
        printer("plug")
        val printer = ready()
        println("RAN: ready ${SystemClock.elapsedRealtime() - before} ms after plugging in")
        walk.wait("On the USB cable")
        walk.shot("10-next-time")
        Support.expect(job(start("photo.jpg", printer), 120) { it.state.finished }, JobState.SENT)
        println("RAN: ${printer("save usb-next")}")
    }

    @Test
    fun step7_afterACancelledJobTheNextOneIsClean() {
        val printer = ready()
        val id = start("ten.pdf", printer)
        runBlocking { withTimeout(60_000) { Support.hooks.manager().progress.first { (it[id] ?: 0f) > 0.15f } } }
        Support.hooks.manager().cancel(id)
        assertEquals(JobState.CANCELLED, job(id, 30) { it.state.finished }.state)
        Support.expect(job(start("ten.pdf", printer, PrintSettings(pageRange = "5")), 120) { it.state.finished }, JobState.SENT)
        println("RAN: ${printer("save usb-cancel")}")
    }

    /** Many people have a second printing app, and that one can still hold the printer. Then PrintNest takes over, or says what to do. */
    @Test
    fun step7b_anotherAppHoldsThePrinter() {
        val printer = ready()
        val manager = Support.context.getSystemService(UsbManager::class.java)
        val device = manager.deviceList.values.first { it.vendorId == 0x04B8 }
        val part = (0 until device.interfaceCount).map { device.getInterface(it) }.first { it.interfaceClass == UsbConstants.USB_CLASS_PRINTER }
        val other = checkNotNull(manager.openDevice(device))
        check(other.claimInterface(part, true))
        val id = start("photo.jpg", printer)
        val first = job(id, 120) { it.state.finished }
        println("RAN: another app holds the printer, the job is ${first.state} ${first.errorTitle}")
        other.releaseInterface(part)
        other.close()
        if (first.state == JobState.FAILED) {
            assertEquals("Another app has the printer", first.errorTitle)
            runBlocking { Support.hooks.manager().again(id).join() }
            Support.expect(job(id, 120) { it.state.finished && it.state != JobState.FAILED }, JobState.SENT)
        } else {
            Support.expect(first, JobState.SENT)
        }
        println("RAN: ${printer("save usb-shared")}")
    }

    private fun printed(seconds: Long = 120) {
        walk.allowNotifications { walk.shows("Print queue") || walk.shows(PRINTING) || walk.shows(PRINTED) }
        val id = runBlocking { Support.hooks.jobs().jobs.first { it.isNotEmpty() }.first().id }
        Support.expect(job(id, seconds) { it.state.finished }, JobState.SENT)
    }

    @Test
    fun step8_theHelpPageShowsThePrinterAndPrintsATestPage() = walk.follow("8") {
        walk.start()
        ready()
        walk.tap("Printer details")
        walk.wait("Print test page")
        app.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Help with the USB cable"))
        walk.tap("Help with the USB cable")
        walk.wait("EPSON L3150 Series is ready")
        walk.wait("Printer, 04b8:1143")
        walk.shot("11-help")
        walk.tap("Print test page")
        printed()
        println("RAN: ${printer("save usb-test-page")}")
    }

    /** From four photos to paper: the page keeps its true size, so its margin of 5 mm is there on the paper. */
    @Test
    fun step9_aPhotoPageIsPrintedInItsTrueSize() = walk.follow("9") {
        walk.start()
        ready()
        Support.share(app.activity, *Array(4) { Support.file("photo-$it.jpg") })
        walk.waitForName("Page 1 of 1, 4 photos", 60)
        walk.tap("Another arrangement")
        walk.tap("Continue to print")
        walk.wait("Copies", 90)
        Thread.sleep(2_000)
        walk.shot("12-photo-page")
        walk.tap("Print")
        printed()
        println("RAN: ${printer("save usb-photo-page")}")
    }

    /** The scanner half of the same cable: a quick look first, then the page in fine quality, and the printer can print right after it. */
    @Test
    fun step9b_theGlassIsScannedOverTheCable() = walk.follow("9b") {
        runBlocking { Support.hooks.shelf().clear() }
        walk.start()
        ready()
        walk.tap("Scan")
        walk.wait("On the USB cable, ready to scan", 30)
        walk.shot("13-scan-hub")
        walk.tap("On the USB cable, ready to scan")
        walk.wait("Look first", 60)
        walk.tap("Look first")
        app.waitUntil(120_000) { !walk.shows("Taking a quick look") && walk.shows("Look first") }
        Thread.sleep(1_500)
        walk.shot("14-scan-looked")
        walk.tap("Scan")
        runBlocking { withTimeout(180_000) { Support.hooks.shelf().pile.first { it != null && it.pages.isNotEmpty() } } }
        walk.wait("Filters", 60)
        Thread.sleep(1_500)
        walk.shot("15-scan-page")
        println("RAN: the scanner was asked for ${printer("scans")}")
        val page = runBlocking { Support.hooks.shelf().open().pages.first() }
        val scan = app.printnest.render.ImageTools.decode(Support.hooks.shelf().file(page), app.printnest.render.ImageTools.PRINT_PIXELS)
        assertTrue("${scan.width} x ${scan.height}", scan.width > 1500 && scan.height > 1500)
        Support.expect(job(start("photo.jpg", ready()), 120) { it.state.finished }, JobState.SENT)
        println("RAN: ${printer("save usb-after-scan")}")
        runBlocking { Support.hooks.shelf().clear() }
    }

    /** The switch on Home: off means that the app leaves the cable alone, on brings the printer back at once. */
    @Test
    fun step9c_theCableCanBeSwitchedOffAndOn() = walk.follow("9c") {
        walk.start()
        ready()
        app.onAllNodes(androidx.compose.ui.test.isToggleable()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        waitForCable(10) { it is CableState.Off }
        walk.wait("Not ready", 20)
        walk.shot("16-cable-off")
        app.onAllNodes(androidx.compose.ui.test.isToggleable()).onFirst().performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        ready()
        walk.wait("On the USB cable", 20)
        walk.shot("17-cable-on")
    }

    private fun delayed(ms: Long, action: () -> Unit) = runBlocking {
        delay(ms)
        action()
    }
}
