package app.printnest.render.share

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.PhoneLookup
import androidx.core.content.ContextCompat
import app.printnest.core.model.shielded
import app.printnest.core.policy.Person
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** The contacts of this phone. They are read when the user wants to pick one, and they never leave the phone. */
@Singleton
class PhoneBook @Inject constructor(@ApplicationContext private val context: Context) {
    private var known: List<Person> = emptyList()
    private var readAt = -KEEP_MS

    val allowed: Boolean get() = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Everybody with a phone number. Empty without the permission. */
    suspend fun people(): List<Person> {
        if (!allowed) return emptyList()
        if (SystemClock.elapsedRealtime() - readAt < KEEP_MS) return known
        known = withContext(Dispatchers.IO) { read() }
        readAt = SystemClock.elapsedRealtime()
        return known
    }

    /** What leads to the contact with this [number], also after contacts were joined. Empty when nobody has it, or without the permission. */
    suspend fun key(number: String): String {
        if (!allowed || number.isBlank()) return ""
        return withContext(Dispatchers.IO) {
            try {
                shielded({ IOException(it) }) {
                    context.contentResolver.query(Uri.withAppendedPath(PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number)), arrayOf(PhoneLookup.LOOKUP_KEY), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }.orEmpty()
                }
            } catch (_: IOException) {
                // The contacts app does not answer right now. The page offers a new contact instead.
                ""
            }
        }
    }

    private fun read(): List<Person> = try {
        shielded({ IOException(it) }) {
            val numbers = LinkedHashMap<String, LinkedHashSet<String>>()
            context.contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, "${Phone.DISPLAY_NAME} COLLATE NOCASE")?.use { c ->
                while (c.moveToNext()) {
                    val number = c.getString(1).orEmpty().filter { it.isDigit() || it == '+' }
                    if (number.length >= SHORTEST) numbers.getOrPut(c.getString(0).orEmpty().ifBlank { number }) { LinkedHashSet() } += number
                }
            }
            numbers.map { (name, all) -> Person(name, all.distinctBy { it.takeLast(TEN) }) }
        }
    } catch (_: IOException) {
        // The contacts app does not answer right now. Numbers can still be typed.
        emptyList()
    }

    private companion object {
        const val KEEP_MS = 60_000L
        const val SHORTEST = 7
        const val TEN = 10
    }
}
