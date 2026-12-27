package app.printnest.core.model

/** Endings of the files that the app opens or writes. */
private val ENDINGS = setOf(
    "pdf", "doc", "docx", "docm", "dotx", "odt", "rtf", "txt", "text", "log", "md", "csv", "tsv", "xls", "xlsx", "xlsm", "ods", "ppt", "pptx", "ppsx", "odp", "html", "htm", "xml", "json",
    "jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "heif", "avif", "tif", "tiff", "psd", "svg", "ai", "eps",
)

/** What no storage takes in the name of a file. */
private const val FORBIDDEN = "/\\:*?\"<>|"
private const val LONGEST = 60

/** The title of a document without the ending of a file. "K.M. Varghese" stays whole, because "Varghese" is no kind of file. */
fun String.withoutEnding(): String = if (substringAfterLast('.', "").lowercase() in ENDINGS) substringBeforeLast('.') else this

/** A name for a file that every storage takes. Letters of all languages stay, together with the signs around them that Malayalam and Hindi need. */
fun String.asFileName(): String {
    val clean = map { if (it.isISOControl() || it in FORBIDDEN) '_' else it }.joinToString("").trim(' ', '.').take(LONGEST)
    // A picture letter consists of two halves. Half of one is no letter at all.
    return clean.dropLastWhile { it.isHighSurrogate() }.trim(' ', '.').ifBlank { "document" }
}
