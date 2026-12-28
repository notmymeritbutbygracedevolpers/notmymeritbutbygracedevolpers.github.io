package app.printnest

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.render.FileKind
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The list of all files. Its switch belongs to Android, so a command moves it here instead of a finger. emulator.sh runs
 * this at the end and moves it back, because Android ends an app that loses this right.
 */
@RunWith(AndroidJUnit4::class)
class AllFilesTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, "all") }

    /** Every real phone has a download that was cut off. */
    @Before
    fun allow() {
        Support.shell("cp /sdcard/Pictures/photo-0.jpg $FOLDER/Holiday.jpg")
        Support.shell("dd if=$FOLDER/Ward-report.pdf of=$FOLDER/Half-bill.pdf bs=1000 count=30")
        val name = Support.context.packageName
        Support.shell(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) "appops set --uid $name MANAGE_EXTERNAL_STORAGE allow" else "pm grant $name android.permission.READ_EXTERNAL_STORAGE")
        assertTrue("Android does not hand out the right to see the files", Support.hooks.phone().allowed)
        // The way back from Android's settings.
        app.activityRule.scenario.moveToState(Lifecycle.State.STARTED).moveToState(Lifecycle.State.RESUMED)
    }

    @After
    fun tidyUp() {
        Support.shell("rm -f $FOLDER/Holiday.jpg $FOLDER/Half-bill.pdf $FOLDER/New-bill.pdf $FOLDER/Fresh-policy.pdf")
    }

    /** What an agent does all day: a policy is downloaded, and has to be there without a search. */
    @Test
    fun newFilesComeByThemselves() = walk.follow("files") {
        walk.start()
        walk.find("Recent files")
        walk.find("Half-bill.pdf")
        walk.shot("01-home")
        walk.tap("PDF")
        walk.find("Newest on this phone")
        walk.find("Half-bill.pdf")
        assertFalse("only PDFs were asked for", walk.names("Choose Holiday.jpg"))
        // Time for the small pictures. On old versions of Android a bad file among them must not spoil the others.
        Thread.sleep(5_000)
        walk.shot("02-pdfs")
        walk.find("Car-policy.pdf")
        Support.shell("cp $FOLDER/Car-policy.pdf $FOLDER/New-bill.pdf")
        // Older versions of Android only learn about new files from the app that has made them.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) Support.shell("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://$FOLDER/New-bill.pdf")
        walk.find("New-bill.pdf", 60)
        Thread.sleep(2_000)
        walk.shot("03-new-one")
        walk.tap("New-bill.pdf")
        walk.wait(PREVIEW, 60)
        walk.waitFor("Policy of ASHA THOMAS", 60)
        walk.shot("04-opened")
    }

    /** Nobody has to look for a new policy: the phone says that it is there, and one tap leads to printing it. */
    @Test
    fun aNewPolicyIsAnnounced() = walk.follow("arrival") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(Support.context.packageName, "android.permission.POST_NOTIFICATIONS")
        walk.start()
        val manager = Support.context.getSystemService(NotificationManager::class.java)
        fun told() = manager.activeNotifications.filter { it.notification.channelId == "policies" }
        manager.cancelAll()
        runBlocking {
            Support.hooks.settings().setArrivals(true)
            Support.hooks.settings().setLookedAt(System.currentTimeMillis())
        }
        Thread.sleep(1_500)
        Support.shell("cp $FOLDER/Ward-report.pdf $FOLDER/New-bill.pdf")
        Support.shell("cp $FOLDER/Car-policy.pdf $FOLDER/Fresh-policy.pdf")
        app.waitUntil(90_000) { runBlocking { Support.hooks.arrivals().look() }.let { Thread.sleep(500); told().isNotEmpty() } }
        val notice = told().single().notification
        assertEquals("the name on the policy is the title", "ASHA THOMAS", notice.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertTrue("it has a picture and buttons", notice.extras.get(Notification.EXTRA_PICTURE) != null && notice.actions.size == 3)
        walk.device.openNotification()
        Thread.sleep(2_500)
        Support.screenshot("all-05-announced")
        walk.device.pressBack()
        notice.contentIntent.send()
        walk.wait(PREVIEW, 60)
        walk.waitFor("Policy of ASHA THOMAS", 60)
        walk.shot("06-announced-opened")
        // The same file is not announced twice.
        manager.cancelAll()
        runBlocking { Support.hooks.arrivals().look() }
        assertTrue(told().isEmpty())
        runBlocking { Support.hooks.settings().setArrivals(false) }
    }

    /** A hundred new photos must not push the papers off the list. */
    @Test
    fun papersAndPhotosHaveTheirOwnPlaces() = runBlocking {
        val kinds = Support.hooks.phone().newest(1).map { it.kind }
        assertEquals(listOf(FileKind.PDF, FileKind.IMAGE).toSet(), kinds.toSet())
        assertEquals(2, kinds.size)
    }

    private companion object {
        const val FOLDER = "/sdcard/Download"
    }
}
