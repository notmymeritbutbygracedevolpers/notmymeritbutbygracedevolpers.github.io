package app.printnest.core.parts

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.printnest.core.model.PageLook
import app.printnest.core.model.Tuning
import app.printnest.core.ui.Dial
import app.printnest.render.ImageTools
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Every look as a small picture of the page itself, so nobody has to know what the names mean. */
@Composable
fun LookStrip(picture: Bitmap?, selected: PageLook, onSelect: (PageLook) -> Unit, modifier: Modifier = Modifier) {
    val small by produceState<Map<PageLook, Bitmap>>(emptyMap(), picture) {
        value = if (picture == null) emptyMap() else withContext(Dispatchers.Default) {
            val f = SMALL / max(picture.width, picture.height)
            PageLook.entries.associateWith { look ->
                val copy = Bitmap.createScaledBitmap(picture, (picture.width * f).roundToInt().coerceAtLeast(1), (picture.height * f).roundToInt().coerceAtLeast(1), true)
                // A picture that has the right size already comes back as it is, and it must not be changed.
                ImageTools.treat(if (copy === picture) copy.copy(Bitmap.Config.ARGB_8888, true) else copy, look)
            }
        }
    }
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        items(PageLook.entries) { look ->
            val on = look == selected
            Column(Modifier.width(76.dp).clip(MaterialTheme.shapes.medium).clickable(role = Role.Button) { onSelect(look) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.size(72.dp, 84.dp).clip(MaterialTheme.shapes.small).border(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)) {
                    small[look]?.let { Image(it.asImageBitmap(), null, Modifier.size(72.dp, 84.dp), contentScale = ContentScale.Crop) }
                }
                Text(look.label, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Brightness, contrast and colour by hand. */
@Composable
fun TuningDials(tuning: Tuning, onChange: (Tuning) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Dial(stringResource(R.string.parts_brightness), tuning.brightness * 100, -100f..100f, { onChange(tuning.copy(brightness = it / 100)) }, step = 5f)
        Dial(stringResource(R.string.parts_contrast), tuning.contrast * 100, -100f..100f, { onChange(tuning.copy(contrast = it / 100)) }, step = 5f)
        Dial(stringResource(R.string.parts_colour_2), tuning.color * 100, -100f..100f, { onChange(tuning.copy(color = it / 100)) }, step = 5f)
        Dial(stringResource(R.string.parts_warmth), tuning.warmth * 100, -100f..100f, { onChange(tuning.copy(warmth = it / 100)) }, step = 5f)
    }
}

private const val SMALL = 220f
