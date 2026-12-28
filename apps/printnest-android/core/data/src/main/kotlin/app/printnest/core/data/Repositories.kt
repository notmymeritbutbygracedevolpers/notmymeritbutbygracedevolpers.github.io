package app.printnest.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import app.printnest.core.model.DirectCapabilities
import app.printnest.core.model.DiscoveredPrinter
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintError
import app.printnest.core.model.PrintHabit
import app.printnest.core.model.PrintHabits
import app.printnest.core.model.PrintJob
import app.printnest.core.model.PrintPart
import app.printnest.core.model.PrintSettings
import app.printnest.core.model.Printer
import app.printnest.core.model.PrinterCapabilities
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): PrintNestDatabase =
        Room.databaseBuilder(context, PrintNestDatabase::class.java, "printnest.db").addMigrations(PrintNestDatabase.FROM_1_TO_2).build()

    @Provides
    fun printers(db: PrintNestDatabase): PrinterDao = db.printers()

    @Provides
    fun jobs(db: PrintNestDatabase): JobDao = db.jobs()

    @Provides
    fun recents(db: PrintNestDatabase): RecentDao = db.recents()
}

@Singleton
class PrinterRepository @Inject constructor(private val dao: PrinterDao) {
    val printers: Flow<List<Printer>> = dao.all().map { list -> list.map(::toModel) }
    val default: Flow<Printer?> = printers.map { list -> list.firstOrNull { it.isDefault } ?: list.firstOrNull() }

    suspend fun list(): List<Printer> = dao.list().map(::toModel)
    suspend fun byId(id: String): Printer? = dao.byId(id)?.let(::toModel)

    /** Saves a new printer. The first one becomes the default. An endpoint that is already saved is updated instead. */
    suspend fun add(printer: Printer): Printer {
        val existing = list().firstOrNull { it.endpoint.key == printer.endpoint.key }
        val id = existing?.id ?: printer.id.ifBlank { UUID.randomUUID().toString() }
        val saved = printer.copy(
            id = id, nickname = printer.nickname.ifBlank { existing?.nickname.orEmpty() }, isDefault = existing?.isDefault ?: (dao.defaultCount() == 0),
            lastSettings = existing?.lastSettings ?: printer.lastSettings, pinnedCertificate = printer.pinnedCertificate ?: existing?.pinnedCertificate,
        )
        dao.save(toEntity(saved, dao.byId(id)?.addedAt ?: System.currentTimeMillis()))
        return saved
    }

    suspend fun update(printer: Printer) = dao.save(toEntity(printer, dao.byId(printer.id)?.addedAt ?: System.currentTimeMillis()))
    suspend fun remove(id: String) = dao.remove(id)
    suspend fun setDefault(id: String) = dao.setDefault(id)
    suspend fun rememberSettings(id: String, settings: PrintSettings) = dao.setSettings(id, JsonCodec.settings(settings.copy(pageRange = "", copies = 1)))
    suspend fun setCertificate(id: String, fingerprint: String?) = dao.setCertificate(id, fingerprint)
    suspend fun setCapabilities(id: String, capabilities: PrinterCapabilities) = dao.setCapabilities(id, JsonCodec.capabilities(capabilities))

    /** All printers as text, for moving to the second app on the same phone. */
    suspend fun pack(): String = JSONArray().apply {
        for (e in dao.list()) {
            put(
                JSONObject().put("id", e.id).put("name", e.name).put("nickname", e.nickname).put("endpoint", e.endpoint).put("capabilities", e.capabilities).put("isDefault", e.isDefault)
                    .put("lastSettings", e.lastSettings).put("certificate", e.certificate).put("location", e.location).put("scannerUrl", e.scannerUrl).put("addedAt", e.addedAt)
            )
        }
    }.toString()

    /** Adds the printers that [pack] has written down. One that is known here already stays as it is. */
    suspend fun unpack(text: String) {
        val all = JSONArray(text)
        for (i in 0 until all.length()) {
            val p = all.getJSONObject(i)
            fun words(key: String): String? = if (p.isNull(key)) null else p.getString(key)
            val key = JsonCodec.endpoint(p.getString("endpoint")).key
            if (list().any { it.endpoint.key == key }) continue
            dao.save(
                PrinterEntity(
                    p.getString("id"), p.getString("name"), p.getString("nickname"), p.getString("endpoint"), p.getString("capabilities"), p.getBoolean("isDefault") && dao.defaultCount() == 0,
                    words("lastSettings"), words("certificate"), p.getString("location"), words("scannerUrl"), p.getLong("addedAt"),
                )
            )
        }
    }

    fun fromDiscovery(found: DiscoveredPrinter, capabilities: PrinterCapabilities, certificate: String?): Printer = Printer(
        id = "", name = found.name, endpoint = found.best, capabilities = capabilities, pinnedCertificate = certificate, location = found.location, scannerUrl = found.scannerUrl,
    )

    private fun toModel(e: PrinterEntity) = Printer(
        e.id, e.name, e.nickname, JsonCodec.endpoint(e.endpoint), DirectCapabilities.upgraded(JsonCodec.capabilities(e.capabilities)), e.isDefault, JsonCodec.settings(e.lastSettings), e.certificate, e.location, e.scannerUrl,
    )

    private fun toEntity(p: Printer, addedAt: Long) = PrinterEntity(
        p.id, p.name, p.nickname, JsonCodec.endpoint(p.endpoint), JsonCodec.capabilities(p.capabilities), p.isDefault, p.lastSettings?.let { JsonCodec.settings(it) }, p.pinnedCertificate, p.location, p.scannerUrl, addedAt,
    )
}

@Singleton
class JobRepository @Inject constructor(private val dao: JobDao) {
    val jobs: Flow<List<PrintJob>> = dao.all().map { list -> list.map(::toModel) }
    val activeCount: Flow<Int> = jobs.map { list -> list.count { !it.state.finished } }

    fun watch(id: Long): Flow<PrintJob?> = dao.watch(id).map { it?.let(::toModel) }
    suspend fun byId(id: Long): PrintJob? = dao.byId(id)?.let(::toModel)
    suspend fun queued(): List<PrintJob> = dao.inStates(listOf(JobState.QUEUED.name)).map(::toModel)
    suspend fun unfinished(): List<PrintJob> = dao.inStates(JobState.entries.filter { !it.finished }.map { it.name }).map(::toModel)

    suspend fun enqueue(title: String, printer: Printer, documentPath: String, pageCount: Int, settings: PrintSettings): Long = dao.insert(
        JobEntity(
            title = title, printerId = printer.id, printerName = printer.displayName, documentPath = documentPath, pageCount = pageCount,
            settings = JsonCodec.settings(settings), state = JobState.QUEUED.name, createdAt = System.currentTimeMillis(),
        ),
    )

    /** Moves a job to [next] if the state machine allows it. Returns false when it does not. */
    suspend fun move(id: Long, next: JobState, error: PrintError? = null): Boolean {
        val job = dao.byId(id) ?: return false
        val now = stateOf(job.state)
        if (now != next && !now.canMoveTo(next)) return false
        val restart = next == JobState.QUEUED
        dao.save(
            job.copy(
                state = next.name, errorTitle = error?.title.orEmpty(), errorMessage = error?.message.orEmpty(), errorNextStep = error?.nextStep.orEmpty(), canRetry = error?.canRetry ?: true,
                finishedAt = if (next.finished) System.currentTimeMillis() else 0, sheetsDone = if (restart) 0 else job.sheetsDone, format = if (restart) "" else job.format,
            ),
        )
        return true
    }

    suspend fun setFormat(id: Long, format: String) {
        dao.byId(id)?.let { dao.save(it.copy(format = format)) }
    }

    suspend fun setProgress(id: Long, done: Int, total: Int) = dao.setProgress(id, done, total)
    suspend fun delete(id: Long) = dao.delete(id)
    suspend fun clearFinished() = dao.clear(JobState.entries.filter { it.finished }.map { it.name })

    private fun stateOf(name: String): JobState = JobState.entries.firstOrNull { it.name == name } ?: JobState.FAILED

    private fun toModel(e: JobEntity) = PrintJob(
        e.id, e.title, e.printerId, e.printerName, e.documentPath, e.pageCount, JsonCodec.settings(e.settings) ?: PrintSettings(), stateOf(e.state), e.sheetsDone, e.sheetsTotal,
        e.errorTitle, e.errorMessage, e.errorNextStep, e.canRetry, e.format, e.createdAt, e.finishedAt,
    )
}

enum class ThemeMode(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark") }

enum class ThemeColor(val label: String) { INK("PrintNest inks"), OCEAN("Ocean"), GARDEN("Garden"), SUNSET("Sunset"), WALLPAPER("My wallpaper") }

/** [cable] is the switch for printers on the USB cable. [filesAsked] is true once the question about all files was answered, whatever the answer was. */
data class AppSettings(val mode: ThemeMode = ThemeMode.SYSTEM, val color: ThemeColor = ThemeColor.INK, val welcomed: Boolean = false, val cable: Boolean = true, val filesAsked: Boolean = false)

/** How messages to customers are written. [paid] stands behind the amount, [sign] at the end, and both are chosen once. */
data class MessageStyle(val malayalam: Boolean = false, val paid: String = "cash", val sign: String? = null)

/** The print desk of Campus Print: its [page], the [server] behind it, whether new orders are announced, and the time of the newest order that was seen. */
data class CampusPlace(val page: String = "https://notmymeritbutbygracedevolpers.github.io/", val server: String = "", val watch: Boolean = false, val seen: Long = 0)

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(@ApplicationContext private val context: Context) {
    private val mode = stringPreferencesKey("theme_mode")
    private val color = stringPreferencesKey("theme_color")
    private val welcomed = booleanPreferencesKey("welcomed")
    private val cable = booleanPreferencesKey("usb_cable")
    private val filesAsked = booleanPreferencesKey("files_asked")
    private val habits = stringPreferencesKey("print_habits")
    private val sender = stringPreferencesKey("sender")
    private val card = stringPreferencesKey("own_card")
    private val malayalam = booleanPreferencesKey("message_malayalam")
    private val paid = stringPreferencesKey("message_paid")
    private val sign = stringPreferencesKey("message_sign")
    private val arrivalsOn = booleanPreferencesKey("arrivals")
    private val looked = longPreferencesKey("arrivals_looked_at")
    private val campusPage = stringPreferencesKey("campus_page")
    private val campusServer = stringPreferencesKey("campus_server")
    private val campusWatch = booleanPreferencesKey("campus_watch")
    private val campusSeen = longPreferencesKey("campus_seen")

    val settings: Flow<AppSettings> = context.store.data.map { p ->
        AppSettings(
            ThemeMode.entries.firstOrNull { it.name == p[mode] } ?: ThemeMode.SYSTEM,
            ThemeColor.entries.firstOrNull { it.name == p[color] } ?: ThemeColor.INK,
            p[welcomed] ?: false,
            p[cable] ?: true,
            p[filesAsked] ?: false,
        )
    }

    /** How different kinds of papers were printed before. */
    val printHabits: Flow<List<PrintHabit>> = context.store.data.map { p -> HabitCodec.read(p[habits].orEmpty()) }

    suspend fun setMode(value: ThemeMode) = write { it[mode] = value.name }
    suspend fun setColor(value: ThemeColor) = write { it[color] = value.name }
    suspend fun setWelcomed() = write { it[welcomed] = true }
    suspend fun setCable(value: Boolean) = write { it[cable] = value }
    suspend fun setFilesAsked() = write { it[filesAsked] = true }

    /** Remembers how a document was printed, so that the next one of its kind can be printed the same way with one tap. */
    suspend fun learn(kinds: List<String>, parts: List<PrintPart>) = write { it[habits] = HabitCodec.write(PrintHabits.learn(HabitCodec.read(it[habits].orEmpty()), kinds, parts, System.currentTimeMillis())) }
    suspend fun forgetHabits() = write { it.remove(habits) }

    /** The address of the user for envelopes. It is typed once. */
    val senderAddress: Flow<String> = context.store.data.map { it[sender].orEmpty() }
    suspend fun setSender(value: String) = write { it[sender] = value }

    /** The words on the user's business card, so that they are typed once. */
    val ownCard: Flow<String> = context.store.data.map { it[card].orEmpty() }
    suspend fun setOwnCard(value: String) = write { it[card] = value }

    /** How the last message to a customer was written. The next one starts like that. */
    val messages: Flow<MessageStyle> = context.store.data.map { MessageStyle(it[malayalam] ?: false, it[paid] ?: "cash", it[sign]) }
    suspend fun setMessages(value: MessageStyle) = write { p ->
        p[malayalam] = value.malayalam
        p[paid] = value.paid
        value.sign?.let { p[sign] = it }
    }

    /** Whether the app tells when a policy has been downloaded. */
    val arrivals: Flow<Boolean> = context.store.data.map { it[arrivalsOn] ?: true }
    suspend fun setArrivals(value: Boolean) = write { it[arrivalsOn] = value }

    /** Files that are older than this were looked at already. 0 means that the app has never looked. */
    suspend fun lookedAt(): Long = context.store.data.first()[looked] ?: 0
    suspend fun setLookedAt(value: Long) = write { it[looked] = value }

    val campus: Flow<CampusPlace> = context.store.data.map { p -> CampusPlace(p[campusPage] ?: CampusPlace().page, p[campusServer].orEmpty(), p[campusWatch] ?: false, p[campusSeen] ?: 0) }
    suspend fun setCampus(value: CampusPlace) = write { p ->
        p[campusPage] = value.page
        p[campusServer] = value.server
        p[campusWatch] = value.watch
        p[campusSeen] = value.seen
    }

    private suspend fun write(change: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.store.edit { change(it) }
    }
}
