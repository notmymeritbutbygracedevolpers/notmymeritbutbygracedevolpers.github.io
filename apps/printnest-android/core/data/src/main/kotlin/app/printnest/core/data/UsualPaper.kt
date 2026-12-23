package app.printnest.core.data

import android.icu.util.TimeZone
import app.printnest.core.model.PaperSize
import app.printnest.core.model.Papers
import java.util.Locale

/**
 * The paper that is most likely in the tray, for as long as nothing has been printed yet.
 *
 * The clock of a phone knows the country. Its language does not: many phones far away from the United States
 * are set to "English (United States)", and their owners print on A4 all the same.
 */
object UsualPaper {
    fun here(zone: String = java.util.TimeZone.getDefault().id, language: Locale = Locale.getDefault()): PaperSize =
        Papers.defaultFor(country(zone) ?: language.country)

    private fun country(zone: String): String? = try {
        TimeZone.getRegion(zone).takeIf { it.length == COUNTRY_LETTERS }
    } catch (_: IllegalArgumentException) {
        // A clock that was set by hand, such as GMT+05:30, belongs to no country.
        null
    }

    private const val COUNTRY_LETTERS = 2
}
