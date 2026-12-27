package app.printnest.feature.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.printnest.core.ui.Glyph
import kotlin.math.roundToInt
import app.printnest.core.ui.R as Ui

@Composable
internal fun NoteDialog(onDismiss: () -> Unit, onDone: (String, Float) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableFloatStateOf(14f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.home_write_note)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp, max = 320.dp), placeholder = { Text(stringResource(R.string.home_any_language_works)) }, shape = MaterialTheme.shapes.medium)
                Text(stringResource(R.string.home_letter_size_points, size.roundToInt()))
                Slider(size, { size = it }, valueRange = 8f..48f)
            }
        },
        confirmButton = { Button({ onDone(text, size) }, enabled = text.isNotBlank()) { Text(stringResource(R.string.home_preview)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.home_cancel)) } },
    )
}

/** Everything that can come up while a file is being opened. */
@Composable
internal fun ImportDialogs(state: ImportState, opener: FileOpener, onUnlock: (String) -> Unit) {
    val context = LocalContext.current
    when {
        state.busy -> AlertDialog(
            onDismissRequest = {},
            title = { Text(stringResource(R.string.home_getting_pages_ready)) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.home_everything_happens_phone_large_files))
                }
            },
            confirmButton = { TextButton(opener::dismiss) { Text(stringResource(R.string.home_cancel)) } },
        )
        state.locked != null -> PasswordDialog(state.locked.title, state.wrongPassword, onUnlock, opener::dismiss)
        state.handOff != null -> AlertDialog(
            onDismissRequest = opener::dismiss,
            title = { Text(stringResource(R.string.home_open_file_its_own_app)) },
            text = {
                Text(
                    if (state.noAppFound) {
                        stringResource(R.string.home_no_app_phone_open_install, state.handOff.name)
                    } else {
                        stringResource(R.string.home_uses_older_office_format_open, state.handOff.name)
                    },
                )
            },
            confirmButton = { if (!state.noAppFound) Button({ opener.openElsewhere(context) }) { Text(stringResource(R.string.home_open_file)) } },
            dismissButton = { TextButton(opener::dismiss) { Text(stringResource(R.string.home_close)) } },
        )
        state.error != null -> AlertDialog(
            onDismissRequest = opener::dismiss,
            icon = { Glyph(Ui.drawable.ic_error) },
            title = { Text(state.error.title) },
            text = { Text("${state.error.message}\n\n${state.error.nextStep}") },
            confirmButton = { Button(opener::dismiss) { Text(stringResource(R.string.home_ok)) } },
        )
    }
}

@Composable
private fun PasswordDialog(title: String, wrong: Boolean, onUnlock: (String) -> Unit, onDismiss: () -> Unit) {
    // Kept in memory only, never saved.
    var password by androidx.compose.runtime.remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Glyph(Ui.drawable.ic_lock) },
        title = { Text(stringResource(R.string.home_pdf_locked)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.home_enter_password_used_phone_only, title))
                OutlinedTextField(
                    password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.home_password)) }, singleLine = true, isError = wrong, shape = MaterialTheme.shapes.medium,
                    supportingText = if (wrong) ({ Text(stringResource(R.string.home_password_did_not_work_check)) }) else null,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
        },
        confirmButton = { Button({ onUnlock(password) }, enabled = password.isNotEmpty()) { Text(stringResource(R.string.home_unlock)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.home_cancel)) } },
    )
}
