package app.printnest.hub.data

import app.printnest.core.design.Bag
import app.printnest.core.design.Json
import app.printnest.core.hub.Book
import app.printnest.core.hub.Client
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Kept
import app.printnest.core.hub.Ledgers
import app.printnest.core.hub.Line
import app.printnest.core.hub.Paper
import app.printnest.core.hub.Sync
import app.printnest.core.hub.Table
import app.printnest.core.hub.Tables
import app.printnest.core.hub.Task
import app.printnest.core.hub.touched
import app.printnest.core.policy.Day
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Everything that the hub knows, ready to be shown. What was deleted is not in here any more. */
data class HubState(
    val clients: List<Client> = emptyList(), val contracts: List<Contract> = emptyList(), val papers: List<Paper> = emptyList(), val tasks: List<Task> = emptyList(), val books: List<Book> = emptyList(), val lines: List<Line> = emptyList(),
) {
    fun client(id: String): Client? = if (id.isEmpty()) null else clients.firstOrNull { it.id == id }
    fun contract(id: String): Contract? = if (id.isEmpty()) null else contracts.firstOrNull { it.id == id }
    fun book(id: String): Book? = books.firstOrNull { it.id == id }

    internal fun with(records: List<Kept>): HubState = HubState(
        put(clients, records), put(contracts, records), put(papers, records), put(tasks, records), put(books, records).sortedBy { it.place }, put(lines, records),
    )

    private inline fun <reified T : Kept> put(old: List<T>, all: List<Kept>): List<T> {
        val new = all.filterIsInstance<T>().associateBy { it.id }
        if (new.isEmpty()) return old
        val known = old.map { it.id }.toSet()
        return (old.map { new[it.id] ?: it } + new.values.filter { it.id !in known }).filter { !it.gone }
    }
}

/** The day by the calendar of the phone. */
fun today(): Day = Calendar.getInstance().let { Day(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH)) }

/** Minutes since midnight. */
fun minuteNow(): Int = Calendar.getInstance().let { it.get(Calendar.HOUR_OF_DAY) * 60 + it.get(Calendar.MINUTE) }

fun newId(): String = UUID.randomUUID().toString()

/** Keeps the clients, policies, jobs and books on this phone. Every change is written down at once and waits there until the Google Sheet has it too. */
@Singleton
class HubStore @Inject constructor(private val dao: KeptDao) {
    private val door = Mutex()
    private val _state = MutableStateFlow<HubState?>(null)

    /** Null until everything was read. */
    val state: StateFlow<HubState?> = _state.asStateFlow()
    val ready: Flow<HubState> = _state.filterNotNull()
    private val _touched = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Something waits to be sent to the sheet. */
    val touched: SharedFlow<Unit> = _touched.asSharedFlow()

    suspend fun open(): HubState = door.withLock { read() }

    private suspend fun read(): HubState = _state.value ?: withContext(Dispatchers.IO) {
        val known = HubState().with(dao.all().mapNotNull { record(it) })
        if (known.books.isNotEmpty()) known else {
            // Every phone begins with the same four books, so two phones on one sheet do not get eight.
            val books = Ledgers.first(1) { "book-$it" }
            dao.save(books.map { row(it, waiting = true) })
            known.with(books)
        }
    }.also { _state.value = it }

    /** Writes down what the user has changed. */
    suspend fun save(records: List<Kept>) {
        if (records.isEmpty()) return
        door.withLock {
            read()
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis()
                // Two changes in the same moment, or a clock that was set back, must not make the newer one look old.
                val fresh = records.map { r -> r.touched(maxOf(now, (dao.byId(r.id)?.changed ?: 0) + 1)) }
                dao.save(fresh.map { row(it, waiting = true) })
                _state.value = _state.value?.with(fresh)
            }
        }
        _touched.tryEmit(Unit)
    }

    suspend fun save(vararg records: Kept) = save(records.toList())

    /** Ticks a job off, or opens it again. One that comes again gets its next day at once. */
    suspend fun tick(id: String) {
        val task = open().tasks.firstOrNull { it.id == id } ?: return
        val next = if (task.done) null else task.next()
        save(listOfNotNull(task.copy(done = !task.done), next?.copy(id = newId(), done = false)))
    }

    suspend fun remove(records: List<Kept>) = save(records.map { it.touched(it.changed, away = true) })

    /** Takes over what was changed in the sheet, when it is newer than what is here. */
    suspend fun take(records: List<Kept>): Int = door.withLock {
        read()
        withContext(Dispatchers.IO) {
            val own = records.associate { it.id to dao.byId(it.id)?.changed }
            val fresh = records.filter { r -> own[r.id].let { it == null || r.changed > it } }
            dao.save(fresh.map { row(it, waiting = false) })
            _state.value = _state.value?.with(fresh)
            fresh.size
        }
    }

    suspend fun waiting(most: Int): List<Kept> = withContext(Dispatchers.IO) { dao.waiting(most).mapNotNull { record(it) } }
    suspend fun countWaiting(): Int = withContext(Dispatchers.IO) { dao.countWaiting() }
    suspend fun sent(records: List<Kept>) = withContext(Dispatchers.IO) { records.forEach { dao.sent(it.id, it.changed) } }
    suspend fun sendAll() = withContext(Dispatchers.IO) { dao.sendAll() }

    private fun row(record: Kept, waiting: Boolean) = KeptRow(record.id, Sync.table(record).name, record.changed, record.gone, Json.write(Sync.row(record)), waiting)

    private fun record(row: KeptRow): Kept? {
        val table: Table<*> = Tables.ALL.firstOrNull { it.name == row.sheet } ?: return null
        val bag = Bag.of(row.cells) ?: return null
        return table.record(table.all.associateWith { bag.text(it) })
    }
}
