package app.printnest.core.model

import java.io.IOException
import java.util.concurrent.CancellationException

/**
 * Runs code that leans on a library, on a driver or on another app. All of them answer odd data with unchecked errors
 * now and then, and one of those would end the app. [to] turns it into an error that the caller is prepared for.
 */
@Suppress("TooGenericExceptionCaught")
inline fun <T> shielded(to: (RuntimeException) -> Exception, block: () -> T): T = try {
    block()
} catch (e: CancellationException) {
    throw e
} catch (e: RuntimeException) {
    throw to(e)
}

/** True when something could not be written because the phone has no free storage left. */
val Throwable.isStorageFull: Boolean
    get() = generateSequence(this) { it.cause }.take(MAX_CAUSES).any { e -> FULL.any { it in e.message.orEmpty() } }

/** What to tell when a file on this phone could not be read or written. */
fun IOException.asFileError(): PrintError = if (isStorageFull) PrintError.StorageFull else PrintError.Unexpected(message.orEmpty())

/** What to tell when work on the PDF [name] did not end well: the phone is full, or else the PDF is damaged. */
fun IOException.asPdfError(name: String): PrintError = if (isStorageFull) PrintError.StorageFull else PrintError.CorruptFile(name)

/** What to tell when something goes wrong that nobody has foreseen. */
fun Throwable.asPrintError(): PrintError = when (this) {
    is PrintException -> error
    is IOException -> asFileError()
    is OutOfMemoryError -> PrintError.NotEnoughMemory
    else -> PrintError.Unexpected(message.orEmpty())
}

private const val MAX_CAUSES = 8
private val FULL = listOf("ENOSPC", "No space left", "EDQUOT")
