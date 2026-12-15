package dev.appbuilder

import android.app.Activity
import android.widget.Toast
import android.os.Bundle
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private sealed interface Route {
    data object Main : Route
    data object New : Route
    data object About : Route
    data object Builds : Route
    data object Env : Route
    class Hub(val p: Project) : Route
    class Import(val a: Analysis) : Route
    class Proj(val p: Project, val openAt: Pair<String, Int>? = null) : Route
    class Build(val p: Project, val start: Boolean, val ready: Boolean = false, val back: Route? = null) : Route
    class Log(val item: HistoryItem, val back: Route = Route.Main) : Route
    class Result(val p: Project, val variant: BuildVariant, val back: Route? = null) : Route
    class Config(val p: Project) : Route
    class Deps(val p: Project) : Route
    class Git(val p: Project) : Route
    class Preview(val p: Project) : Route
    class Web(val p: Project) : Route
    class Browse(val dir: File) : Route
    class Terminal(val p: Project?, val command: String? = null) : Route
    class TermPrefs(val back: Route) : Route
    class GitHub(val p: Project?) : Route
    data object Clone : Route
}

/** The file another app asked us to open (Open with, Share). Consumed once by Root. */
private object Incoming { var uri by mutableStateOf<android.net.Uri?>(null); var rest: List<android.net.Uri> = emptyList() }

/** The real file in shared storage behind a URI that another app sent, or null when there is none (a download, a cache copy). */
private fun realFile(ctx: android.content.Context, uri: android.net.Uri): File? {
    if (uri.scheme == "file") return uri.path?.let { ExternalFolders.normalizeStoragePath(it) }?.let(::File)?.takeIf { it.isFile }
    if (uri.authority == "com.android.externalstorage.documents") {
        val id = runCatching { android.provider.DocumentsContract.getDocumentId(uri) }.getOrNull()
        return id?.let { ExternalFolders.treeToPath(it) }?.let(::File)?.takeIf { it.isFile }
    }
    val link = ctx.contentResolver.openFileDescriptor(uri, "r")?.use { runCatching { android.system.Os.readlink("/proc/self/fd/${it.fd}") }.getOrNull() } ?: return null
    return ExternalFolders.normalizeStoragePath(link)?.let(::File)?.takeIf { it.isFile }
}

private fun fileOf(i: android.content.Intent?): android.net.Uri? = when (i?.action) {
    android.content.Intent.ACTION_VIEW, android.content.Intent.ACTION_EDIT -> i.data
    android.content.Intent.ACTION_SEND ->
        if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
        else @Suppress("DEPRECATION") i.getParcelableExtra(android.content.Intent.EXTRA_STREAM)
    // Several files shared at once: the first opens, the rest are copied next to it.
    android.content.Intent.ACTION_SEND_MULTIPLE ->
        (if (android.os.Build.VERSION.SDK_INT >= 33) i.getParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, android.net.Uri::class.java)
        else @Suppress("DEPRECATION") i.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))?.also { Incoming.rest = it.drop(1) }?.firstOrNull()
    else -> null
}

class MainActivity : ComponentActivity() {
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Incoming.uri = fileOf(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) Incoming.uri = fileOf(intent)
        enableEdgeToEdge()
        L.apply(Prefs(this).language)
        LearnedStore.file = java.io.File(filesDir, "learned-toolchain.txt")
        GitEnv.configure(filesDir)
        setContent { Root() }
    }
}

@Composable
private fun Root() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { ProjectRepo(ctx) }
    val env = remember { BuildEnvironment(ctx) }
    val prefs = remember { Prefs(ctx) }

    var theme by remember { mutableStateOf(prefs.theme) }
    var fontSize by remember { mutableIntStateOf(prefs.fontSize) }
    var language by remember { mutableStateOf(prefs.language) }
    var wrap by remember { mutableStateOf(prefs.wordWrap) }
    var glass by remember { mutableStateOf(prefs.glass) }
    var exts by remember { mutableStateOf(Extensions.parse(prefs.extensions)) }
    val editorPalette = remember(exts) { themedPalette(Extensions.activeTheme(exts)) }
    var projects by remember { mutableStateOf(repo.list()) }
    var route by remember { mutableStateOf<Route>(Route.Main) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    /** True while the person came through the project's home: its tools go back there, not to the editor. */
    var fromHub by remember { mutableStateOf(false) }
    fun home(pr: Project): Route = if (fromHub) Route.Hub(pr) else Route.Proj(pr)
    var pendingComponent by remember { mutableStateOf<EnvComponent?>(null) }
    val build by BuildManager.state.collectAsState()

    // Crash recovery: a RUNNING marker with no live build means the app died mid-build.
    var unfinished by remember {
        mutableStateOf(if (BuildManager.state.value.running) null else projects.firstOrNull { File(it.dir, RUNNING).exists() })
    }

    val dark = when (theme) { "Dark" -> true; "Light" -> false; else -> isSystemInDarkTheme() }
    fun reload() { projects = repo.list() }

    val zipPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val a = withContext(Dispatchers.IO) { repo.analyze(uri) }
            route = Route.Import(a)
        }
    }
    fun hasAllFiles(): Boolean =
        if (android.os.Build.VERSION.SDK_INT >= 30) android.os.Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var pendingAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    /** Opens the build screen: the chooser for a new build, but the running or just finished build when there is one for this project. */
    fun buildRoute(pr: Project): Route {
        val b = BuildManager.state.value
        val has = b.project == pr.name && (b.running || b.result != null)
        return Route.Build(pr, false, !has)
    }
    var banner by remember { mutableStateOf<BannerMsg?>(null) }
    /** Messages that need a decision stay as a banner with an action, instead of a toast that disappears. */
    fun toast(m: String, action: String? = null, onAction: (() -> Unit)? = null) { banner = BannerMsg(tr(m), action?.let { tr(it) }, onAction) }
    var updateTarget by remember { mutableStateOf<Project?>(null) }
    var updateJob by remember { mutableStateOf<UpdateJob?>(null) }
    val updatePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val pr = updateTarget
        if (uri != null && pr != null) scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val f = File(ctx.cacheDir, "update-incoming.zip")
                    ctx.contentResolver.openInputStream(uri)!!.use { i -> f.outputStream().use { o -> i.copyTo(o) } }
                    UpdateJob(pr, f, ZipUpdate.plan(f, pr.dir))
                }
            }
            r.onSuccess { updateJob = it }.onFailure { toast("Not a valid ZIP file") }
        }
    }
    /** Opens a folder of the storage where it is: no copy, the editor and the file manager see the same files. */
    fun openInPlace(dir: File, file: File? = null) {
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { repo.openInPlace(dir) } }
            r.onSuccess { reload(); route = Route.Proj(it, file?.let { f -> f.relativeTo(dir).path to 1 }) }
                .onFailure { toast(StorageMsg.MISSING) }
        }
    }
    fun openInPlace(path: String) = openInPlace(File(path))
    val accessResult = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val act = pendingAction; pendingAction = null
        if (act != null && hasAllFiles()) act()
    }
    val accessLegacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val act = pendingAction; pendingAction = null
        if (ok && act != null) act()
    }
    /** Runs [then] now when all files are reachable, else after the person allows it. */
    fun withAccess(then: () -> Unit) {
        if (hasAllFiles()) { then(); return }
        pendingAction = then
        toast(StorageMsg.NEEDS_ACCESS)
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            val i = android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))
            accessResult.launch(i)
        } else accessLegacy.launch(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }
    fun askAccess(path: String) = withAccess { openInPlace(path) }
    fun importCopy(uri: android.net.Uri) {
        // Keep access after the app restarts, so the project can be synced with this folder later.
        runCatching {
            ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        scope.launch {
            val a = withContext(Dispatchers.IO) { repo.analyzeTree(uri) }
            route = Route.Import(a)
        }
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch {
            val path = runCatching { ExternalFolders.treeToPath(android.provider.DocumentsContract.getTreeDocumentId(uri)) }.getOrNull()
            val copy = withContext(Dispatchers.IO) { repo.needsCopy(uri) }
            when {
                // Android and Flutter projects are built: a copy kept in sync with the folder.
                copy -> { toast(StorageMsg.COPY_FOR_BUILD); importCopy(uri) }
                // Python, JavaScript, web and the rest are edited where they are.
                path != null -> if (hasAllFiles()) openInPlace(path) else askAccess(path)
                // Not plain storage (a cloud drive, say): cannot be opened in place.
                else -> { toast(StorageMsg.NO_PATH); importCopy(uri) }
            }
        }
    }
    val chooseZip = { zipPicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }

    val archivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val c = pendingComponent
        if (uri != null && c != null) scope.launch {
            withContext(Dispatchers.IO) { env.runSafely(c.id) { env.importArchive(c, uri) } }
            reload()
        }
        pendingComponent = null
    }

    val libPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch { withContext(Dispatchers.IO) { runCatching { env.importLibrary(uri) } } }
    }

    val incoming = Incoming.uri
    LaunchedEffect(incoming) {
        val u = incoming ?: return@LaunchedEffect
        Incoming.uri = null
        // Own scope: clearing Incoming.uri changes this effect's key, which would cancel the work started here.
        scope.launch {
            // A file of the phone's storage is edited where it is; anything else (a download, a share, app-private folders such as WhatsApp's) is copied.
            val real = withContext(Dispatchers.IO) { runCatching { realFile(ctx, u) }.getOrNull() }
            val parent = real?.parentFile
            val appOwned = real?.path?.contains("/Android/") == true
            if (real != null && parent != null && !appOwned && hasAllFiles() && real.canWrite() && !withContext(Dispatchers.IO) { repo.needsCopyDir(parent) }) {
                openInPlace(parent, real)
                return@launch
            }
            val r = withContext(Dispatchers.IO) { runCatching { repo.importFile(u) } }
            val rest = Incoming.rest.also { Incoming.rest = emptyList() }
            if (rest.isNotEmpty()) withContext(Dispatchers.IO) { rest.forEach { runCatching { repo.importFile(it) } } }
            r.onSuccess { (pr, file) -> reload(); route = Route.Proj(pr, file to 1); toast(StorageMsg.OPENED_COPY) }
                .onFailure { android.widget.Toast.makeText(ctx, tr("Could not open this file") + ": " + (it.message ?: ""), android.widget.Toast.LENGTH_LONG).show() }
        }
    }

    AppTheme(dark) { CompositionLocalProvider(LocalGlass provides glass) {
        val p = LocalPalette.current
        val view = LocalView.current
        val inProject = route is Route.Proj || route is Route.Terminal
        val termLight = route is Route.Terminal && !TermThemes.byId(prefs.term.theme).let { it.bg < 0x808080 }
        // The editor has its own colours (dark, or the installed theme), so the system bar icons follow the screen, not the app theme.
        val darkScreen = when (route) { is Route.Proj -> editorPalette.dark; is Route.Terminal -> true; else -> dark }
        SideEffect {
            (view.context as? Activity)?.window?.let { w ->
                val c = WindowCompat.getInsetsController(w, view)
                c.isAppearanceLightStatusBars = termLight || !darkScreen
                c.isAppearanceLightNavigationBars = termLight || !darkScreen
            }
        }
        Column(Modifier.fillMaxSize().background(if (route is Route.Terminal) termColor(TermThemes.byId(prefs.term.theme).bg) else if (route is Route.Proj) editorPalette.bg else if (inProject) DarkPalette.bg else p.bg)
            .then(if (route is Route.Main || route is Route.Browse) Modifier else Modifier.navigationBarsPadding()).imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                BackHandler(enabled = route !is Route.Main) {
                    route = when (val r = route) {
                        is Route.Build -> r.back ?: home(r.p)
                        is Route.Config -> home(r.p)
                        is Route.Git -> home(r.p)
                        is Route.Preview -> home(r.p)
                        is Route.Web -> home(r.p)
                        is Route.Browse -> Route.Main
                        is Route.Terminal -> r.p?.let { home(it) } ?: Route.Main
                        is Route.GitHub -> r.p?.let { Route.Git(it) } ?: Route.Main
                        is Route.Deps -> home(r.p)
                        is Route.TermPrefs -> r.back
                        is Route.Proj -> if (fromHub) Route.Hub(r.p) else Route.Main
                        is Route.Result -> r.back ?: home(r.p)
                        is Route.Log -> r.back
                        else -> Route.Main
                    }
                    reload()
                }
                when (val r = route) {
                    Route.Main -> when (tab) {
                        0 -> ProjectsScreen(projects, { fromHub = true; route = Route.Hub(it) }, { route = Route.New }, chooseZip, { route = Route.Clone }, { folderPicker.launch(null) }, { withAccess { route = Route.Browse(File(ExternalFolders.PRIMARY)) } }, { pr -> route = buildRoute(pr) }, { pr -> if (BuildManager.state.value.let { it.running && it.project == pr.name }) BuildManager.cancel(); repo.delete(pr); reload() })
                        1 -> BuildTab(projects, env, { pr -> route = Route.Build(pr, false, false, Route.Main) }, { route = Route.Env }, { item -> route = Route.Log(item) })
                        else -> SettingsScreen(prefs, env, theme, { theme = it; prefs.theme = it }, fontSize, { fontSize = it.coerceIn(9, 28); prefs.fontSize = fontSize }, language, { language = it; prefs.language = it; L.apply(it) }, { route = Route.About }, { route = Route.GitHub(null) }, { route = Route.TermPrefs(Route.Main) }, { route = Route.Builds }, glass, { glass = it; prefs.glass = it }, { tab = 2; route = Route.Env }, exts, { exts = it; prefs.extensions = Extensions.format(it) })
                    }
                    is Route.Browse -> StorageBrowser(
                        r.dir,
                        onOpenFile = { f ->
                            val parent = f.parentFile
                            if (parent == null) return@StorageBrowser
                            if (repo.needsCopyDir(parent)) toast(StorageMsg.USE_IMPORT, StorageMsg.OPEN_FOLDER) { folderPicker.launch(null) } else openInPlace(parent, f)
                        },
                        onOpenFolder = { d -> if (repo.needsCopyDir(d)) toast(StorageMsg.USE_IMPORT, StorageMsg.OPEN_FOLDER) { folderPicker.launch(null) } else openInPlace(d) },
                        onBack = { route = Route.Main },
                    )
                    Route.New -> NewProjectScreen(repo, { route = Route.Main }, { reload(); fromHub = false; route = Route.Proj(it) }, ::withAccess, onBrowse = { withAccess { route = Route.Browse(File(ExternalFolders.PRIMARY)) } }, onOpenFolder = { folderPicker.launch(null) }, onImportZip = chooseZip)
                    is Route.Import -> ImportScreen(r.a, repo, env, { route = Route.Main }, chooseZip, { reload(); fromHub = false; route = Route.Proj(it) })
                    is Route.Hub -> ProjectHub(
                        r.p, onBack = { reload(); route = Route.Main },
                        onEditor = { f -> route = Route.Proj(r.p, f?.let { it to 1 }) },
                        onBuild = { route = buildRoute(r.p) },
                        onLastBuild = { route = Route.Build(r.p, false, false) },
                        onGit = { route = Route.Git(r.p) }, onTerminal = { route = Route.Terminal(r.p) }, onPreview = { route = Route.Preview(r.p) },
                        onDeps = { route = Route.Deps(r.p) }, onConfig = { route = Route.Config(r.p) }, onActions = { route = Route.GitHub(r.p) },
                        onUpdateZip = { updateTarget = r.p; updatePicker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, onDelete = { BuildManager.state.value.let { st -> if (st.running && st.project == r.p.name) BuildManager.cancel() }; repo.delete(r.p); reload(); route = Route.Main },
                        onRun = {
                            val pr = r.p
                            route = when {
                                pr.run.isNotBlank() -> Route.Terminal(pr, pr.run)
                                pr.language == "Web" -> Route.Web(pr)
                                else -> { Toast.makeText(ctx, tr("Nothing to run in this project"), Toast.LENGTH_SHORT).show(); route }
                            }
                        },
                    )
                    is Route.Proj -> CompositionLocalProvider(LocalPalette provides editorPalette) { ProjectScreen(
                        r.p, repo, fontSize, wrap, { wrap = !wrap; prefs.wordWrap = wrap }, { fontSize = it; prefs.fontSize = it }, r.openAt,
                        onBack = { reload(); route = if (fromHub) Route.Hub(r.p) else Route.Main },
                        onRun = {
                            val pr = r.p
                            route = when {
                                pr.android || pr.flutter -> buildRoute(pr)
                                pr.run.isNotBlank() -> Route.Terminal(pr, pr.run)
                                pr.language == "Web" -> Route.Web(pr)
                                else -> { Toast.makeText(ctx, tr("Nothing to run in this project"), Toast.LENGTH_SHORT).show(); route }
                            }
                        },
                        onExport = { scope.launch { shareFile(ctx, withContext(Dispatchers.IO) { repo.export(r.p) }, "application/zip") } },
                        onDeleted = { reload(); route = Route.Main },
                        onConfig = { route = Route.Config(r.p) },
                        onDeps = { route = Route.Deps(r.p) },
                        onGit = { route = Route.Git(r.p) },
                        onPreview = { route = Route.Preview(r.p) },
                        onTerminal = { route = Route.Terminal(r.p) },
                        exts = exts, onExts = { exts = it; prefs.extensions = Extensions.format(it) },
                    ) }
                    is Route.Build -> BuildScreen(
                        r.p, env, r.start, r.ready,
                        onBack = { reload(); route = r.back ?: home(r.p) },
                        onOpenSdk = { tab = 1; route = Route.Env },
                        onOpenConfig = { route = Route.Config(r.p) },
                        onOpenDeps = { route = Route.Deps(r.p) },
                        onResult = { v -> reload(); route = Route.Result(r.p, v, r.back) },
                        onError = { f, l -> route = Route.Proj(r.p, f to l) },
                    )
                    is Route.Result -> ResultScreen(r.p, r.variant) { reload(); route = r.back ?: home(r.p) }
                    is Route.Config -> ConfigScreen(r.p, repo) { reload(); route = home(r.p) }
                    is Route.Terminal -> CompositionLocalProvider(LocalPalette provides (if (termLight) LightPalette else DarkPalette)) {
                        TerminalScreen(env, r.p, r.command, onBack = { reload(); route = r.p?.let { home(it) } ?: Route.Main }, onOpenSdk = { tab = 1; route = Route.Env }, onSettings = { route = Route.TermPrefs(Route.Terminal(r.p)) })
                    }
                    is Route.TermPrefs -> TermPrefsScreen(prefs, env) { route = r.back }
                    is Route.Preview -> PreviewScreen(r.p, { route = home(r.p) }) { f, l -> route = Route.Proj(r.p, f to l) }
                    is Route.Web -> WebPreviewScreen(r.p) { route = home(r.p) }
                    is Route.Git -> GitScreen(r.p, { reload(); route = home(r.p) }, { route = Route.GitHub(r.p) })
                    is Route.GitHub -> GitHubScreen(repo, r.p, { route = r.p?.let { Route.Git(it) } ?: Route.Main }) { reload(); route = Route.Proj(it) }
                    Route.Clone -> CloneScreen(repo, "", { route = Route.Main }) { reload(); fromHub = false; route = Route.Proj(it) }
                    is Route.Deps -> DepsScreen(r.p, repo) { reload(); route = home(r.p) }
                    is Route.Log -> LogScreen(
                        r.item,
                        onBack = { route = r.back },
                        onResult = { route = Route.Result(r.item.project, BuildVariant.fromLabel(r.item.variant), r) },
                        onError = { f, l -> route = Route.Proj(r.item.project, f to l) },
                    )
                    Route.About -> AboutScreen(env) { route = Route.Main }
                    Route.Env -> Box(Modifier.fillMaxSize().statusBarsPadding()) {
                        SdkScreen(env, { c -> pendingComponent = c; archivePicker.launch(arrayOf("*/*")) }, { libPicker.launch(arrayOf("*/*")) }, { cmd -> route = Route.Terminal(null, cmd) }, title = "Build environment", onBack = { route = Route.Main })
                    }
                    Route.Builds -> Column(Modifier.fillMaxSize()) {
                        TopBar("Build history", onBack = { route = Route.Main })
                        Box(Modifier.weight(1f)) { BuildsScreen(projects, showTitle = false) { item -> route = Route.Log(item, Route.Builds) } }
                    }
                }
                if (route is Route.Main) BottomTabs(tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
                updateJob?.let { job ->
                    UpdateZipSheet(job, { updateJob = null }) { del ->
                        updateJob = null
                        scope.launch {
                            val bk = File(ctx.filesDir, "update-backups/" + job.project.name + ".zip")
                            val r = withContext(Dispatchers.IO) { runCatching { ZipUpdate.apply(job.zip, job.project.dir, bk, del) } }
                            reload()
                            r.onSuccess { res ->
                                toast("Project updated: ${res.added} added, ${res.changed} changed, ${res.deleted} deleted", "Undo") {
                                    scope.launch {
                                        withContext(Dispatchers.IO) { runCatching { ZipUpdate.undo(bk, job.project.dir) } }
                                        reload(); toast("Update undone")
                                    }
                                }
                            }.onFailure { toast("Update failed") }
                        }
                    }
                }
                BannerHost(banner, { banner = null }, Modifier.align(Alignment.TopCenter))
            }
        }

        unfinished?.let { pr ->
            if (!build.running) Sheet({ unfinished = null }) {
                Txt("An unfinished build was detected.", T.section, modifier = Modifier.padding(20.dp))
                Txt(pr.name, T.body, p.secondary, Modifier.padding(horizontal = 20.dp))
                Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Dismiss", { File(pr.dir, RUNNING).delete(); unfinished = null }, Modifier.weight(1f), solid = false)
                    Btn("View build", { File(pr.dir, RUNNING).delete(); unfinished = null; route = Route.Build(pr, false) }, Modifier.weight(1f))
                }
            }
        }
    } }
}
