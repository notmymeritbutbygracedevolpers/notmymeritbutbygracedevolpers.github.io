package app.printnest

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import app.printnest.core.ui.TileSpec

/** A page that has its place in the bar at the bottom. */
internal class Tab(val route: String, val label: String, val icon: Int, val filled: Int)

/** What the frame gives to the pages of an edition: the room that they have, and the ways to all other pages. */
internal class Ways(val padding: PaddingValues, val back: () -> Unit, val preview: (String) -> Unit, val design: (String) -> Unit, val go: (String) -> Unit)

/** What the two apps that are built from this source do differently. Each has an `Edition` of its own in `src/nest` or `src/hub`. */
internal interface AppEdition {
    /** The page that the app begins with. */
    val start: String

    /** Pages that can be opened by holding the icon of the app. */
    val shortcuts: List<Shortcut>

    @Composable
    fun tabs(): List<Tab>

    /** Pages that only this edition has. */
    fun pages(graph: NavGraphBuilder, ways: Ways)

    /** The route of a page that only this edition has, or null. */
    fun route(what: String, which: String): String?

    /** Tiles for pages that are a tab in the other edition only. */
    @Composable
    fun others(ways: Ways): List<TileSpec>

    /** Shown once, before anything else. */
    @Composable
    fun Welcome(onDone: () -> Unit)

    /** Stands around everything that the app shows. */
    @Composable
    fun Frame(content: @Composable () -> Unit)
}
