package app.printnest.feature.hub

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.printnest.core.design.Guide
import app.printnest.core.hub.Book
import app.printnest.core.hub.BookKind
import app.printnest.core.hub.Clients
import app.printnest.core.hub.Ledgers
import app.printnest.core.hub.Line
import app.printnest.core.hub.Money
import app.printnest.core.hub.Months
import app.printnest.core.hub.Paid
import app.printnest.core.hub.Totals
import app.printnest.core.hub.Weight
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.TopBar
import app.printnest.hub.data.HubState
import app.printnest.hub.data.newId
import app.printnest.hub.data.today
import app.printnest.core.ui.R as Ui

private val COVERS = listOf(0xFF7A1F2B, 0xFF1F3F7A, 0xFF1B5E3A, 0xFF6B3E0C, 0xFF4A1E6B, 0xFF0B5563)

/** The books on the desk of the agent. */
@Composable
fun BooksScreen(links: HubLinks, padding: PaddingValues, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    var making by remember { mutableStateOf<Book?>(null) }
    val state = hub ?: return
    val month = Months.of(today())
    LazyVerticalGrid(
        GridCells.Adaptive(156.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "top", span = { GridItemSpan(maxLineSpan) }) { TabHeader(stringResource(R.string.hub_books)) { IconButton({ making = Book(newId(), "", place = state.books.size) }) { Glyph(Ui.drawable.ic_add, label = stringResource(R.string.hub_new_book)) } } }
        items(state.books, key = { it.id }) { b -> Cover(b, Ledgers.totals(Ledgers.page(state.lines, b.id, month)), month) { links.go("book/${b.id}") } }
        item(key = "help", span = { GridItemSpan(maxLineSpan) }) {
            Panel(padding = 14.dp) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    GuideArt(Guide.LEDGER, Modifier.size(120.dp, 75.dp))
                    Text(stringResource(R.string.hub_one_page_each_month_as), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
    making?.let { BookSheet(it, true, viewModel) { making = null } }
}

@Composable
private fun Cover(book: Book, totals: Totals, month: Months, onClick: () -> Unit) {
    val color = Color(COVERS[book.place.coerceAtLeast(0) % COVERS.size])
    Row(Modifier.fillMaxWidth().heightIn(min = 196.dp).clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 20.dp, bottomEnd = 20.dp)).background(color).clickable(role = Role.Button, onClick = onClick)) {
        Box(Modifier.width(16.dp).heightIn(min = 196.dp).background(Color.Black.copy(alpha = 0.22f)))
        Column(Modifier.weight(1f).padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFFFFF6DD)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(book.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color(0xFF2B1F00), textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(book.kind.label, style = MaterialTheme.typography.labelSmall, color = Color(0xFF6B5A2C), textAlign = TextAlign.Center, maxLines = 2)
            }
            Spacer(Modifier.weight(1f))
            Text(month.title, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
            Text(Money.rupees(if (book.kind == BookKind.CASH || book.kind == BookKind.TRADE) totals.rest else totals.income), style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (totals.count == 1) stringResource(R.string.hub_1_line) else stringResource(R.string.hub_lines, totals.count), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookSheet(start: Book, fresh: Boolean, viewModel: HubViewModel, onDismiss: () -> Unit) {
    var b by remember { mutableStateOf(start) }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (fresh) stringResource(R.string.hub_new_book) else stringResource(R.string.hub_book), style = MaterialTheme.typography.headlineSmall)
            WordField(stringResource(R.string.hub_what_called), b.title, { b = b.copy(title = it) }, Modifier.fillMaxWidth())
            if (fresh) {
                Text(stringResource(R.string.hub_columns), style = MaterialTheme.typography.titleMedium)
                BookKind.entries.forEach { k ->
                    Panel(onClick = { b = b.copy(kind = k) }, padding = 10.dp, container = if (b.kind == k) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Text(k.label, style = MaterialTheme.typography.titleMedium)
                        Text(k.about, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (b.kind == BookKind.REGISTER || b.kind == BookKind.LIFE) WordField(stringResource(R.string.hub_company_as_stands_above_column), b.company, { b = b.copy(company = it) }, Modifier.fillMaxWidth())
            BigButton(stringResource(R.string.hub_save), { viewModel.save(b); onDismiss() }, Modifier.fillMaxWidth(), enabled = b.title.isNotBlank(), icon = Ui.drawable.ic_check)
        }
    }
}

/** One month of a book. With [adding] a new line opens at once. */
@Composable
fun BookScreen(links: HubLinks, adding: Boolean, viewModel: HubViewModel = hiltViewModel()) {
    val hub by viewModel.hub.collectAsStateWithLifecycle()
    val work by viewModel.work.collectAsStateWithLifecycle()
    val state = hub
    val book = state?.book(viewModel.id)
    var key by rememberSaveable { mutableStateOf(Months.of(today()).key) }
    val month = Months.parse(key) ?: Months.of(today())
    var editing by remember { mutableStateOf<Line?>(null) }
    var naming by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var printing by remember { mutableStateOf(false) }
    var begun by rememberSaveable { mutableStateOf(false) }
    fun fresh(remark: Boolean = false) = Line(newId(), viewModel.id, month.key, if (remark) -1 else 0, if (Months.of(today()) == month) today() else month.first)
    LaunchedEffect(book != null) { if (book != null && adding && !begun) { begun = true; editing = fresh() } }
    GoOn(viewModel, work, links.document, links.design)
    Scaffold(
        topBar = {
            TopBar(book?.title.orEmpty(), links.back) {
                IconButton({ printing = true }) { Glyph(Ui.drawable.ic_print, label = stringResource(R.string.hub_print)) }
                IconButton({ menu = true }) { Glyph(Ui.drawable.ic_more_vert, label = stringResource(R.string.hub_more)) }
                DropdownMenu(menu, { menu = false }, shape = MaterialTheme.shapes.medium) {
                    DropdownMenuItem({ Text(stringResource(R.string.hub_add_remark)) }, { menu = false; editing = fresh(remark = true) }, leadingIcon = { Glyph(Ui.drawable.ic_edit_note) })
                    DropdownMenuItem({ Text(stringResource(R.string.hub_name_company)) }, { menu = false; naming = true }, leadingIcon = { Glyph(Ui.drawable.ic_edit) })
                    DropdownMenuItem({ Text(stringResource(R.string.hub_delete_book)) }, { menu = false; leaving = true }, leadingIcon = { Glyph(Ui.drawable.ic_delete) })
                }
            }
        },
        bottomBar = {
            if (book != null) Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 12.dp) {
                BigButton(stringResource(R.string.hub_write_line), { editing = fresh() }, Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), icon = Ui.drawable.ic_edit_note)
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { inside ->
        if (state == null || book == null) {
            Box(Modifier.fillMaxSize().padding(inside), contentAlignment = Alignment.Center) { if (state == null) CircularProgressIndicator() else Text(stringResource(R.string.hub_book_was_deleted)) }
            return@Scaffold
        }
        val page = Ledgers.page(state.lines, book.id, month)
        val totals = Ledgers.totals(page)
        val before = Ledgers.before(state.lines, book.id, month)
        val balances = Ledgers.balances(page, before)
        val remarks = Ledgers.remarks(state.lines, book.id, month)
        LazyColumn(Modifier.fillMaxSize().padding(inside), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item(key = "month") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ key = month.plus(-1).key }) { Glyph(Ui.drawable.ic_arrow_back, label = stringResource(R.string.hub_month_before)) }
                    Text(month.title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                    IconButton({ key = month.plus(1).key }) { Glyph(Ui.drawable.ic_arrow_forward, label = stringResource(R.string.hub_next_month)) }
                }
                if (work.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            item(key = "sums") { Sums(book, totals, before) }
            if (page.isEmpty()) item(key = "none") { Text(stringResource(R.string.hub_nothing_written_page_yet), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            itemsIndexed(page, key = { _, l -> l.id }) { i, l -> Entry(book, l, i + 1, balances.getOrElse(i) { 0 }, viewModel) { editing = l } }
            itemsIndexed(remarks, key = { _, l -> l.id }) { _, l -> Panel(onClick = { editing = l }, padding = 10.dp, container = MaterialTheme.colorScheme.tertiaryContainer) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Glyph(Ui.drawable.ic_edit_note); Text(l.note) } } }
        }
        editing?.let { LineSheet(book, it, state, viewModel, { editing = null }) }
        if (naming) BookSheet(book, false, viewModel) { naming = false }
        if (leaving) AskFirst(stringResource(R.string.hub_delete, book.title), stringResource(R.string.hub_all_pages_book_deleted_phone), stringResource(R.string.hub_delete_2), { leaving = false }) { viewModel.remove(book, *state.lines.filter { it.book == book.id }.toTypedArray()); links.back() }
        if (printing) PrintSheet(book, month, state, { printing = false }) { months, year, empty -> printing = false; viewModel.printBook(book, months, year, empty) }
    }
}

@Composable
private fun Sums(book: Book, totals: Totals, before: Long) = Panel(padding = 12.dp, container = MaterialTheme.colorScheme.primaryContainer) {
    val parts = when (book.kind) {
        BookKind.REGISTER -> listOf(stringResource(R.string.hub_income) to totals.income, stringResource(R.string.hub_text, book.company.ifBlank { "NIC" }) to totals.spent, "GPay" to totals.gpay, stringResource(R.string.hub_cash) to totals.cash)
        BookKind.LIFE -> listOf(stringResource(R.string.hub_premium) to totals.income, stringResource(R.string.hub_text, book.company.ifBlank { "LIC" }) to totals.spent, stringResource(R.string.hub_difference) to totals.rest)
        else -> listOf(stringResource(R.string.hub_before) to before, stringResource(R.string.hub_income) to totals.income, stringResource(R.string.hub_expense) to totals.spent, stringResource(R.string.hub_left) to before + totals.rest)
    }
    parts.chunked(2).forEach { pair -> Row { pair.forEach { (name, paise) -> Column(Modifier.weight(1f)) { Text(name, style = MaterialTheme.typography.labelMedium); Text(Money.rupees(paise), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) } } } }
    if (totals.open > 0 && book.kind == BookKind.REGISTER) Text(if (totals.open == 1) stringResource(R.string.hub_1_line_not_paid_yet) else stringResource(R.string.hub_lines_not_paid_yet, totals.open), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelLarge)
}

/** One line of the page. The letter for the payment and the three ticks can be changed right here. */
@Composable
private fun Entry(book: Book, line: Line, number: Int, balance: Long, viewModel: HubViewModel, onClick: () -> Unit) = Panel(onClick = onClick, padding = 8.dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$number", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(line.day?.let { "%02d/%02d".format(it.day, it.month) }.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(line.name.ifBlank { line.type }.ifBlank { "\u2013" }, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = when (book.kind) {
                BookKind.REGISTER -> listOf(line.type, line.renewal?.let { stringResource(R.string.hub_renew, it.words()) }.orEmpty())
                BookKind.LIFE -> listOf(line.renewal?.let { stringResource(R.string.hub_due, it.words()) }.orEmpty(), line.paidOn?.let { stringResource(R.string.hub_paid, it.words()) }.orEmpty())
                BookKind.TRADE -> listOf(if (line.grams > 0) "${Weight.plain(line.grams)} kg \u00d7 ${Money.rupees(line.rate)}" else "", line.note)
                BookKind.CASH -> listOf(line.note)
            }.filter { it.isNotBlank() }.joinToString(" \u00b7 ")
            if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            if (book.kind == BookKind.REGISTER || book.kind == BookKind.LIFE) Amount(line.income) else {
                Amount(if (line.income != 0L) line.income else -line.spent, color = if (line.income != 0L) Inks.Green else MaterialTheme.colorScheme.error)
                Text(Money.rupees(balance), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (book.kind == BookKind.REGISTER) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        PaidMark(line.paid) { viewModel.save(line.copy(paid = when (line.paid) { Paid.NONE -> Paid.GPAY; Paid.GPAY -> Paid.CASH; else -> Paid.NONE })) }
        Mark(stringResource(R.string.hub_file), line.filed, Modifier.weight(1f)) { viewModel.save(line.copy(filed = !line.filed)) }
        Mark(stringResource(R.string.hub_cover), line.covered, Modifier.weight(1f)) { viewModel.save(line.copy(covered = !line.covered)) }
        Mark(stringResource(R.string.hub_posted), line.posted, Modifier.weight(1f)) { viewModel.save(line.copy(posted = !line.posted)) }
    }
}

@Composable
private fun PaidMark(paid: Paid, onClick: () -> Unit) {
    val (ground, ink) = when (paid) { Paid.GPAY -> Color(0xFF1A73E8) to Color.White; Paid.CASH -> Inks.Green to Color.White; Paid.NONE -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer; else -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.onSecondary }
    Box(Modifier.clip(CircleShape).background(ground).clickable(role = Role.Button, onClickLabel = stringResource(R.string.hub_change_how_was_paid), onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) { Text(paid.label, color = ink, style = MaterialTheme.typography.labelMedium, maxLines = 1) }
}

@Composable
private fun Mark(name: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) = Row(modifier.clip(CircleShape).clickable(role = Role.Checkbox, onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp), Arrangement.Center, Alignment.CenterVertically) {
    Glyph(if (on) Ui.drawable.ic_check_circle_fill else Ui.drawable.ic_circle, size = 20.dp, tint = if (on) Inks.Green else MaterialTheme.colorScheme.outline)
    Text(name, Modifier.padding(start = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 1)
}

/** All fields of a line. Which ones there are depends on the book. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LineSheet(book: Book, start: Line, state: HubState, viewModel: HubViewModel, onDismiss: () -> Unit) {
    var l by remember { mutableStateOf(start) }
    val known = state.lines.any { it.id == start.id }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (start.remark) stringResource(R.string.hub_remark) else if (known) stringResource(R.string.hub_line) else stringResource(R.string.hub_new_line), style = MaterialTheme.typography.headlineSmall)
            if (start.remark) WordField(stringResource(R.string.hub_words), l.note, { l = l.copy(note = it) }, Modifier.fillMaxWidth(), lines = 3) else Fields(book, l, state, viewModel) { l = it }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (known) BigButton(stringResource(R.string.hub_delete_2), { viewModel.remove(start); onDismiss() }, Modifier.weight(1f), icon = Ui.drawable.ic_delete, tonal = true)
                BigButton(stringResource(R.string.hub_save), { viewModel.saveLine(l); onDismiss() }, Modifier.weight(1f), enabled = l.name.isNotBlank() || l.note.isNotBlank() || l.income != 0L || l.spent != 0L, icon = Ui.drawable.ic_check)
            }
            if (known && !start.remark) ToolRow {
                Pill(stringResource(R.string.hub_one_place_up), false, icon = Ui.drawable.ic_arrow_upward) { viewModel.moveLine(start, -1); onDismiss() }
                Pill(stringResource(R.string.hub_one_place_down), false, icon = Ui.drawable.ic_arrow_downward) { viewModel.moveLine(start, 1); onDismiss() }
            }
        }
    }
}

@Composable
private fun Fields(book: Book, l: Line, state: HubState, viewModel: HubViewModel, set: (Line) -> Unit) {
    val insurance = book.kind == BookKind.REGISTER || book.kind == BookKind.LIFE
    WordField(if (insurance) stringResource(R.string.hub_name) else stringResource(R.string.hub_item), l.name, { set(l.copy(name = it, client = "")) }, Modifier.fillMaxWidth())
    val hits = if (insurance && l.client.isEmpty() && l.name.length > 1) Clients.search(l.name, state.clients, state.contracts).take(4) else emptyList()
    if (hits.isNotEmpty()) ToolRow { hits.forEach { c -> Pill(c.name, false, icon = Ui.drawable.ic_person) { set(l.copy(name = c.name, client = c.id)) } } }
    when (book.kind) {
        BookKind.REGISTER -> {
            Two({ DayField(stringResource(R.string.hub_date), l.day, { set(l.copy(day = it)) }, it) }, { DayField(stringResource(R.string.hub_next_renewal), l.renewal, { set(l.copy(renewal = it)) }, it) })
            Two({ MoneyField(stringResource(R.string.hub_income), l.income, { v -> set(l.copy(income = v, spent = if (l.spent == l.income) v else l.spent)) }, it) }, { MoneyField(stringResource(R.string.hub_text, book.company.ifBlank { "NIC" }), l.spent, { v -> set(l.copy(spent = v)) }, it) })
            Pills(listOf(Paid.NONE, Paid.GPAY, Paid.CASH, Paid.CHEQUE, Paid.CARD), l.paid, { set(l.copy(paid = it)) }, { it.label })
            WordField(stringResource(R.string.hub_kind), l.type, { set(l.copy(type = it)) }, Modifier.fillMaxWidth())
            ToolRow { listOf("Car", "Bike", "Health", "Goods vehicle", "Fire", "Accident").forEach { t -> Pill(t, l.type == t) { set(l.copy(type = t)) } } }
            ToolRow {
                Pill(stringResource(R.string.hub_file_2), l.filed, icon = Ui.drawable.ic_folder) { set(l.copy(filed = !l.filed)) }
                Pill(stringResource(R.string.hub_cover_made), l.covered, icon = Ui.drawable.ic_mail) { set(l.copy(covered = !l.covered)) }
                Pill(stringResource(R.string.hub_posted), l.posted, icon = Ui.drawable.ic_local_shipping) { set(l.copy(posted = !l.posted)) }
            }
        }
        BookKind.LIFE -> {
            Two({ DayField(stringResource(R.string.hub_due_date), l.renewal, { set(l.copy(renewal = it)) }, it) }, { DayField(stringResource(R.string.hub_paid_2), l.paidOn, { set(l.copy(paidOn = it)) }, it) })
            Two({ MoneyField(stringResource(R.string.hub_premium), l.income, { v -> set(l.copy(income = v, spent = if (l.spent == l.income) v else l.spent)) }, it) }, { MoneyField(stringResource(R.string.hub_text, book.company.ifBlank { "LIC" }), l.spent, { v -> set(l.copy(spent = v)) }, it) })
        }
        BookKind.CASH -> {
            DayField(stringResource(R.string.hub_date), l.day, { set(l.copy(day = it)) }, Modifier.fillMaxWidth())
            Two({ MoneyField(stringResource(R.string.hub_income), l.income, { v -> set(l.copy(income = v)) }, it) }, { MoneyField(stringResource(R.string.hub_expense), l.spent, { v -> set(l.copy(spent = v)) }, it) })
        }
        BookKind.TRADE -> {
            var kg by rememberSaveable { mutableStateOf(if (l.grams == 0L) "" else Weight.plain(l.grams)) }
            DayField(stringResource(R.string.hub_date), l.day, { set(l.copy(day = it)) }, Modifier.fillMaxWidth())
            Two({ MoneyField(stringResource(R.string.hub_one_kg), l.rate, { v -> set(l.copy(rate = v, income = Ledgers.price(v, l.grams))) }, it) }, { WordField(stringResource(R.string.hub_kilograms), kg, { t -> kg = t; (if (t.isBlank()) 0L else Weight.read(t))?.let { g -> set(l.copy(grams = g, income = Ledgers.price(l.rate, g))) } }, it, type = KeyboardType.Decimal) })
            Two({ MoneyField(stringResource(R.string.hub_income), l.income, { v -> set(l.copy(income = v)) }, it) }, { MoneyField(stringResource(R.string.hub_expense), l.spent, { v -> set(l.copy(spent = v)) }, it) })
        }
    }
    WordField(stringResource(R.string.hub_note), l.note, { set(l.copy(note = it)) }, Modifier.fillMaxWidth())
}

@Composable
private fun Two(first: @Composable (Modifier) -> Unit, second: @Composable (Modifier) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { first(Modifier.weight(1f)); second(Modifier.weight(1f)) }

/** Which pages come out of the printer. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PrintSheet(book: Book, month: Months, state: HubState, onDismiss: () -> Unit, onPrint: (List<Months>, Boolean, Boolean) -> Unit) = ModalBottomSheet(onDismiss) {
    val filled = Ledgers.months(state.lines, book.id, today()).filter { m -> Ledgers.page(state.lines, book.id, m).isNotEmpty() }
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.hub_print_2, book.title), style = MaterialTheme.typography.headlineSmall)
        app.printnest.core.ui.Line(month.title, subtitle = stringResource(R.string.hub_page_a4), leading = { Glyph(Ui.drawable.ic_article) }, onClick = { onPrint(listOf(month), false, false) })
        val year = filled.filter { it.year == month.year }
        if (year.size > 1) app.printnest.core.ui.Line(stringResource(R.string.hub_all_pages, month.year), subtitle = stringResource(R.string.hub_each_month_its_own_page), leading = { Glyph(Ui.drawable.ic_auto_stories) }, onClick = { onPrint(year, false, false) })
        app.printnest.core.ui.Line(stringResource(R.string.hub_twelve_months_at_glance), subtitle = stringResource(R.string.hub_sums_chart), leading = { Glyph(Ui.drawable.ic_monitoring) }, onClick = { onPrint(listOf(month), true, false) })
        app.printnest.core.ui.Line(stringResource(R.string.hub_empty_page), subtitle = stringResource(R.string.hub_pen_at_top, month.title), leading = { Glyph(Ui.drawable.ic_border_style) }, onClick = { onPrint(listOf(month), false, true) })
    }
}
