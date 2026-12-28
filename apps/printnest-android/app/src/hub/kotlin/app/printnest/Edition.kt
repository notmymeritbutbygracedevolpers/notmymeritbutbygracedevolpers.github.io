package app.printnest

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import app.printnest.core.ui.TileSpec
import app.printnest.feature.hub.AgeScreen
import app.printnest.feature.hub.BookScreen
import app.printnest.feature.hub.BooksScreen
import app.printnest.feature.hub.ClientScreen
import app.printnest.feature.hub.ClientsScreen
import app.printnest.feature.hub.HubLinks
import app.printnest.feature.hub.HubScreen
import app.printnest.feature.hub.HubSettingsScreen
import app.printnest.feature.hub.HubWelcome
import app.printnest.feature.hub.JobsScreen
import app.printnest.feature.hub.Locked
import app.printnest.feature.hub.PolicyScreen
import app.printnest.feature.hub.PortalScreen
import app.printnest.feature.hub.PortalsScreen
import app.printnest.feature.hub.PremiumScreen
import app.printnest.feature.hub.RenewalsScreen
import app.printnest.feature.hub.SheetScreen
import app.printnest.core.ui.R as Ui

/** The personal app of an insurance agent: clients, renewals, jobs, books and portals, with all of PrintNest inside. */
internal object Edition {
    /** The page that the app begins with. */
    const val START = "hub"

    val SHORTCUTS: List<Shortcut> = listOf(
        Shortcut("renewals", R.string.hubapp_shortcut_renewals, Ui.drawable.ic_event_repeat), Shortcut("clients", R.string.hubapp_shortcut_clients, Ui.drawable.ic_person_search),
        Shortcut("pdfs", R.string.hubapp_shortcut_policy, Ui.drawable.ic_policy), Shortcut("portals", R.string.hubapp_shortcut_portals, Ui.drawable.ic_language),
    )

    @Composable
    fun tabs(): List<Tab> = listOf(
        Tab("hub", stringResource(R.string.hubapp_hub), Ui.drawable.ic_space_dashboard, Ui.drawable.ic_space_dashboard_fill), Tab("clients", stringResource(R.string.hubapp_clients), Ui.drawable.ic_groups, Ui.drawable.ic_groups_fill),
        Tab("home", stringResource(R.string.hubapp_print), Ui.drawable.ic_print, Ui.drawable.ic_print_fill), Tab("books", stringResource(R.string.hubapp_books), Ui.drawable.ic_menu_book, Ui.drawable.ic_menu_book_fill),
        Tab("portals", stringResource(R.string.hubapp_portals), Ui.drawable.ic_language, Ui.drawable.ic_language_fill),
    )

    fun NavGraphBuilder.pages(ways: Ways) {
        val links = HubLinks(ways.back, ways.go, ways.preview, ways.design)
        val id = listOf(navArgument("id") { type = NavType.StringType })
        fun flag(name: String) = navArgument(name) { type = NavType.BoolType; defaultValue = false }
        composable("hub") { HubScreen(links, ways.padding) }
        composable("clients") { ClientsScreen(links, ways.padding) }
        composable("client/{id}", id) { ClientScreen(links) }
        composable("renewals") { RenewalsScreen(links) }
        composable("policy/{id}?remind={remind}", id + flag("remind")) { PolicyScreen(links, it.arguments?.getBoolean("remind") == true) }
        composable("jobs?new={new}", listOf(flag("new"))) { JobsScreen(links, it.arguments?.getBoolean("new") == true) }
        composable("books") { BooksScreen(links, ways.padding) }
        composable("book/{id}?add={add}", id + flag("add")) { BookScreen(links, it.arguments?.getBoolean("add") == true) }
        composable("portals") { PortalsScreen(links, ways.padding) }
        composable("portal/{id}?at={at}", id + navArgument("at") { type = NavType.IntType; defaultValue = -1 }) { PortalScreen(links, it.arguments?.getInt("at") ?: -1) }
        composable("premium") { PremiumScreen(ways.back) }
        composable("age") { AgeScreen(ways.back) }
        composable("sheet") { SheetScreen(ways.back) }
        composable("hubsettings") { HubSettingsScreen(links) }
    }

    /** The route of a page that only this edition has. */
    fun route(what: String, which: String): String? = if (which.isEmpty()) what.takeIf { it in PAGES } else when (what) {
        "client", "policy", "book" -> "$what/$which"
        "remind" -> "policy/$which?remind=true"
        "line" -> "book/$which?add=true"
        "jobs" -> "jobs?new=true"
        // The number after the comma is one of the shortcuts of the portal.
        "portal" -> "portal/${which.substringBefore(',')}?at=${which.substringAfter(',', "").toIntOrNull() ?: -1}"
        else -> null
    }

    private val PAGES = setOf("hub", "clients", "renewals", "jobs", "books", "portals", "premium", "age", "sheet", "hubsettings")

    /** The tabs of PrintNest that had to make room for those of the hub. */
    @Composable
    fun others(ways: Ways): List<TileSpec> = listOf(
        TileSpec(Ui.drawable.ic_dashboard, stringResource(R.string.hubapp_create), "") { ways.go("create") }, TileSpec(Ui.drawable.ic_print, stringResource(R.string.hubapp_printers), "") { ways.go("printers") }, TileSpec(Ui.drawable.ic_history, stringResource(R.string.hubapp_queue), "") { ways.go("queue") },
    )

    @Composable
    fun Welcome(onDone: () -> Unit) = HubWelcome(onDone)

    /** Stands around everything that the app shows: the lock, when the user wants one. */
    @Composable
    fun Frame(content: @Composable () -> Unit) = Locked(content = content)
}
