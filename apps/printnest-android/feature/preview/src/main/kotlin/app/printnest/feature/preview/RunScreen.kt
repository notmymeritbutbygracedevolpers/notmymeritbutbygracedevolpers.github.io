package app.printnest.feature.preview

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.design.Guide
import app.printnest.core.model.ColorMode
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintJob
import app.printnest.core.model.withoutEnding
import app.printnest.core.parts.CoverStep
import app.printnest.core.parts.FileChoice
import app.printnest.core.parts.GuideArt
import app.printnest.core.parts.Parcel
import app.printnest.core.parts.SendSheet
import app.printnest.core.ui.Art
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Inks
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.StateView
import app.printnest.core.ui.TopBar
import app.printnest.core.ui.isSideways
import app.printnest.print.service.PrintJobManager
import app.printnest.print.service.PrintRuns
import app.printnest.print.service.RunState
import app.printnest.render.DocumentStore
import app.printnest.render.cover.PolicyDesk
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

@HiltViewModel
class RunViewModel @Inject constructor(private val runs: PrintRuns, private val manager: PrintJobManager, private val documents: DocumentStore, private val policies: PolicyDesk) : ViewModel(Mishaps.scope()) {
    val state: StateFlow<RunState?> = runs.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _sending = MutableStateFlow(false)
    val sending: StateFlow<Boolean> = _sending.asStateFlow()

    /** False when Android has closed the app since, so that there is nothing to show here any more. */
    val going: Boolean get() = runs.run.value != null

    fun printCover() {
        if (_sending.value) return
        _sending.value = true
        viewModelScope.launch {
            try {
                runs.printNextCover()
            } finally {
                _sending.value = false
            }
        }
    }

    fun skipCover() = runs.skipCovers()
    fun leaveOut(job: PrintJob) = runs.leaveOut(job.id)

    /** Prints again what the user has stopped. */
    fun goOn() = state.value?.jobs.orEmpty().filter { it.state == JobState.CANCELLED }.forEach { again(it) }
    fun again(job: PrintJob) = manager.again(job.id)
    fun cancel(job: PrintJob) = manager.cancel(job.id)
    fun done() = runs.forget()

    /** The document that was printed first, to be sent to the customer as well. */
    suspend fun parcel(): Parcel? {
        val run = runs.run.value ?: return null
        val document = documents.load(run.document) ?: return null
        val name = document.title.withoutEnding().ifBlank { "document" }
        return Parcel(document.title, listOf(FileChoice.PDF), policies.corrected(document.id), policies.text(document.id), document.id) { _, target -> listOf(target("$name.pdf").also { documents.pdf(document.id).copyTo(it, overwrite = true) }) }
    }
}

private enum class Stage { PRINTING, COVER, DONE, STOPPED, PROBLEM }

/** What the printer is doing now. Printing goes on by itself, so this page can be left at any time. */
@Composable
fun RunScreen(onHome: () -> Unit, onQueue: () -> Unit, onCover: (String) -> Unit, viewModel: RunViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sending by viewModel.sending.collectAsStateWithLifecycle()
    var parcel by remember { mutableStateOf<Parcel?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { if (!viewModel.going) onHome() }
    // The last picture stays while the page slides away.
    var last by remember { mutableStateOf<RunState?>(null) }
    if (state != null) last = state
    val s = last
    val stage = when {
        s == null -> Stage.PRINTING
        s.failed != null -> Stage.PROBLEM
        s.nextCover != null -> Stage.COVER
        s.stopped -> Stage.STOPPED
        s.finished -> Stage.DONE
        else -> Stage.PRINTING
    }
    val leave: () -> Unit = {
        if (stage == Stage.DONE || stage == Stage.STOPPED) viewModel.done()
        onHome()
    }
    Scaffold(topBar = { TopBar(s?.run?.title.orEmpty(), leave) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        AnimatedContent(stage, Modifier.fillMaxSize().padding(padding), label = "stage") { now ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                when (now) {
                    Stage.PRINTING -> Printing(s, viewModel, leave, onQueue)
                    Stage.COVER -> CoverStep(s?.jobs?.firstOrNull()?.printerName.orEmpty(), viewModel::printCover, { s?.nextCover?.let { onCover(it.document) } }, viewModel::skipCover, Modifier.widthIn(max = if (isSideways()) 860.dp else 520.dp), enabled = !sending)
                    Stage.DONE -> Done(s?.partly == true, leave) { scope.launch { parcel = Mishaps.guard { viewModel.parcel() } } }
                    Stage.STOPPED -> Stopped(viewModel, leave)
                    Stage.PROBLEM -> s?.failed?.let { Problem(it, viewModel, onQueue) }
                }
            }
        }
    }
    parcel?.let { SendSheet(it, { parcel = null }) }
}

@Composable
private fun Printing(s: RunState?, viewModel: RunViewModel, onHome: () -> Unit, onQueue: () -> Unit) {
    val job = s?.going
    val color = (job ?: s?.jobs?.firstOrNull())?.settings?.color != ColorMode.MONO
    GuideArt(if (color) Guide.PRINT_COLOR else Guide.PRINT, if (isSideways()) Modifier.height(130.dp) else Modifier.widthIn(max = 420.dp).fillMaxWidth(), seconds = 3f)
    Text(if (job?.state == JobState.NEEDS_ATTENTION) job.errorTitle.ifBlank { stringResource(R.string.preview_printer_needs) } else stringResource(R.string.preview_printer_working), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    if (job?.state == JobState.NEEDS_ATTENTION && job.errorNextStep.isNotBlank()) Note(job.errorNextStep, warning = true)
    Panel(Modifier.widthIn(max = 520.dp)) {
        s?.jobs?.forEach { JobLine(it) { viewModel.cancel(it) } }
        s?.run?.let { run -> repeat(run.covers.size - run.coverJobs.size) { Waiting() } }
    }
    Panel(Modifier.widthIn(max = 520.dp), container = MaterialTheme.colorScheme.secondaryContainer, padding = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GuideArt(Guide.LEAVE, Modifier.size(128.dp, 80.dp))
            Text(stringResource(R.string.preview_go_back_do_other_work), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        }
    }
    BigButton(stringResource(R.string.preview_do_something_else), onHome, Modifier.widthIn(max = 520.dp).fillMaxWidth(), icon = Ui.drawable.ic_home)
    TextButton(onQueue) { Text(stringResource(R.string.preview_see_queue)) }
}

@Composable
private fun JobLine(job: PrintJob, onCancel: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            job.state == JobState.PRINTED || job.state == JobState.SENT -> Glyph(Ui.drawable.ic_check_circle_fill, tint = Inks.Green, size = 28.dp)
            job.state == JobState.QUEUED -> Glyph(Ui.drawable.ic_timer, size = 28.dp)
            job.state.finished -> Glyph(Ui.drawable.ic_cancel, size = 28.dp)
            else -> CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp)
        }
        Column(Modifier.weight(1f)) {
            val way = if (job.settings.color == ColorMode.COLOR) stringResource(R.string.preview_colour_3) else stringResource(R.string.preview_black_white_3)
            Text("${job.settings.copies} \u00d7 $way", style = MaterialTheme.typography.titleMedium)
            Text("${job.title} \u00b7 ${job.state.label}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (!job.state.finished) TextButton(onCancel) { Text(stringResource(R.string.preview_stop)) }
    }
    if (!job.state.finished && job.state != JobState.QUEUED) if (job.sheetsTotal > 0) LinearProgressIndicator({ job.progress }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
private fun Waiting() = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Glyph(Ui.drawable.ic_policy, size = 28.dp)
    Text(stringResource(R.string.preview_then_cover_will_asked_first), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun Done(partly: Boolean, onHome: () -> Unit, onSend: () -> Unit) {
    GuideArt(Guide.READY, if (isSideways()) Modifier.height(130.dp) else Modifier.widthIn(max = 420.dp).fillMaxWidth().heightIn(max = 260.dp))
    Text(if (partly) stringResource(R.string.preview_other_papers_printer) else stringResource(R.string.preview_everything_printer), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
    BigButton(stringResource(R.string.preview_next_document), onHome, Modifier.widthIn(max = 520.dp).fillMaxWidth(), icon = Ui.drawable.ic_add)
    BigButton(stringResource(R.string.preview_send_pdf_customer), onSend, Modifier.widthIn(max = 520.dp).fillMaxWidth(), icon = Ui.drawable.ic_chat, tonal = true)
}

@Composable
private fun Stopped(viewModel: RunViewModel, onHome: () -> Unit) {
    StateView(Art.NO_JOBS, stringResource(R.string.preview_printing_was_stopped), stringResource(R.string.preview_nothing_more_goes_printer_page), action = stringResource(R.string.preview_next_document), onAction = onHome, second = stringResource(R.string.preview_print_after_all), onSecond = viewModel::goOn)
}

@Composable
private fun Problem(job: PrintJob, viewModel: RunViewModel, onQueue: () -> Unit) {
    StateView(Art.PROBLEM, job.errorTitle.ifBlank { stringResource(R.string.preview_did_not_work) }, "${job.errorMessage} ${job.errorNextStep}", action = if (job.canRetry) stringResource(R.string.preview_try_again) else null, onAction = { viewModel.again(job) }, second = stringResource(R.string.preview_see_queue), onSecond = onQueue)
    TextButton({ viewModel.leaveOut(job) }) { Text(stringResource(R.string.preview_go_without)) }
}
