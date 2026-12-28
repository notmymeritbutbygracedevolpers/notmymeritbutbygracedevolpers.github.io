package app.printnest

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.PrintNestTheme
import app.printnest.print.service.Handover
import app.printnest.print.service.news.Arrivals
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** PrintNest Hub asks for the things that were set up here. The user sees the question, and nothing is given away before the answer. */
@AndroidEntryPoint
class HandoverActivity : ComponentActivity() {
    @Inject lateinit var handover: Handover
    private val model: AppViewModel by viewModels()
    private val folder by lazy { File(cacheDir, "shared") }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // What an earlier answer has left behind.
        folder.listFiles { f -> f.name.startsWith(PARCEL) }?.forEach { it.delete() }
        // Android names the app that waits for an answer. It can only be the hub.
        if (callingPackage != packageName + Arrivals.HUB) {
            finish()
            return
        }
        setContent {
            val settings by model.settings.collectAsStateWithLifecycle()
            settings?.let { s -> PrintNestTheme(s.mode, s.color) { Question(::finish, ::give) } }
        }
    }

    private fun give() {
        lifecycleScope.launch {
            Mishaps.guard {
                folder.mkdirs()
                val parcel = File(folder, "$PARCEL${UUID.randomUUID()}.zip")
                handover.pack(parcel.outputStream())
                val address = FileProvider.getUriForFile(this@HandoverActivity, "$packageName.files", parcel)
                setResult(RESULT_OK, Intent().setDataAndType(address, "application/zip").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            }
            finish()
        }
    }

    private companion object {
        const val PARCEL = "handover-"
    }
}

@Composable
private fun Question(onNo: () -> Unit, onYes: () -> Unit) {
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onNo,
        icon = { Glyph(Ui.drawable.ic_drive_file_move) },
        title = { Text(stringResource(R.string.nestapp_copy_everything_into_printnest_hub)) },
        text = { Text(stringResource(R.string.nestapp_seals_covers_designs_signatures_settings)) },
        confirmButton = { Button({ busy = true; onYes() }, enabled = !busy) { if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.nestapp_copy)) } },
        dismissButton = { TextButton(onNo, enabled = !busy) { Text(stringResource(R.string.nestapp_no)) } },
    )
}
