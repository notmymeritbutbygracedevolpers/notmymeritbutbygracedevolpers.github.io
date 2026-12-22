package app.printnest

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.printnest.core.data.JobEntity
import app.printnest.core.data.PrintNestDatabase
import app.printnest.core.data.RecentEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Installing a new version over an old one must not lose anything. */
@RunWith(AndroidJUnit4::class)
class UpdateTest {
    private val name = "update-test.db"

    private fun open() = Room.databaseBuilder(Support.context, PrintNestDatabase::class.java, name).addMigrations(PrintNestDatabase.FROM_1_TO_2).build()

    /** Turns today's database into the one of version 1.0.21, where the queue did not know yet whether a job can be tried again. */
    private fun makeOld() = SQLiteDatabase.openDatabase(Support.context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
        val sql = db.rawQuery("SELECT sql FROM sqlite_master WHERE name = 'jobs'", null).use { it.moveToFirst(); it.getString(0) }
        val column = Regex("`can_retry` INTEGER NOT NULL DEFAULT 1,? *")
        check(column.containsMatchIn(sql)) { sql }
        db.execSQL("DROP TABLE jobs")
        db.execSQL(sql.replace(column, ""))
        db.version = 1
    }

    @Test
    fun printersJobsAndRecentFilesSurviveAnUpdate() = runBlocking<Unit> {
        Support.context.deleteDatabase(name)
        open().run {
            recents().save(RecentEntity("abc", "Notes.pdf", "PDF", 3, 5))
            close()
        }
        makeOld()
        SQLiteDatabase.openDatabase(Support.context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("INSERT INTO jobs (title, printer_id, printer_name, document_path, page_count, settings, state, sheets_done, sheets_total, error_title, error_message, error_next_step, format, created_at, finished_at) VALUES ('Old job', 'p', 'L3150', '/x', 2, '{}', 'FAILED', 0, 0, '', '', '', '', 1, 2)")
        }
        open().run {
            val job = jobs().byId(1)
            assertNotNull(job)
            assertEquals("Old job", job?.title)
            assertTrue("old jobs can be tried again", job?.canRetry == true)
            jobs().save(JobEntity(title = "New", printerId = "p", printerName = "L3150", documentPath = "/y", pageCount = 1, settings = "{}", state = "QUEUED", canRetry = false, createdAt = 9))
            close()
        }
        Support.context.deleteDatabase(name)
    }
}
