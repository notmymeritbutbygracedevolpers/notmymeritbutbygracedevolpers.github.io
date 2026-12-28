package app.printnest.render.cover

import android.content.Context
import app.printnest.core.policy.Lesson
import app.printnest.core.policy.Lessons
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** What the user has shown the app about the papers of the insurers. It stays on this phone. */
@Singleton
class LessonShelf @Inject constructor(@ApplicationContext context: Context) {
    private val file = File(context.filesDir, "lessons.txt")
    private val door = Mutex()
    private var known: List<Lesson>? = null

    suspend fun all(): List<Lesson> = door.withLock { held() }

    suspend fun add(lesson: Lesson) = door.withLock { keep(Lessons.with(held(), lesson)) }

    /** Forgets everything about one insurer, because something wrong was shown. */
    suspend fun forget(insurer: String) = door.withLock { keep(held().filter { it.insurer != insurer }) }

    private suspend fun held(): List<Lesson> = known ?: withContext(Dispatchers.IO) {
        try {
            if (file.exists()) Lessons.read(file.readText()) else emptyList()
        } catch (_: IOException) {
            // Without the file the app reads as it did before anything was shown to it.
            emptyList()
        }
    }.also { known = it }

    private suspend fun keep(lessons: List<Lesson>) {
        known = lessons
        withContext(Dispatchers.IO) {
            val fresh = File(file.path + ".new")
            try {
                fresh.writeText(Lessons.write(lessons))
                if (!fresh.renameTo(file)) fresh.delete()
            } catch (_: IOException) {
                // The phone is full. The lesson counts until the app is closed.
                fresh.delete()
            }
        }
    }
}
