package app.printnest.core.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/** Ways to a certain page of the app, for notices, widgets and shortcuts. */
object Doors {
    const val ACTION = "app.printnest.action.OPEN"
    const val PAGE = "app.printnest.extra.PAGE"
    private const val WINDOW = "app.printnest.MainActivity"

    fun intent(context: Context, page: String): Intent = Intent(ACTION).setClassName(context, WINDOW).putExtra(PAGE, page).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun pending(context: Context, page: String): PendingIntent = PendingIntent.getActivity(context, page.hashCode(), intent(context, page), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** The page that [intent] asks for. Any app can send such an intent, so only plain names come through, and the app opens only the ones that it knows. */
    fun page(intent: Intent?): String? = intent?.takeIf { it.action == ACTION }?.getStringExtra(PAGE)?.takeIf { PLAIN.matches(it) }

    private val PLAIN = Regex("^[a-z]{2,12}(?:/[A-Za-z0-9,_-]{1,400})?$")
}
