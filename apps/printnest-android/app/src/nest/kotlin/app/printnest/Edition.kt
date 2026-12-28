package app.printnest

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import app.printnest.core.ui.TileSpec
import app.printnest.core.ui.R as Ui

/** PrintNest itself: everything about printing, scanning and papers. */
internal object Edition : AppEdition {
    override val start = "home"

    override val shortcuts: List<Shortcut> = listOf(
        Shortcut("pdfs", R.string.nestapp_shortcut_pdf, Ui.drawable.ic_picture_as_pdf), Shortcut("scan", R.string.nestapp_shortcut_scan, Ui.drawable.ic_document_scanner),
        Shortcut("photos", R.string.nestapp_shortcut_photos, Ui.drawable.ic_photo_library), Shortcut("cover", R.string.nestapp_shortcut_cover, Ui.drawable.ic_policy),
    )

    @Composable
    override fun tabs(): List<Tab> = listOf(
        Tab("home", stringResource(R.string.nestapp_home), Ui.drawable.ic_home, Ui.drawable.ic_home_fill), Tab("create", stringResource(R.string.nestapp_create), Ui.drawable.ic_dashboard, Ui.drawable.ic_dashboard_fill),
        Tab("printers", stringResource(R.string.nestapp_printers), Ui.drawable.ic_print, Ui.drawable.ic_print_fill), Tab("queue", stringResource(R.string.nestapp_queue), Ui.drawable.ic_history, Ui.drawable.ic_history_fill),
    )

    /** There are none: all pages of PrintNest are in both apps. */
    override fun pages(graph: NavGraphBuilder, ways: Ways) = Unit

    override fun route(what: String, which: String): String? = null

    @Composable
    override fun others(ways: Ways): List<TileSpec> = emptyList()

    @Composable
    override fun Welcome(onDone: () -> Unit) = FirstPage(onDone)

    @Composable
    override fun Frame(content: @Composable () -> Unit) = content()
}
