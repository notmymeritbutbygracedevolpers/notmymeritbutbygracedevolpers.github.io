package app.printnest.feature.widgets

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import app.printnest.core.parts.GuideArt
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.TopBar
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import app.printnest.core.ui.R as Ui

@HiltViewModel
class WidgetsViewModel @Inject constructor(@ApplicationContext private val context: Context, boards: Set<@JvmSuppressWildcards Board>) : ViewModel() {
    val boards: List<Board> = boards.sortedBy { context.getString(it.title) }
    private val manager = AppWidgetManager.getInstance(context)

    /** Most home screens take a widget when an app asks them to. */
    val canAdd: Boolean = manager.isRequestPinAppWidgetSupported

    fun add(board: Board): Boolean = manager.requestPinAppWidget(ComponentName(context, board.provider), null, null)
}

/** All widgets with a picture, and a button that puts them on the home screen. */
@Composable
fun WidgetsScreen(onBack: () -> Unit, viewModel: WidgetsViewModel = hiltViewModel()) {
    val context = LocalContext.current
    Scaffold(topBar = { TopBar(stringResource(R.string.widgets_widgets), onBack) }, containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!viewModel.canAdd) Note(stringResource(R.string.widgets_hold_empty_place_home_screen, context.applicationInfo.loadLabel(context.packageManager).toString()), icon = Ui.drawable.ic_widgets)
            viewModel.boards.forEach { board ->
                Panel(padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        GuideArt(board.guide, Modifier.size(112.dp, 70.dp), moving = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(board.title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(board.about), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (viewModel.canAdd) BigButton(stringResource(R.string.widgets_put_home_screen), { viewModel.add(board) }, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_add, tonal = true)
                }
            }
            Text(stringResource(R.string.widgets_widget_pulled_larger_or_smaller), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
