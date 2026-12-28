package app.printnest.print.service

import app.printnest.core.model.ColorMode
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/** How somebody else wants a document to be printed, for example a customer of the print desk. */
data class PrintWish(val copies: Int, val color: ColorMode, val twoSided: Boolean)

/** Holds the wishes until the preview of the document opens and takes them over. */
@Singleton
class PrintWishes @Inject constructor() {
    private val waiting = ConcurrentHashMap<String, PrintWish>()

    fun put(document: String, wish: PrintWish) {
        waiting[document] = wish
    }

    fun of(document: String): PrintWish? = waiting[document]
}
