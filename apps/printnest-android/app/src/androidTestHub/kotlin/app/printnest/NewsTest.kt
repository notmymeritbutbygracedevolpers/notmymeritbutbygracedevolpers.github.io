package app.printnest

import android.app.Notification
import android.app.NotificationManager
import android.os.Build
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.printnest.hub.data.minuteNow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The hub speaks up by itself: in the morning, before a policy ends, and at the minute of a job. */
@RunWith(AndroidJUnit4::class)
class NewsTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val hub by lazy { HubWalker(app) }
    private val walk get() = hub.walk
    private val manager get() = Support.context.getSystemService(NotificationManager::class.java)

    /** What the app says. Android adds a notice of its own that holds them together as soon as there are four. */
    private fun told() = manager.activeNotifications.filter { it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }

    @Test
    fun thePhoneTellsWhatIsDue() = walk.follow("news") {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(Support.context.packageName, "android.permission.POST_NOTIFICATIONS")
        hub.start()
        Agency.fill()
        manager.cancelAll()
        runBlocking {
            Agency.hooks.store().save(Agency.jobNow(minuteNow()))
            Agency.hooks.prefs().change { it.copy(morning = true, morningMinute = 0, steps = listOf(30, 15, 7, 3, 1, 0)) }
            Agency.hooks.prefs().setTold(emptySet())
            Agency.hooks.reminders().look()
        }
        app.waitUntil(20_000) { told().size >= 4 }
        val shown = told().associate { it.tag to it.notification }
        assertNotNull("the notice of the morning", shown["morning"])
        assertTrue("the policy that ends today: ${shown.keys}", "contract-1" in shown)
        assertTrue("the policy that ends in three days: ${shown.keys}", "contract-2" in shown)
        val job = shown.values.first { it.extras.getCharSequence(Notification.EXTRA_TITLE).toString() == "Send the policy to Mary" }
        assertEquals("jobs", job.channelId)
        for (notice in shown.values) assertTrue("each has a picture, buttons and a page behind it", notice.extras.get(Notification.EXTRA_PICTURE) != null && notice.contentIntent != null && notice.actions.isNotEmpty())
        walk.device.openNotification()
        Thread.sleep(2_500)
        Support.screenshot("hub-50-notices")
        walk.device.swipe(walk.device.displayWidth / 2, walk.device.displayHeight * 4 / 5, walk.device.displayWidth / 2, walk.device.displayHeight / 4, 20)
        Thread.sleep(1_200)
        Support.screenshot("hub-51-notices-more")
        walk.device.pressBack()
        // The button of a notice leads straight to the message for the customer.
        checkNotNull(shown["contract-2"]).actions.first().actionIntent.send()
        walk.wait("Words for the customer", 40)
        walk.waitFor("Mathew Varghese")
        walk.shot("52-notice-opened")
        // Nothing is told twice on one day.
        manager.cancelAll()
        runBlocking { Agency.hooks.reminders().look() }
        Thread.sleep(1_000)
        assertEquals(emptyList<String>(), told().map { it.tag })
    }
}
