package app.printnest

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.data.AppSettings
import app.printnest.core.data.Doors
import app.printnest.core.data.SettingsRepository
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.PrintNestTheme
import app.printnest.print.service.UsbCable
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class AppViewModel @Inject constructor(private val repository: SettingsRepository) : ViewModel(Mishaps.scope()) {
    /** Null until the saved settings are read. The splash screen waits for that. */
    val settings: StateFlow<AppSettings?> = repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Files shared from another app that Home has not taken over yet. */
    val shared = MutableStateFlow<List<Uri>>(emptyList())

    /** Words or a web address shared from another app, until Home has taken them over. */
    val words = MutableStateFlow<String?>(null)

    /** The page that a notice, a widget or a shortcut wants to open. */
    val door = MutableStateFlow<String?>(null)

    fun welcomed() {
        viewModelScope.launch { repository.setWelcomed() }
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    private val model: AppViewModel by viewModels()

    @Inject lateinit var cable: UsbCable

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen().setKeepOnScreenCondition { model.settings.value == null }
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) take(intent)
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            settings?.let { s ->
                PrintNestTheme(s.mode, s.color) { Edition.Frame { AppRoot(s.welcomed, model.shared, model.words, model.door, model::welcomed) } }
            }
        }
    }

    /** Android gives the permission for a USB printer together with the question that opens the app, so it is a good moment to look. */
    override fun onResume() {
        super.onResume()
        cable.refresh()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    private fun take(intent: Intent) {
        Doors.page(intent)?.let { model.door.value = it }
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            // Started from the launcher or by plugging in a printer. Files that wait to be opened are left alone.
            else -> return
        }
        if (uris.isEmpty() && intent.action == Intent.ACTION_SEND) model.words.value = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()?.ifBlank { null }
        // Only files handed over by other apps are taken. A path into this app's own storage is refused.
        model.shared.value = uris.filter { it.scheme == "content" && packageManager.resolveContentProvider(it.authority.orEmpty(), 0)?.packageName != packageName }
    }
}
