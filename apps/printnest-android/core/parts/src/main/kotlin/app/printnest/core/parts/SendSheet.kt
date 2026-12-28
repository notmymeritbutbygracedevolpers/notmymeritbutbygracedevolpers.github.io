package app.printnest.core.parts

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.MessageStyle
import app.printnest.core.data.SettingsRepository
import app.printnest.core.design.Guide
import app.printnest.core.model.PrintError
import app.printnest.core.policy.ContactMatcher
import app.printnest.core.policy.CoverField
import app.printnest.core.policy.CoverFiller
import app.printnest.core.policy.Messages
import app.printnest.core.policy.PhoneNumbers
import app.printnest.core.policy.Policy
import app.printnest.core.policy.Suggestion
import app.printnest.core.policy.Tongue
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.Pill
import app.printnest.core.ui.Pills
import app.printnest.core.ui.ToolRow
import app.printnest.core.ui.rememberPermit
import app.printnest.core.ui.troubleOf
import app.printnest.render.cover.CoverStore
import app.printnest.render.cover.PolicyDesk
import app.printnest.render.cover.PolicyStep
import app.printnest.render.share.Outbox
import app.printnest.render.share.PhoneBook
import app.printnest.render.share.WhatsApp
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** A kind of file that something can be saved or sent as. */
data class FileChoice(val label: String, val extension: String, val mime: String) {
    companion object {
        val PDF = FileChoice("PDF", "pdf", "application/pdf")
        val JPG = FileChoice("JPG", "jpg", "image/jpeg")
        val PNG = FileChoice("PNG", "png", "image/png")
        val SVG = FileChoice("SVG", "svg", "image/svg+xml")
        val WEBP = FileChoice("WebP", "webp", "image/webp")
        val WORD = FileChoice("Word", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        val EXCEL = FileChoice("Excel", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
        val SLIDES = FileChoice("PowerPoint", "pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation")
        val RTF = FileChoice("RTF", "rtf", "application/rtf")
        val TEXT = FileChoice("Text", "txt", "text/plain")
    }
}

/**
 * Something that can be saved and sent. [make] writes the files for a choice, using the places that it is given. [text]
 * and [policy] help to find the right person: phone numbers in the text come first, then contacts that fit the policy.
 * [document] is the number of the policy in the app.
 */
class Parcel(val title: String, val choices: List<FileChoice>, val policy: Policy? = null, val text: String = "", val document: String = "", val make: suspend (FileChoice, (String) -> File) -> List<File>) {
    /** A policy itself, not something that was made from it. Then the words for the customer and the reminder go with it. */
    val isPolicy: Boolean get() = policy != null && document.isNotEmpty()
}

/** With [stay] the sheet waits below the other app, because more is to be sent. */
data class SendState(val busy: Boolean = false, val saved: String = "", val error: PrintError? = null, val open: Intent? = null, val stay: Boolean = false)

@HiltViewModel
class SendViewModel @Inject constructor(private val outbox: Outbox, private val book: PhoneBook, private val policies: PolicyDesk, private val covers: CoverStore, private val prefs: SettingsRepository) : ViewModel(Mishaps.scope()) {
    private val _state = MutableStateFlow(SendState())
    val state: StateFlow<SendState> = _state.asStateFlow()
    val whatsApps: List<WhatsApp> = outbox.installed()
    val savingNeedsPermission: Boolean get() = outbox.savingNeedsPermission

    /** How the words for the customer are written. The first time they are signed with the seal of the policy covers. */
    val style: StateFlow<MessageStyle?> = prefs.messages.map { m -> if (m.sign == null) m.copy(sign = covers.open().chosen?.details.orEmpty()) else m }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setStyle(value: MessageStyle) {
        viewModelScope.launch { prefs.setMessages(value) }
    }

    fun message(policy: Policy, style: MessageStyle): String = Messages.policy(policy, style.paid, if (style.malayalam) Tongue.MALAYALAM else Tongue.ENGLISH, style.sign.orEmpty())

    /** The people who most likely want this document. Without the permission for contacts only the numbers in the document are known. */
    suspend fun suggestions(parcel: Parcel): List<Suggestion> {
        val people = book.people()
        val policy = parcel.policy
        // A number with stars is none. The last digits help to find the contact, but nothing can be sent there.
        val numbers = (listOfNotNull(policy?.mobile?.takeIf { it.isNotBlank() && !policy.mobileHidden }) + PhoneNumbers.mobiles(parcel.text)).map { ContactMatcher.ten(it) }.distinct()
        val named = if (policy == null) emptyList() else ContactMatcher.rank(policy, people)
        val inside = numbers.map { n -> Suggestion(people.firstOrNull { p -> p.numbers.any { ContactMatcher.ten(it) == n } }?.name.orEmpty(), n, 0, emptySet()) }
        return ContactMatcher.withOthers((inside.take(if (named.isEmpty()) 4 else 2) + named).distinctBy { ContactMatcher.ten(it.number) }.take(MOST), people)
    }

    suspend fun search(text: String): List<Suggestion> = ContactMatcher.search(text, book.people(), MOST_FOUND)

    fun save(parcel: Parcel, choice: FileChoice) = work(parcel, choice) { files -> _state.update { it.copy(saved = files.map { f -> outbox.save(f, f.name, choice.mime) }.first().substringBeforeLast('/')) } }
    fun share(parcel: Parcel, choice: FileChoice) = work(parcel, choice) { files -> leave(outbox.share(files, choice.mime, parcel.title)) }
    fun whatsApp(parcel: Parcel, choice: FileChoice, app: WhatsApp, number: String, text: String = "") = work(parcel, choice) { files ->
        leave(outbox.whatsApp(app, files, choice.mime, number, text), stay = parcel.isPolicy)
        if (parcel.isPolicy) policies.tell(PolicyStep.SENT, parcel.document)
    }

    /** Opens the chat with [text] in its field. */
    fun chat(app: WhatsApp, number: String, text: String) = leave(outbox.chat(app, number, text), stay = true)

    /** Opens the calendar of the phone with an entry that is filled in already. */
    fun calendar(policy: Policy, before: Int) {
        val end = policy.expiry ?: return
        val (title, text) = Messages.event(policy)
        leave(outbox.calendar(title, text, end.plusDays(-before)), stay = true)
    }

    /** The number that was picked for a policy belongs on its cover as well, so nobody has to look for it twice. */
    fun picked(parcel: Parcel, number: String) {
        val cover = covers.drafts.value[parcel.document] ?: return
        if (parcel.isPolicy && cover.phoneMissing) covers.draft(parcel.document, cover.with(CoverField.MOBILE, CoverFiller.mobile(ContactMatcher.ten(number))))
    }

    /** Large files take a moment. When the sheet was closed meanwhile, no other app opens by surprise. */
    private fun leave(intent: Intent, stay: Boolean = false) {
        if (open) _state.update { it.copy(open = intent, stay = stay) }
    }

    /** Whether the sheet is on the screen. */
    private var open = false

    fun opened() {
        open = true
        _state.update { SendState() }
    }

    /** What is being saved is still finished. */
    fun closed() {
        open = false
        _state.update { it.copy(open = null) }
    }

    private fun work(parcel: Parcel, choice: FileChoice, then: suspend (List<File>) -> Unit) {
        if (_state.value.busy) return
        _state.update { SendState(busy = true) }
        viewModelScope.launch {
            val error = troubleOf { then(parcel.make(choice, outbox::target)) }
            _state.update { if (error == null) it.copy(busy = false) else SendState(error = error) }
        }
    }

    fun shown() = _state.update { it.copy(open = null) }

    private companion object {
        const val MOST = 8
        const val MOST_FOUND = 30
    }
}

private enum class SendPage { START, WHATSAPP }

/** Android 8 and 9 only open the storage for writing when reading is allowed too. */
private val SAVING = listOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)

/** Save, share, or send straight to somebody on WhatsApp. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SendSheet(parcel: Parcel, onDismiss: () -> Unit, onPrint: (() -> Unit)? = null, viewModel: SendViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var choice by remember { mutableStateOf(parcel.choices.first()) }
    var page by rememberSaveable { mutableStateOf(SendPage.START) }
    val storage = rememberPermit(SAVING) { if (it) viewModel.save(parcel, choice) }
    DisposableEffect(Unit) {
        viewModel.opened()
        onDispose { viewModel.closed() }
    }
    LaunchedEffect(state.open) {
        state.open?.let {
            val stay = state.stay
            viewModel.shown()
            context.start(it)
            if (!stay) onDismiss()
        }
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(if (page == SendPage.WHATSAPP) stringResource(R.string.parts_send_whatsapp) else stringResource(R.string.parts_save_or_send), style = MaterialTheme.typography.headlineSmall)
            if (parcel.choices.size > 1) Pills(parcel.choices, choice, { choice = it }, { it.label })
            state.error?.let { Note("${it.message} ${it.nextStep}", warning = true) }
            if (state.saved.isNotEmpty()) Note(stringResource(R.string.parts_saved, state.saved), icon = Ui.drawable.ic_check_circle)
            when {
                state.busy -> Row(Modifier.fillMaxWidth().padding(24.dp), horizontalArrangement = Arrangement.Center) { CircularProgressIndicator() }
                page == SendPage.WHATSAPP && parcel.isPolicy -> PolicyPage(parcel, choice, viewModel)
                page == SendPage.WHATSAPP -> People(parcel, viewModel) { app, number -> viewModel.whatsApp(parcel, choice, app, number) }
                else -> {
                    val tiles = LocalExtras.current.tiles
                    if (onPrint != null) Choice(Ui.drawable.ic_print, stringResource(R.string.parts_print), stringResource(R.string.parts_printer), tiles[0]) { onDismiss(); onPrint() }
                    Choice(Ui.drawable.ic_download, stringResource(R.string.parts_save_phone), stringResource(R.string.parts_downloads_or_pictures), tiles[1]) {
                        if (viewModel.savingNeedsPermission && !storage.granted) storage.ask() else viewModel.save(parcel, choice)
                    }
                    if (viewModel.savingNeedsPermission && storage.refused) Note(if (storage.blocked) stringResource(R.string.parts_android_does_not_ask_any) else stringResource(R.string.parts_without_permission_nothing_put_into), warning = true)
                    if (viewModel.whatsApps.isNotEmpty()) Choice(Ui.drawable.ic_chat, stringResource(R.string.parts_whatsapp), if (parcel.isPolicy) stringResource(R.string.parts_amount_next_renewal_reminder) else stringResource(R.string.parts_straight_right_person), Inks.Green.copy(alpha = 0.22f) to MaterialTheme.colorScheme.onSurface) { page = SendPage.WHATSAPP }
                    Choice(Ui.drawable.ic_share, stringResource(R.string.parts_other_apps), stringResource(R.string.parts_mail_drive_bluetooth_more), tiles[2]) { viewModel.share(parcel, choice) }
                }
            }
        }
    }
}

@Composable
private fun Choice(icon: Int, title: String, subtitle: String, colors: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>, onClick: () -> Unit) =
    Panel(onClick = onClick, padding = 12.dp) { Line(title, subtitle = subtitle, leading = { Badge(icon, colors.first, colors.second) }) }

/** Opens another app. A phone without a fitting app does nothing instead of closing this one. */
fun Context.start(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // It was removed a moment ago. The sheet can be opened again and shows what is left.
    } catch (_: SecurityException) {
        // The other app does not want to be opened from outside.
    }
}

@Composable
private fun People(parcel: Parcel, viewModel: SendViewModel, onSend: (WhatsApp, String) -> Unit) {
    var app by remember { mutableStateOf(viewModel.whatsApps.first()) }
    if (viewModel.whatsApps.size > 1) Pills(viewModel.whatsApps, app, { app = it }, { it.label })
    PeopleList({ viewModel.suggestions(parcel) }, viewModel::search) { onSend(app, it.number) }
    BigButton(stringResource(R.string.parts_choose_whatsapp), { onSend(app, "") }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_chat, tonal = true)
}

/**
 * People to choose from: first those who fit, then everybody whose name or number has the typed letters. A number that is
 * nobody's can be used as well. Asks for the contacts only here, and works without them.
 */
@Composable
fun PeopleList(suggest: suspend () -> List<Suggestion>, search: suspend (String) -> List<Suggestion>, onPick: (Suggestion) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val contacts = rememberPermit(listOf(Manifest.permission.READ_CONTACTS))
    val found by produceState(emptyList<Suggestion>(), text, contacts.granted) { value = if (text.isBlank()) suggest() else search(text) }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.parts_name_or_number)) }, singleLine = true, shape = MaterialTheme.shapes.large)
    if (!contacts.granted) {
        Panel(onClick = contacts::ask, padding = 12.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GuideArt(Guide.PRIVATE, Modifier.size(96.dp, 60.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.parts_show_my_contacts), style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (contacts.blocked) stringResource(R.string.parts_android_does_not_ask_any_2) else if (contacts.refused) stringResource(R.string.parts_also_type_number_above) else stringResource(R.string.parts_they_stay_phone_nothing_sent),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    Column(Modifier.heightIn(min = 40.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val digits = text.filter { it.isDigit() }
        if (digits.length >= 10) PersonRow(Suggestion("", digits, 0, emptySet()), stringResource(R.string.parts_use_number), onPick)
        found.groupBy { it.name.ifBlank { it.number } }.values.forEach { of -> if (of.size == 1) PersonRow(of[0], of[0].hints.firstOrNull()?.label.orEmpty(), onPick) else SeveralNumbers(of, onPick) }
    }
}

/** Somebody with more than one number. The user says which one. */
@Composable
private fun SeveralNumbers(of: List<Suggestion>, onPick: (Suggestion) -> Unit) {
    val tiles = LocalExtras.current.tiles
    val (container, content) = tiles[(of[0].name.hashCode() and 0xFF) % tiles.size]
    Panel(padding = 8.dp) {
        Line(of[0].name, subtitle = stringResource(R.string.parts_which_number), leading = { Badge(Ui.drawable.ic_person, container, content, size = 42.dp) })
        ToolRow { of.forEach { s -> Pill(s.number, false, icon = Ui.drawable.ic_call) { onPick(s) } } }
    }
}

@Composable
private fun PersonRow(s: Suggestion, why: String, onPick: (Suggestion) -> Unit) {
    val tiles = LocalExtras.current.tiles
    val (container, content) = tiles[(s.name.hashCode() and 0xFF) % tiles.size]
    Panel(onClick = { onPick(s) }, padding = 8.dp) {
        Line(s.name.ifBlank { s.number }, subtitle = listOf(if (s.name.isBlank()) "" else s.number, why).filter { it.isNotBlank() }.joinToString(" \u00b7 "), leading = { Badge(Ui.drawable.ic_person, container, content, size = 42.dp) })
    }
}

/** The same list on a sheet of its own, for screens that need a number and not a message. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleSheet(title: String, policy: Policy?, onDismiss: () -> Unit, viewModel: SendViewModel = hiltViewModel(), onPick: (Suggestion) -> Unit) {
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            PeopleList({ viewModel.suggestions(Parcel("", listOf(FileChoice.PDF), policy) { _, _ -> emptyList() }) }, viewModel::search, onPick)
        }
    }
}
