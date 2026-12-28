package app.printnest.feature.hub

import android.app.Activity
import android.app.KeyguardManager
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.printnest.core.ui.Art
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.StateView
import app.printnest.hub.data.HubPrefs
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

@HiltViewModel
class LockViewModel @Inject constructor(prefs: HubPrefs) : ViewModel(Mishaps.scope()) {
    /** Null until it is known whether the app has to be unlocked. */
    val lock: StateFlow<Boolean?> = prefs.settings.map { it.lock }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
}

/** Shows [content] only after the phone has recognised its owner, when the user has asked for that. A short look at another app does not lock again. */
@Composable
fun Locked(viewModel: LockViewModel = hiltViewModel(), content: @Composable () -> Unit) {
    val wanted by viewModel.lock.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val window = LocalActivity.current?.window
    val keys = remember { context.getSystemService(KeyguardManager::class.java) }
    var open by rememberSaveable { mutableStateOf(false) }
    var left by rememberSaveable { mutableLongStateOf(0L) }
    val lock = wanted ?: return
    val locked = lock && keys.isDeviceSecure
    // The list of recent apps must not show what the lock hides.
    DisposableEffect(locked, window) {
        if (locked) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { left = SystemClock.elapsedRealtime() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { if (left > 0 && SystemClock.elapsedRealtime() - left > SHORT_MS) open = false }
    if (!locked || open) return content()
    val title = stringResource(R.string.hub_printnest_hub)
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { if (it.resultCode == Activity.RESULT_OK) { open = true; left = 0 } }
    @Suppress("DEPRECATION") // It is the only way that works the same on every Android from 8 on, with finger, face, PIN or pattern.
    val go = { keys.createConfirmDeviceCredentialIntent(title, null)?.let(ask::launch); Unit }
    LaunchedEffect(Unit) { go() }
    Surface(Modifier.fillMaxSize()) { StateView(Art.PERMISSION, stringResource(R.string.hub_hub_locked), stringResource(R.string.hub_unlock_finger_face_or_pin), action = stringResource(R.string.hub_unlock), onAction = go) }
}

private const val SHORT_MS = 60_000L
