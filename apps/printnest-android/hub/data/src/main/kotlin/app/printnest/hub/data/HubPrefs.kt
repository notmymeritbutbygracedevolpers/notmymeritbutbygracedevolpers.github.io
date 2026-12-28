package app.printnest.hub.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.printnest.core.hub.Reminders
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** What the user has set in the hub. */
data class HubSettings(
    /** The app greets with this name. Empty until the user has typed one. */
    val name: String = "", val welcomed: Boolean = false,
    /** Every morning at this minute of the day a notice says what is to be done. */
    val morning: Boolean = true, val morningMinute: Int = 8 * 60 + 30,
    /** So many days before the end of a policy a notice comes for it alone. */
    val steps: List<Int> = Reminders.STEPS,
    /** Printed policies go into the register by themselves. */
    val writeLines: Boolean = true,
    /** The app asks for the screen lock of the phone when it is opened. */
    val lock: Boolean = false,
    /** The web app of the user's own Google Sheet, and when it was asked last. The [stamp] is the clock over there. */
    val sheet: String = "", val sheetName: String = "", val sheetPage: String = "", val stamp: Long = 0, val syncedAt: Long = 0, val syncTrouble: String = "",
    /** Papers and photos go into the user's Google Drive as well. */
    val drive: Boolean = true,
)

private val Context.hub: DataStore<Preferences> by preferencesDataStore(name = "hub")

@Singleton
class HubPrefs @Inject constructor(@ApplicationContext private val context: Context) {
    private val name = stringPreferencesKey("name")
    private val welcomed = booleanPreferencesKey("welcomed")
    private val morning = booleanPreferencesKey("morning")
    private val morningMinute = intPreferencesKey("morning_minute")
    private val steps = stringPreferencesKey("steps")
    private val writeLines = booleanPreferencesKey("write_lines")
    private val lock = booleanPreferencesKey("lock")
    private val sheet = stringPreferencesKey("sheet")
    private val sheetName = stringPreferencesKey("sheet_name")
    private val sheetPage = stringPreferencesKey("sheet_page")
    private val stamp = longPreferencesKey("stamp")
    private val syncedAt = longPreferencesKey("synced_at")
    private val syncTrouble = stringPreferencesKey("sync_trouble")
    private val drive = booleanPreferencesKey("drive")
    private val told = stringPreferencesKey("told")
    private val rates = stringPreferencesKey("motor_rates")
    private val ownPages = stringPreferencesKey("own_pages")

    val settings: Flow<HubSettings> = context.hub.data.map { read(it) }

    private fun read(p: Preferences) = HubSettings(
        p[name].orEmpty(), p[welcomed] ?: false, p[morning] ?: true, p[morningMinute] ?: HubSettings().morningMinute, p[steps]?.split(',')?.mapNotNull { it.toIntOrNull() } ?: Reminders.STEPS, p[writeLines] ?: true, p[lock] ?: false,
        p[sheet].orEmpty(), p[sheetName].orEmpty(), p[sheetPage].orEmpty(), p[stamp] ?: 0, p[syncedAt] ?: 0, p[syncTrouble].orEmpty(), p[drive] ?: true,
    )

    suspend fun now(): HubSettings = settings.first()

    suspend fun change(edit: (HubSettings) -> HubSettings) = write { p ->
        val s = edit(read(p))
        p[name] = s.name
        p[welcomed] = s.welcomed
        p[morning] = s.morning
        p[morningMinute] = s.morningMinute
        p[steps] = s.steps.joinToString(",")
        p[writeLines] = s.writeLines
        p[lock] = s.lock
        p[sheet] = s.sheet
        p[sheetName] = s.sheetName
        p[sheetPage] = s.sheetPage
        p[stamp] = s.stamp
        p[syncedAt] = s.syncedAt
        p[syncTrouble] = s.syncTrouble
        p[drive] = s.drive
    }

    /** The notices that were shown already, so that nobody is told the same thing twice on one day. */
    suspend fun told(): Set<String> = context.hub.data.first()[told].orEmpty().split('\n').filter { it.isNotEmpty() }.toSet()
    suspend fun setTold(value: Set<String>) = write { it[told] = value.joinToString("\n") }

    /** The prices of the premium calculator, as the user has corrected them. */
    val motorRates: Flow<String> = context.hub.data.map { it[rates].orEmpty() }
    suspend fun setMotorRates(value: String) = write { it[rates] = value }

    /** Pages that the user has added to the portals, in the words of [app.printnest.core.hub.Portals.words]. */
    val pages: Flow<String> = context.hub.data.map { it[ownPages].orEmpty() }
    suspend fun setPages(value: String) = write { it[ownPages] = value }

    private suspend fun write(change: (MutablePreferences) -> Unit) {
        context.hub.edit { change(it) }
    }
}
