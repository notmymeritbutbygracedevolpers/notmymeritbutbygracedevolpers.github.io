package app.printnest.core.camera

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.printnest.core.parts.CropShape
import app.printnest.core.ui.Badge
import app.printnest.core.ui.BigButton
import app.printnest.core.ui.Line
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.Note
import app.printnest.core.ui.Panel
import app.printnest.core.ui.SectionTitle
import app.printnest.render.share.PictureSupply
import app.printnest.render.share.SuppliedGroup
import app.printnest.render.share.SuppliedPicture
import java.io.File
import kotlinx.coroutines.launch
import app.printnest.core.ui.R as Ui

/** What the user has brought: pictures of other apps, one from the camera, or files that lie in the app already. */
class Brought(val uris: List<Uri> = emptyList(), val picture: Bitmap? = null, val files: List<File> = emptyList())

/**
 * Asks where a picture comes from: the photos, the camera with its search for edges, a file, the scanned pages, or the
 * papers of a client. [many] allows several at once. [shape] is the shape that the place wants to have.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PictureSheet(title: String, supplies: Collection<PictureSupply>, onDismiss: () -> Unit, many: Boolean = true, shape: CropShape? = null, face: Boolean = false, onBrought: (Brought) -> Unit) {
    var snapping by remember { mutableStateOf(false) }
    var supply by remember { mutableStateOf<PictureSupply?>(null) }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let { onBrought(Brought(listOf(it))) } }
    val several = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MOST)) { if (it.isNotEmpty()) onBrought(Brought(it)) }
    val file = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) onBrought(Brought(if (many) it else it.take(1))) }
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    if (snapping) {
        SnapScreen(title, { snapping = false }, shape, face) { onBrought(Brought(picture = it)) }
        return
    }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val chosen = supply
        if (chosen != null) Supply(chosen, many) { files -> onBrought(Brought(files = files)) } else {
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall)
                val tiles = LocalExtras.current.tiles
                Way(Ui.drawable.ic_photo_library, stringResource(R.string.camera_from_photos), "", tiles[0]) { if (many) several.launch(images) else one.launch(images) }
                Way(Ui.drawable.ic_photo_camera, stringResource(R.string.camera_take_picture), if (face) stringResource(R.string.camera_front_or_back_camera) else stringResource(R.string.camera_edges_found_by_themselves), tiles[1]) { snapping = true }
                supplies.forEachIndexed { i, s -> Way(if (s.searchable) Ui.drawable.ic_groups else Ui.drawable.ic_document_scanner, s.label, "", tiles[(2 + i) % tiles.size]) { supply = s } }
                Way(Ui.drawable.ic_folder_open, stringResource(R.string.camera_from_file), stringResource(R.string.camera_downloads_drive_other_places), tiles[3 % tiles.size]) { file.launch(arrayOf("image/*")) }
            }
        }
    }
}

@Composable
private fun Way(icon: Int, title: String, subtitle: String, colors: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>, onClick: () -> Unit) =
    Panel(onClick = onClick, padding = 10.dp) { Line(title, subtitle = subtitle, leading = { Badge(icon, colors.first, colors.second) }) }

/** The pictures that a part of the app has to offer. With [many] they are ticked off, otherwise the first tap decides. */
@Composable
private fun Supply(supply: PictureSupply, many: Boolean, onFiles: (List<File>) -> Unit) {
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf("") }
    val groups by produceState<List<SuppliedGroup>?>(null, words) { value = Mishaps.guard { supply.find(words) }.orEmpty() }
    val ticked = remember { mutableStateListOf<SuppliedPicture>() }
    fun give(list: List<SuppliedPicture>) = scope.launch { Mishaps.guard { list.mapNotNull { it.file() } }?.takeIf { it.isNotEmpty() }?.let(onFiles) }
    Column(Modifier.navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(supply.label, style = MaterialTheme.typography.headlineSmall)
        if (supply.searchable) OutlinedTextField(words, { words = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.camera_name_place_number_or_vehicle)) }, singleLine = true, shape = MaterialTheme.shapes.large)
        if (groups?.isEmpty() == true) Note(stringResource(R.string.camera_there_no_pictures_here_yet))
        LazyVerticalGrid(GridCells.Adaptive(96.dp), Modifier.heightIn(max = 460.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            groups.orEmpty().forEach { g ->
                if (g.title.isNotBlank()) item(key = "title ${g.title} ${g.pictures.firstOrNull()?.key}", span = { GridItemSpan(maxLineSpan) }) { SectionTitle(g.title) }
                items(g.pictures, key = { it.key }) { p ->
                    val on = ticked.any { it.key == p.key }
                    val image by produceState<Bitmap?>(null, p.key) { value = p.small() }
                    Column(Modifier.clip(MaterialTheme.shapes.small).semantics { selected = on }.clickable(role = Role.Button) { if (!many) give(listOf(p)) else if (on) ticked.removeAll { it.key == p.key } else ticked += p }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.surfaceContainerHigh).border(if (on) 4.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.small)) {
                            image?.let { Image(it.asImageBitmap(), p.label, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        }
                        Text(p.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
        }
        if (many) BigButton(stringResource(R.string.camera_use_pictures, ticked.size), { give(ticked.toList()) }, Modifier.fillMaxWidth(), enabled = ticked.isNotEmpty(), icon = Ui.drawable.ic_check)
    }
}

private const val MOST = 24
