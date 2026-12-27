package app.printnest.feature.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.JobRepository
import app.printnest.core.model.JobState
import app.printnest.core.model.PrintJob
import app.printnest.core.ui.Art
import app.printnest.core.ui.AskFirst
import app.printnest.core.ui.Badge
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SectionTitle
import app.printnest.core.ui.StateView
import app.printnest.core.ui.TabHeader
import app.printnest.core.ui.Tag
import app.printnest.print.service.PrintJobManager
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.File
import java.text.DateFormat
import java.util.Date
import javax.inject.Inject
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

@HiltViewModel
class HistoryViewModel @Inject constructor(private val repository: JobRepository, private val manager: PrintJobManager) : ViewModel(Mishaps.scope()) {
    /** Null while loading. */
    val jobs: StateFlow<List<PrintJob>?> = repository.jobs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How far running jobs are, finer than sheets. */
    val progress: StateFlow<Map<Long, Float>> = manager.progress

    fun cancel(id: Long) {
        manager.cancel(id)
    }

    fun again(id: Long) {
        manager.again(id)
    }

    fun delete(id: Long) {
        viewModelScope.launch { repository.delete(id) }
    }

    fun clear() {
        viewModelScope.launch { repository.clearFinished() }
    }
}

@Composable
fun HistoryScreen(padding: PaddingValues, onStart: () -> Unit, viewModel: HistoryViewModel = hiltViewModel()) {
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val list = jobs ?: return
    val (done, active) = list.partition { it.state.finished }
    var clearing by remember { mutableStateOf(false) }
    if (clearing) AskFirst(stringResource(R.string.history_clear_all_finished_prints), stringResource(R.string.history_they_leave_list_cannot_printed), stringResource(R.string.history_clear), { clearing = false }, viewModel::clear)
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            TabHeader(stringResource(R.string.history_print_queue)) { if (done.isNotEmpty()) TextButton({ clearing = true }) { Text(stringResource(R.string.history_clear_finished)) } }
        }
        if (list.isEmpty()) item { StateView(Art.NO_JOBS, stringResource(R.string.history_nothing_printed_yet), stringResource(R.string.history_jobs_show_up_here_while), action = stringResource(R.string.history_print_something), onAction = onStart) }
        items(active, key = { it.id }) { JobCard(it, viewModel) }
        if (done.isNotEmpty()) item { SectionTitle(stringResource(R.string.history_finished)) }
        items(done, key = { it.id }) { JobCard(it, viewModel) }
    }
}

@Composable
private fun JobCard(job: PrintJob, viewModel: HistoryViewModel) {
    val scheme = MaterialTheme.colorScheme
    val extras = LocalExtras.current
    val (icon, container, content) = when (job.state) {
        JobState.PRINTED -> Triple(Ui.drawable.ic_check, extras.success, extras.onSuccess)
        JobState.SENT -> Triple(Ui.drawable.ic_upload_file, scheme.primary, scheme.onPrimary)
        JobState.FAILED -> Triple(Ui.drawable.ic_error, scheme.error, scheme.onError)
        JobState.CANCELLED -> Triple(Ui.drawable.ic_cancel, scheme.surfaceContainerHighest, scheme.onSurface)
        JobState.NEEDS_ATTENTION -> Triple(Ui.drawable.ic_warning, scheme.tertiaryContainer, scheme.onTertiaryContainer)
        else -> Triple(Ui.drawable.ic_print, scheme.primaryContainer, scheme.onPrimaryContainer)
    }
    Panel {
        Line(
            job.title, subtitle = listOf(job.printerName, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(job.createdAt)), job.format).filter { it.isNotBlank() }.joinToString("\n"),
            leading = { Badge(icon, container, content) }, trailing = { Tag(job.state.label, scheme.surfaceContainerHighest, scheme.onSurface) },
        )
        if (!job.state.finished) {
            val progress by viewModel.progress.collectAsStateWithLifecycle()
            val part = progress[job.id] ?: job.progress.takeIf { job.sheetsTotal > 0 && job.state == JobState.SENDING }
            if (part != null) {
                Text(stringResource(R.string.history_handed_printer, (part * 100).roundToInt()), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                LinearProgressIndicator({ part }, Modifier.fillMaxWidth())
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
        if (job.errorTitle.isNotBlank()) Note("${job.errorTitle}. ${job.errorMessage} ${job.errorNextStep}", warning = true, icon = Ui.drawable.ic_warning)
        if (job.state == JobState.SENT) Text(stringResource(R.string.history_everything_was_handed_over_connection), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!job.state.finished) {
                OutlinedButton({ viewModel.cancel(job.id) }) { Text(stringResource(R.string.history_cancel)) }
            } else {
                if (job.canRetry && File(job.documentPath).exists()) {
                    if (job.state == JobState.FAILED || job.state == JobState.CANCELLED) Button({ viewModel.again(job.id) }) { Text(stringResource(R.string.history_try_again)) } else FilledTonalButton({ viewModel.again(job.id) }) { Text(stringResource(R.string.history_print_again)) }
                }
                TextButton({ viewModel.delete(job.id) }) { Text(stringResource(R.string.history_delete)) }
            }
        }
    }
}
