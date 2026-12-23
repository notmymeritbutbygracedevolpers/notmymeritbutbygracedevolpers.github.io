package app.printnest

import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/** Picking files through Android's own screens. emulator.sh has put Ward-report.pdf into Downloads, Timetable.pdf into Documents and two photos into Pictures. */
@RunWith(AndroidJUnit4::class)
class FilesTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()
    private val walk by lazy { Walker(app, InstrumentationRegistry.getArguments().getString("look") ?: "phone") }

    /** Before Android 10 the list only knows files that a browser has downloaded, and the emulator has none of them. */
    @Test
    fun aDownloadIsTwoTapsAway() = walk.follow("download") {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        walk.start()
        walk.tap("PDF")
        val file = checkNotNull(walk.outside("Ward-report(\\.pdf)?", 40)) { "Android's list does not show the download" }
        Support.screenshot("30-android-downloads")
        file.click()
        walk.wait("Copies", 60)
    }

    /** The user connects a folder once. After that its newest files are in the app, on Home too. */
    @Test
    fun aConnectedFolderShowsItsNewestFiles() = walk.follow("folder") {
        // The file has just arrived, so it comes first.
        InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("touch /sdcard/Documents/Timetable.pdf").close()
        walk.start()
        walk.tap("Files")
        walk.wait("Newest in your folders")
        walk.tap("Add a folder")
        walk.shot("31-add-folder")
        walk.tap("Another folder")
        val use = checkNotNull(walk.outside("use this folder|select|allow access to.*", 40)) { "Android does not offer the folder" }
        Support.screenshot("32-android-folder")
        use.click()
        // Newer versions of Android ask once more.
        walk.outside("allow", 6)?.click()
        walk.wait("Timetable.pdf", 40)
        walk.shot("33-files-folder")
        app.runOnUiThread { app.activity.onBackPressedDispatcher.onBackPressed() }
        walk.wait("Recent files")
        walk.wait("Timetable.pdf")
        walk.shot("34-home-files")
        app.onAllNodesWithText("Timetable.pdf").onFirst().assertIsDisplayed()
        walk.tap("Timetable.pdf")
        walk.wait("Copies", 60)
    }

    /** Android's own photo picker. Older versions of Android show their file list instead. */
    @Test
    fun severalPhotosComeFromAndroidsPicker() = walk.follow("picker") {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU)
        walk.start()
        walk.tap("Create")
        walk.tap("Photo page")
        walk.wait("Choose photos")
        walk.shot("35-photo-page-empty")
        walk.tap("Choose photos")
        val first = walk.device.wait(Until.hasObject(By.desc(PHOTO)), 40_000)
        Support.screenshot("36-android-photos")
        check(first == true) { "Android shows no photos" }
        walk.device.findObjects(By.desc(PHOTO)).take(2).forEach { it.click() }
        checkNotNull(walk.outside("(add|done|select).*", 20)) { "no button to take the photos" }.click()
        walk.waitForName("Page 1 of 1, 2 photos", 60)
    }

    private companion object {
        val PHOTO: Pattern = Pattern.compile("photo.* taken.*", Pattern.CASE_INSENSITIVE)
    }
}
