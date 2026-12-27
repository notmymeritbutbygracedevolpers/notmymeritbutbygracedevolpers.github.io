package app.printnest.core.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect

fun Context.activity(): Activity? {
    var at: Context? = this
    while (at is ContextWrapper) {
        if (at is Activity) return at
        at = at.baseContext
    }
    return null
}

fun Context.hasAll(permissions: List<String>): Boolean = permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

fun Context.openAppSettings() {
    startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Permissions for a part of a page. [refused] means that the user has said no, and [blocked] that Android does not ask any more. */
class Permit(val granted: Boolean, val refused: Boolean, val blocked: Boolean, private val question: () -> Unit, private val settings: () -> Unit) {
    /** Asks the user, or opens the settings of the phone when only they can help. */
    fun ask() = if (blocked) settings() else question()
}

/** [onAnswer] hears whether everything is allowed after the user was asked. */
@Composable
fun rememberPermit(permissions: List<String>, onAnswer: (Boolean) -> Unit = {}): Permit {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasAll(permissions)) }
    var refused by rememberSaveable { mutableStateOf(false) }
    var blocked by rememberSaveable { mutableStateOf(false) }
    val answer by rememberUpdatedState(onAnswer)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        // Nothing comes back when the question was interrupted. Then it can simply be asked again.
        if (result.isNotEmpty()) {
            granted = context.hasAll(permissions)
            refused = !granted
            val activity = context.activity()
            // After a refusal, no more explanation allowed means Android will not show the question again.
            blocked = refused && activity != null && permissions.none { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
            answer(granted)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { granted = context.hasAll(permissions) }
    return Permit(granted, refused && !granted, blocked && !granted, { launcher.launch(permissions.toTypedArray()) }, context::openAppSettings)
}

/**
 * Explains why a permission is needed, asks for it, and covers "denied" and "blocked".
 * [content] only shows once everything is allowed. The rest of the app never depends on it.
 * [frame] goes around the explanation where [content] fills the whole screen and brings its own way back.
 */
@Composable
fun PermissionGate(permissions: List<String>, title: String, reason: String, modifier: Modifier = Modifier, frame: @Composable (@Composable () -> Unit) -> Unit = { it() }, content: @Composable () -> Unit) {
    val permit = rememberPermit(permissions)
    if (permit.granted) content() else frame {
        when {
            permit.blocked -> StateView(Art.PERMISSION, title, stringResource(R.string.ui_permission_blocked, reason), modifier, stringResource(R.string.ui_open_settings), permit::ask)
            permit.refused -> StateView(Art.PERMISSION, title, stringResource(R.string.ui_permission_denied, reason), modifier, stringResource(R.string.ui_ask_again), permit::ask)
            else -> StateView(Art.PERMISSION, title, reason, modifier, stringResource(R.string.ui_continue), permit::ask)
        }
    }
}
