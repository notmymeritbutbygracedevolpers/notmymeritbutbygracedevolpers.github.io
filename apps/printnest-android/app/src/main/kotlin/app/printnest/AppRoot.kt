package app.printnest

import android.net.Uri
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.printnest.core.camera.MagnifierScreen
import app.printnest.core.model.PrintError
import app.printnest.core.ui.Art
import app.printnest.core.ui.Glyph
import app.printnest.core.ui.Illustration
import app.printnest.core.ui.Inks
import app.printnest.core.ui.LocalCramped
import app.printnest.core.ui.LocalEdge
import app.printnest.core.ui.LocalExtras
import app.printnest.core.ui.LocalSideways
import app.printnest.core.ui.LocalTabBack
import app.printnest.core.ui.Mishaps
import app.printnest.core.ui.halftone
import app.printnest.core.ui.isCramped
import app.printnest.core.ui.isSideways
import app.printnest.core.ui.lowAndWide
import app.printnest.feature.campus.CampusScreen
import app.printnest.feature.cover.CoverScreen
import app.printnest.feature.design.EditorScreen
import app.printnest.feature.design.GalleryScreen
import app.printnest.feature.design.Kind
import app.printnest.feature.history.HistoryScreen
import app.printnest.feature.home.FilesScreen
import app.printnest.feature.home.HomeLinks
import app.printnest.feature.home.HomeScreen
import app.printnest.feature.home.HomeViewModel
import app.printnest.feature.photos.PhotosScreen
import app.printnest.feature.preview.PreviewLinks
import app.printnest.feature.preview.PreviewScreen
import app.printnest.feature.preview.RunScreen
import app.printnest.feature.printers.AddPrinterScreen
import app.printnest.feature.printers.PrinterDetailsScreen
import app.printnest.feature.printers.PrintersScreen
import app.printnest.feature.printers.UsbScreen
import app.printnest.feature.scan.ScanScreen
import app.printnest.feature.settings.SettingsScreen
import app.printnest.feature.settings.TextPageScreen
import app.printnest.feature.templates.CreateScreen
import app.printnest.feature.templates.MakerScreen
import app.printnest.feature.tools.ToolsScreen
import app.printnest.feature.viewer.ViewerScreen
import app.printnest.feature.web.WebScreen
import app.printnest.feature.widgets.WidgetsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import app.printnest.core.ui.R as Ui

/** Keeps the clock and battery readable. The look chosen in the app can differ from the look of the phone. */
@Composable
private fun SystemIcons(onDark: Boolean) {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !onDark
            isAppearanceLightNavigationBars = !onDark
        }
    }
}

@Composable
fun AppRoot(welcomed: Boolean, shared: MutableStateFlow<List<Uri>>, words: MutableStateFlow<String?>, door: MutableStateFlow<String?>, onWelcomed: () -> Unit) {
    val uris by shared.collectAsStateWithLifecycle()
    val said by words.collectAsStateWithLifecycle()
    val page by door.collectAsStateWithLifecycle()
    val arrived = uris.isNotEmpty() || said != null
    // A shared file goes straight to its preview. The welcome can wait until the app is opened by itself.
    var openedWithFile by rememberSaveable { mutableStateOf(false) }
    if ((arrived || page != null) && !openedWithFile) openedWithFile = true
    val greeted = remember { mutableStateOf(false) }
    if (!welcomed && !openedWithFile) {
        SideEffect { greeted.value = true }
        SystemIcons(onDark = true)
        Edition.Welcome(onWelcomed)
        return
    }
    // Whoever types a name there and goes on quickly would find the keyboard over the next page, because Android opens it with a delay.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(greeted.value) {
        if (greeted.value) repeat(4) {
            keyboard?.hide()
            delay(LATE_MS)
        }
    }
    // Some pages, such as the camera, are dark in every look. The clock has to be read there too.
    val edge = remember { mutableStateOf<Color?>(null) }
    SystemIcons(onDark = edge.value?.let { it.luminance() < 0.4f } ?: LocalExtras.current.dark)
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tabs = Edition.tabs()
    val onTab = tabs.any { it.route == route }
    // Home opens what other apps share, so a file that arrives on another screen leads there first.
    LaunchedEffect(arrived, route) { if (arrived && route != null && route != "home" && !nav.popBackStack("home", false)) nav.tab("home") }
    // A notice or a widget leads to one page. The arrow there goes back to the first page.
    LaunchedEffect(page, route) {
        val wanted = page
        if (wanted != null && route != null) {
            door.value = null
            routeOf(wanted)?.let { to -> nav.popBackStack(Edition.start, false); nav.go(to, tabs) }
        }
    }
    Surface(Modifier.fillMaxSize(), color = edge.value ?: MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
        // The window says how the phone is held. It is measured before the keyboard takes its part.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val low = lowAndWide(maxWidth, maxHeight)
            val wide = maxWidth >= 720.dp || low
            val bars = WindowInsets.systemBars.asPaddingValues()
            val padding = PaddingValues(top = bars.calculateTopPadding(), bottom = bars.calculateBottomPadding() + if (wide) 0.dp else 84.dp)
            // The keyboard pushes everything up, so that no field and no button is left behind it.
            // On a phone that lies on its side, Android's own buttons and the hole for the camera are at the left or right.
            val keyboard = WindowInsets.ime
            val density = LocalDensity.current
            val typing by remember(keyboard, density) { derivedStateOf { keyboard.getBottom(density) > 0 } }
            Box(Modifier.fillMaxSize().imePadding().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))) {
                CompositionLocalProvider(LocalSideways provides low, LocalCramped provides (low && typing), LocalEdge provides edge) {
                    Row(Modifier.fillMaxSize()) {
                        if (wide && onTab) SideRail(tabs, route) { nav.tab(it) }
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                            Screens(nav, tabs, padding, shared, uris, words, said)
                            // Pages without a bar of their own scroll away under the clock, and both can be read.
                            if (route in OPEN_ON_TOP) {
                                val paper = MaterialTheme.colorScheme.background
                                Box(Modifier.fillMaxWidth().height(bars.calculateTopPadding() + 6.dp).background(Brush.verticalGradient(0f to paper.copy(alpha = 0.94f), 0.75f to paper.copy(alpha = 0.9f), 1f to paper.copy(alpha = 0f))))
                            }
                        }
                    }
                }
                // While somebody types, the room above the keyboard belongs to what is found.
                if (!wide && onTab && !typing) {
                    val paper = MaterialTheme.colorScheme.background
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(padding.calculateBottomPadding() + 26.dp).background(Brush.verticalGradient(0f to paper.copy(alpha = 0f), 0.55f to paper.copy(alpha = 0.92f), 1f to paper)))
                    FloatingBar(tabs, route, Modifier.align(Alignment.BottomCenter)) { nav.tab(it) }
                }
            }
        }
    }
    val mishap by Mishaps.last.collectAsStateWithLifecycle()
    mishap?.let { Mishap(it, Mishaps::seen) }
}

private const val LATE_MS = 400L

/** The large pages, in both editions. All others have a bar with a title that stays. */
private val OPEN_ON_TOP = setOf("home", "create", "printers", "queue", "hub", "clients", "books", "portals")

/** Something that no page has foreseen. The page below is still there. */
@Composable
private fun Mishap(error: PrintError, onSeen: () -> Unit) = AlertDialog(
    onSeen, confirmButton = { Button(onSeen) { Text(stringResource(R.string.app_ok)) } }, icon = { Glyph(Ui.drawable.ic_info) }, title = { Text(error.title) },
    text = { Text("${error.message}\n\n${error.nextStep}") },
)

private fun NavHostController.tab(route: String) = navigate(route) {
    popUpTo(Edition.start) { saveState = true }
    launchSingleTop = true
    restoreState = true
}

/** A quick second tap finds the page on top already, and does not open it twice. */
private fun NavHostController.open(route: String) = navigate(route) { launchSingleTop = true }

private fun NavHostController.go(route: String, tabs: List<Tab>) = if (tabs.any { it.route == route }) tab(route) else open(route)

@Composable
private fun FloatingBar(tabs: List<Tab>, current: String?, modifier: Modifier, onPick: (String) -> Unit) {
    Surface(modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 12.dp).widthIn(max = 460.dp).fillMaxWidth(), shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 14.dp) {
        Row(Modifier.padding(7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { tabs.forEach { TabItem(it, it.route == current, Modifier.weight(1f), onPick) } }
    }
}

@Composable
private fun SideRail(tabs: List<Tab>, current: String?, onPick: (String) -> Unit) {
    // While somebody types there is hardly any height left. The bar stays empty then, and nothing beside it moves.
    if (isCramped()) return Box(Modifier.fillMaxHeight().width(116.dp).background(MaterialTheme.colorScheme.surfaceContainer))
    // On a phone that lies on its side the five places share the little height that there is.
    val low = isSideways()
    Column(
        Modifier.fillMaxHeight().background(MaterialTheme.colorScheme.surfaceContainer).statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = if (low) 6.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(if (low) 4.dp else 10.dp, Alignment.CenterVertically),
    ) {
        tabs.forEach { TabItem(it, it.route == current, Modifier.weight(1f, fill = false).size(92.dp, 68.dp), onPick) }
    }
}

@Composable
private fun TabItem(tab: Tab, selected: Boolean, modifier: Modifier, onPick: (String) -> Unit) {
    val content = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.clip(CircleShape).background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent).selectable(selected, role = Role.Tab) { onPick(tab.route) }.padding(vertical = if (isSideways()) 3.dp else 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Glyph(if (selected) tab.filled else tab.icon, tint = content)
        Text(tab.label, color = content, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@Composable
private fun Screens(nav: NavHostController, tabs: List<Tab>, padding: PaddingValues, shared: MutableStateFlow<List<Uri>>, uris: List<Uri>, words: MutableStateFlow<String?>, said: String?) {
    // The arrow works once. A quick second tap would close the page below as well, and in the end leave the app empty.
    val back: () -> Unit = { if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED && nav.previousBackStackEntry != null) nav.popBackStack() }
    val preview: (String) -> Unit = { nav.open("preview/$it") }
    val photos: () -> Unit = { nav.open("photos") }
    val view: (String) -> Unit = { nav.open("view/$it") }
    val create: (String) -> Unit = { nav.open(if (Kind.entries.any { k -> k.id == it }) "designs/$it" else "make/$it") }
    val cover: (String) -> Unit = { nav.open("cover?document=$it") }
    val design: (String) -> Unit = { nav.open("design/$it") }
    val usb: () -> Unit = { nav.open("usb") }
    val queue: () -> Unit = {
        nav.popBackStack(Edition.start, false)
        nav.go("queue", tabs)
    }
    val home: () -> Unit = { if (!nav.popBackStack("home", false)) nav.tab("home") }
    val ways = Ways(padding, back, preview, design) { name -> routeOf(name)?.let { nav.go(it, tabs) } }
    // What is a tab in one edition is an ordinary page with an arrow in the other.
    val page: @Composable (String, @Composable () -> Unit) -> Unit = { route, content -> CompositionLocalProvider(LocalTabBack provides if (tabs.any { it.route == route }) null else back, content = content) }
    val id = listOf(navArgument("id") { type = NavType.StringType })
    NavHost(
        nav, Edition.start, Modifier.fillMaxSize(),
        enterTransition = { slideInHorizontally { it / 8 } + fadeIn() }, exitTransition = { fadeOut() }, popEnterTransition = { fadeIn() }, popExitTransition = { slideOutHorizontally { it / 8 } + fadeOut() },
    ) {
        composable("home") {
            val model: HomeViewModel = hiltViewModel()
            LaunchedEffect(uris) {
                if (uris.isNotEmpty()) {
                    shared.value = emptyList()
                    model.open(uris)
                }
            }
            LaunchedEffect(said) {
                said?.let { text ->
                    words.value = null
                    if (isAddress(text)) nav.open("web?address=${Uri.encode(text.trim())}") else model.note(text, NOTE_PT)
                }
            }
            val links = HomeLinks(
                document = preview, addPrinter = { nav.open("add") }, printer = { nav.open("printer/$it") }, scan = { nav.open("scan") }, web = { nav.open("web") },
                tools = { nav.open("tools") }, run = { nav.open("run") }, cover = { nav.open("cover") }, create = create, photos = photos, files = { nav.open("files") }, pdfs = { nav.open("files?show=pdf") }, usb = usb, queue = queue, settings = { nav.open("settings") }, magnifier = { nav.open("magnifier") }, campus = { nav.open("campus") }, widgets = { nav.open("widgets") }, others = Edition.others(ways),
            )
            HomeScreen(links, padding, model)
        }
        Edition.pages(this, ways)
        composable("create") { page("create") { CreateScreen(padding, photos, create) } }
        composable("photos") { PhotosScreen(back, preview, design) }
        composable("magnifier") { MagnifierScreen(back) }
        composable("widgets") { WidgetsScreen(back) }
        composable("campus") { CampusScreen(back, { ids -> preview(ids.joinToString(",")) }) }
        composable("files?show={show}", listOf(navArgument("show") { type = NavType.StringType; defaultValue = "" })) { FilesScreen(it.arguments?.getString("show") == "pdf", back, preview, photos) }
        composable("usb") { UsbScreen(back, { nav.open("add") }, queue) }
        composable("printers") { page("printers") { PrintersScreen(padding, { nav.open("add") }, { nav.open("printer/$it") }) } }
        composable("queue") { page("queue") { HistoryScreen(padding, home) } }
        composable("preview/{id}?then={then}", id + navArgument("then") { type = NavType.StringType; defaultValue = "" }) {
            PreviewScreen(PreviewLinks(back, { nav.open("add") }, { nav.popBackStack(Edition.start, false); nav.open("run") }, photos, cover, view))
        }
        composable("run") { RunScreen(home, queue, cover) }
        composable("cover?document={document}", listOf(navArgument("document") { type = NavType.StringType; defaultValue = "" })) { CoverScreen(back, preview, { nav.open("add") }) }
        composable("view/{id}?mode={mode}", id + navArgument("mode") { type = NavType.StringType; defaultValue = "" }) { ViewerScreen(back, preview, { next -> nav.popBackStack(); view(next) }, cover) }
        composable("add") { AddPrinterScreen(back, onAdded = { nav.popBackStack("add", true) }, onUsb = usb) }
        composable("printer/{id}", id) { PrinterDetailsScreen(back, { nav.popBackStack("printer/{id}", true) }, queue, { nav.open("scan?scanner=${Uri.encode(it)}") }, usb) }
        composable("scan?scanner={scanner}", listOf(navArgument("scanner") { type = NavType.StringType; defaultValue = "" })) { ScanScreen(back, preview, usb, design) }
        composable("web?address={address}", listOf(navArgument("address") { type = NavType.StringType; defaultValue = "" })) { WebScreen(back, preview, it.arguments?.getString("address").orEmpty()) }
        composable("tools") { ToolsScreen(back, preview, { id, mode -> nav.open("view/$id?mode=$mode") }) }
        composable("designs/{kind}", listOf(navArgument("kind") { type = NavType.StringType })) { GalleryScreen(back, design) }
        composable("design/{id}", id) { EditorScreen(back, preview) }
        composable("make/{type}", listOf(navArgument("type") { type = NavType.StringType })) { MakerScreen(back, preview) }
        composable("settings") { SettingsScreen(back, { nav.open("page/$it") }, { nav.open("widgets") }, BuildConfig.VERSION_NAME) }
        composable("page/{name}", listOf(navArgument("name") { type = NavType.StringType })) { TextPageScreen(it.arguments?.getString("name").orEmpty(), back) }
    }
}

private const val NOTE_PT = 12f

/** The page behind a name from a notice or a widget. Other apps can send such names too, so what is not known leads nowhere. */
private fun routeOf(name: String): String? {
    val what = name.substringBefore('/')
    val which = name.substringAfter('/', "")
    Edition.route(what, which)?.let { return it }
    if (which.isEmpty()) return when (what) {
        in PAGES -> what
        "pdfs" -> "files?show=pdf"
        else -> null
    }
    return when (what) {
        "preview" -> "preview/$which"
        "send" -> "preview/$which?then=send"
        "cover" -> "cover?document=$which"
        "make" -> if (Kind.entries.any { it.id == which }) "designs/$which" else null
        else -> null
    }
}

private val PAGES = setOf("home", "create", "printers", "queue", "scan", "photos", "magnifier", "widgets", "campus", "tools", "web", "usb", "run", "files", "settings", "cover", "add")

/** A link that is shared from a browser opens as a page. Everything else is printed as the words that it is. */
private fun isAddress(text: String): Boolean = text.trim().let { (it.startsWith("https://") || it.startsWith("http://")) && it.none(Char::isWhitespace) }

/** Shown once. One screen, one button. The dark picture reaches under the clock, so the system icons turn white here. */
@Composable
internal fun FirstPage(onDone: () -> Unit) {
    val extras = LocalExtras.current
    Box(Modifier.fillMaxSize().background(extras.hero).halftone(lerp(extras.hero, Inks.Cyan, 0.5f), 18.dp).halftone(lerp(extras.hero, Inks.Magenta, 0.6f), 18.dp, fromRight = false, strength = 0.6f)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        ) {
            Illustration(Art.PRINTING, Modifier.widthIn(max = 320.dp))
            Text(stringResource(R.string.app_print_anything_from_phone), style = MaterialTheme.typography.displaySmall, color = Color.White, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.app_photos_files_web_pages_scans),
                style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.88f), textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 440.dp),
            )
            Button(onDone, Modifier.widthIn(min = 220.dp).padding(top = 8.dp), colors = ButtonDefaults.buttonColors(containerColor = Inks.Yellow, contentColor = Inks.Key), contentPadding = PaddingValues(horizontal = 36.dp, vertical = 18.dp)) {
                Text(stringResource(R.string.app_start), style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}
