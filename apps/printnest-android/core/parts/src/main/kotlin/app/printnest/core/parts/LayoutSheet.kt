package app.printnest.core.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.printnest.core.design.CardSheets
import app.printnest.core.design.Design
import app.printnest.core.design.PhotoItem
import app.printnest.core.design.Sheet
import app.printnest.core.design.Sheets
import app.printnest.core.design.Template
import app.printnest.core.ui.Pills
import app.printnest.core.ui.SectionTitle

/** How pictures come onto the paper: into places that have a name, or one after the other. */
sealed interface LayoutChoice {
    val sheet: Sheet

    data class Places(val template: Template, override val sheet: Sheet) : LayoutChoice
    data class Rows(val columns: Int, val real: Boolean, override val sheet: Sheet) : LayoutChoice

    /** An empty design for this choice. [photos] are the names of the pictures and their shapes, which only rows need. */
    fun design(photos: List<Pair<String, Float>>): Design = when (this) {
        is Places -> template.on(sheet).filled(photos.map { it.first })
        is Rows -> CardSheets.flow(photos, sheet, columns, real)
    }
}

/**
 * All layouts for cards and papers as small pictures. [count] is the number of pictures that wait to be placed. Layouts
 * with as many places come first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutSheet(count: Int, onDismiss: () -> Unit, onPick: (LayoutChoice) -> Unit) {
    var sheet by remember { mutableStateOf(Sheets.A4) }
    val fitting = remember(count) { CardSheets.ALL.sortedBy { t -> val n = t.on(Sheets.A4).pages.sumOf { p -> p.items.count { it is PhotoItem } }; if (count == 0) 0 else if (n >= count) n - count else MANY + count - n } }
    ModalBottomSheet(onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyVerticalGrid(GridCells.Adaptive(104.dp), Modifier.heightIn(max = 640.dp).navigationBarsPadding().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(stringResource(R.string.parts_choose_layout), style = MaterialTheme.typography.headlineSmall)
                    Pills(PAPERS, sheet, { sheet = it }, { it.label })
                }
            }
            if (count > 0) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.parts_one_after_other)) }
                items(listOf(LayoutChoice.Rows(1, false, sheet), LayoutChoice.Rows(2, false, sheet), LayoutChoice.Rows(3, false, sheet), LayoutChoice.Rows(2, true, sheet)), key = { "rows ${it.columns} ${it.real}" }) { rows ->
                    Sample(rows.design(List(count.coerceAtMost(8)) { "" to CARD }), if (rows.real) stringResource(R.string.parts_real_size_card) else if (rows.columns == 1) stringResource(R.string.parts_one_row) else stringResource(R.string.parts_row, rows.columns)) { onPick(rows) }
                }
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle(stringResource(R.string.parts_places)) }
            }
            items(fitting, key = { it.id }) { t -> Sample(remember(t, sheet) { t.on(sheet) }, t.label) { onPick(LayoutChoice.Places(t, sheet)) } }
        }
    }
}

@Composable
private fun Sample(design: Design, label: String, onClick: () -> Unit) = Column(Modifier.clip(MaterialTheme.shapes.medium).clickable(role = Role.Button, onClick = onClick).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.fillMaxWidth().aspectRatio(design.width / design.height).shadow(3.dp).background(Color.White).border(1.dp, MaterialTheme.colorScheme.outlineVariant)) { DesignSample(design, Modifier.matchParentSize()) }
    Text(label, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 2)
}

private val PAPERS = listOf(Sheets.A4, Sheets.A4.turned.let { Sheet("A4 sideways", it.width, it.height) }, Sheets.A5, Sheets.CARD_4X6)
private const val CARD = 1.585f
private const val MANY = 100
