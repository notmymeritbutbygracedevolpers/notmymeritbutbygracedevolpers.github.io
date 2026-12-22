package app.printnest

import android.os.Build
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Picking files through Android's own screens. emulator.sh has put Ward-report.pdf into Downloads and Timetable.pdf into Documents. */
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
        walk.tap("Timetable.pdf")
        walk.wait("Copies", 60)
    }
}
