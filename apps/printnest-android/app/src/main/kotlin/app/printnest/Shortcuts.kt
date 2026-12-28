package app.printnest

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import app.printnest.core.data.Doors

/** A page that can be opened by holding the icon of the app. */
internal class Shortcut(val page: String, val name: Int, val icon: Int)

internal object Shortcuts {
    fun set(context: Context, all: List<Shortcut>) {
        val list = all.mapIndexed { i, s -> ShortcutInfoCompat.Builder(context, s.page).setShortLabel(context.getString(s.name)).setIcon(IconCompat.createWithResource(context, s.icon)).setIntent(Doors.intent(context, s.page)).setRank(i).build() }
        try {
            if (!ShortcutManagerCompat.setDynamicShortcuts(context, list)) return
        } catch (_: IllegalStateException) {
            // Right after the phone was switched on nobody may set them yet. The next start of the app does it.
        }
    }
}
