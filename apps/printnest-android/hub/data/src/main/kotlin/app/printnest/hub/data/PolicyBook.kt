package app.printnest.hub.data

import app.printnest.core.hub.BookKind
import app.printnest.core.hub.Client
import app.printnest.core.hub.Clients
import app.printnest.core.hub.Contract
import app.printnest.core.hub.Kept
import app.printnest.core.hub.Ledgers
import app.printnest.core.hub.Line
import app.printnest.core.hub.Months
import app.printnest.core.hub.Paper
import app.printnest.core.hub.PaperKind
import app.printnest.core.hub.Renewals
import app.printnest.core.hub.Source
import app.printnest.core.hub.Taken
import app.printnest.core.policy.Policy
import app.printnest.render.DocumentStore
import app.printnest.render.cover.PolicyListener
import app.printnest.render.cover.PolicyStep
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps books about every policy that is opened, printed or sent: the customer, the next renewal, the paper itself, and the line in the register. */
@Singleton
class PolicyBook @Inject constructor(private val store: HubStore, private val files: HubFiles, private val prefs: HubPrefs, private val documents: DocumentStore) : PolicyListener {
    private val door = Mutex()

    override suspend fun happened(step: PolicyStep, policy: Policy, document: String) = door.withLock {
        val contract = note(policy, document)
        if (prefs.now().writeLines && (step == PolicyStep.PRINTED || step == PolicyStep.COVERED)) line(contract, step)
    }

    /** The policy among the contracts, with its customer and its paper. */
    suspend fun note(policy: Policy, document: String): Contract {
        val state = store.open()
        val now = System.currentTimeMillis()
        val new = Renewals.of(policy, newId(), now)
        val taken = Renewals.take(listOf(new), state.contracts, now)
        val after = state.with(taken.saved + taken.closed)
        var contract = checkNotNull(Renewals.twin(new, after.contracts)) { "The policy was just taken over" }
        val out = ArrayList<Kept>(taken.saved.filter { it.id != contract.id } + taken.closed)
        val client = after.client(contract.client) ?: customer(contract, policy, after.clients).also { if (after.client(it.id) == null) out += it }
        // A number that was picked for the cover belongs to the customer from now on.
        val number = contract.phone.ifEmpty { new.phone }
        if (number.isNotEmpty() && client.phones.none { it.takeLast(TEN) == number.takeLast(TEN) }) {
            out.removeAll { it.id == client.id }
            out += client.copy(phones = client.phones + number)
        }
        contract = contract.copy(client = client.id, phone = number)
        if (contract.paper.isEmpty() || !files.has(contract.paper)) {
            val name = keep(document)
            if (name.isNotEmpty()) {
                contract = contract.copy(paper = name)
                out += Paper(newId(), client.id, PaperKind.POLICY, name, listOf(contract.about, contract.end?.year?.toString().orEmpty()).filter { it.isNotBlank() }.joinToString(" "))
            }
        }
        store.save(out + contract)
        return contract
    }

    private fun customer(contract: Contract, policy: Policy, clients: List<Client>): Client =
        Clients.find(contract, policy.address, policy.pin, clients) ?: Client(newId(), policy.name.ifBlank { contract.about }, policy.address.firstOrNull().orEmpty(), policy.address.drop(1).take(2).joinToString(", "), policy.pin, listOf(contract.phone).filter { it.isNotEmpty() })

    private suspend fun keep(document: String): String = try {
        documents.pdf(document).takeIf { it.exists() }?.let { files.keep(it, "pdf") }.orEmpty()
    } catch (_: IOException) {
        // The phone is full. The renewal is kept nevertheless, and the paper can be added later.
        ""
    }

    private suspend fun line(contract: Contract, step: PolicyStep) {
        val state = store.open()
        val book = state.books.firstOrNull { it.kind == BookKind.REGISTER } ?: return
        val known = state.lines.firstOrNull { it.contract == contract.id && it.book == book.id }
        val today = today()
        val line = known ?: Ledgers.of(contract, book, today, Ledgers.page(state.lines, book.id, Months.of(today)), newId(), System.currentTimeMillis())
        // Whoever prints a policy puts a copy into the file. The cover gets its tick when it was printed.
        val next: Line = if (step == PolicyStep.COVERED) line.copy(covered = true) else line.copy(filed = true)
        if (next != known) store.save(next)
    }

    /** Takes over policies from a list or from the page of a portal. Their customers are found or made as well. */
    suspend fun takeOver(news: List<Contract>, source: Source): Taken = door.withLock {
        val state = store.open()
        val now = System.currentTimeMillis()
        val taken = Renewals.take(news.map { it.copy(source = source) }, state.contracts, now)
        val clients = state.clients.toMutableList()
        val made = ArrayList<Kept>()
        val saved = taken.saved.map { c ->
            if (c.client.isNotEmpty() || c.name.isEmpty()) return@map c
            val client = Clients.find(c, emptyList(), "", clients) ?: Client(newId(), c.name, phones = listOf(c.phone).filter { it.isNotEmpty() }).also { clients += it; made += it }
            c.copy(client = client.id, phone = c.phone.ifEmpty { client.phones.firstOrNull().orEmpty() })
        }
        store.save(made + saved + taken.closed)
        taken
    }

    private companion object {
        const val TEN = 10
    }
}
