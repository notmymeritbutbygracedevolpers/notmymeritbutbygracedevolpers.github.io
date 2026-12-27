package app.printnest.core.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.printnest.core.design.Guide
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.isSideways
import app.printnest.core.ui.R as Ui

/** Shows how the empty cover goes into the printer, and prints it when somebody says that it is in. */
@Composable
fun CoverStep(printer: String, onPrint: () -> Unit, onCheck: (() -> Unit)?, onLater: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val steps: @Composable (Modifier) -> Unit = { m ->
        Column(m, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row1(1, stringResource(R.string.parts_wait_until_last_page_out))
                Row1(2, stringResource(R.string.parts_put_empty_cover_front_paper))
                Row1(3, stringResource(R.string.parts_side_print_faces_end_amount))
            }
            BigButton(stringResource(R.string.parts_print_now), onPrint, Modifier.fillMaxWidth(), icon = Ui.drawable.ic_print_fill, enabled = enabled)
            if (printer.isNotBlank()) Text(stringResource(R.string.parts_colour, printer), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onCheck != null) TextButton(onCheck) { Text(stringResource(R.string.parts_check_cover_first)) }
                TextButton(onLater) { Text(stringResource(R.string.parts_not_now)) }
            }
        }
    }
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text(stringResource(R.string.parts_ready_print_cover), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (isSideways()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                GuideArt(Guide.COVER, Modifier.weight(1f))
                steps(Modifier.weight(1.4f))
            }
        } else {
            // On a short screen the button has to be there without scrolling.
            val short = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < SHORT
            GuideArt(Guide.COVER, if (short) Modifier.height(132.dp) else Modifier.fillMaxWidth().heightIn(max = 260.dp))
            steps(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Row1(number: Int, text: String) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.size(32.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) { Text("$number", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium) }
    Text(text, style = MaterialTheme.typography.titleMedium)
}

private val SHORT = 700.dp
