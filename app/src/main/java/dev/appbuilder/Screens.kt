package dev.appbuilder

import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import androidx.activity.compose.rememberLauncherForActivityResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val TileColors = listOf(Color(0xFF8A3FFC), Color(0xFF3D4A5C), Color(0xFF0E7C86), Color(0xFF1D5FD1), Color(0xFF8B5E00), Color(0xFF1F2328))

@Composable
fun ProjectTile(name: String, size: Int = 44) {
    val c = TileColors[(name.hashCode() and 0x7fffffff) % TileColors.size]
    Box(Modifier.size(size.dp).clip(RoundedCornerShape(14.dp)).background(c.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Txt(name.first().uppercase(), T.section.copy(fontSize = (size * 0.42f).sp, fontWeight = FontWeight.Bold), if (LocalPalette.current.dark) c.copy(alpha = 1f).let { androidx.compose.ui.graphics.lerp(it, Color.White, 0.45f) } else c)
    }
}

// ---------------------------------------------------------------- Projects

@Composable
fun ProjectsScreen(projects: List<Project>, onOpen: (Project) -> Unit, onNew: () -> Unit, onImport: () -> Unit, onClone: () -> Unit = {}, onImportFolder: () -> Unit = {}, onBrowse: () -> Unit = {}, onBuild: (Project) -> Unit = onOpen, onDelete: (Project) -> Unit = {}) {
    val p = LocalPalette.current
    var menuFor by remember { mutableStateOf<Project?>(null) }
    var deleteFor by remember { mutableStateOf<Project?>(null) }
    var addOpen by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    var sortByName by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    val build by BuildManager.state.collectAsState()
    fun isBuilding(pr: Project) = build.running && build.project == pr.name
    val failed = projects.count { it.buildFailed && !isBuilding(it) }
    val buildingN = projects.count { isBuilding(it) }
    val succeeded = projects.count { it.android && it.apk.exists() && !it.buildFailed && !isBuilding(it) }
    val shown = projects.filter { pr ->
        (query.isBlank() || pr.name.contains(query, true) || pr.pkg.contains(query, true)) &&
            when (filter) {
                "Needs attention" -> pr.buildFailed && !isBuilding(pr)
                "Android" -> pr.android
                "Other" -> !pr.android
                else -> true
            }
    }.let { l -> if (sortByName) l.sortedBy { it.name.lowercase() } else l.sortedByDescending { it.modified } }
    Box(Modifier.fillMaxSize()) {
        GlassScaffold(header = {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (searching) {
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(p.surface)
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        androidx.compose.foundation.text.BasicTextField(
                            value = query, onValueChange = { query = it }, singleLine = true,
                            textStyle = T.body.copy(color = p.ink),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        if (query.isEmpty()) Txt("Search projects", T.body, p.secondary)
                    }
                    IconBtn(I.close, "Close search", { searching = false; query = "" })
                } else {
                    Column(Modifier.weight(1f)) {
                        Txt("Projects", T.title.copy(fontSize = 24.sp, lineHeight = 28.sp))
                        Txt(if (failed > 0) "${projects.size} " + tr("projects") + " · $failed " + tr("need attention") else "${projects.size} " + tr("projects on this device"), T.secondary, p.secondary)
                    }
                    IconBtn(I.search, "Search", { searching = true })
                    IconBtn(I.sliders, "Sort", { sortMenu = true })
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(tr("All") + " · ${projects.size}", filter == "All") { filter = "All" }
                FilterChip(tr("Needs attention") + " · $failed", filter == "Needs attention") { filter = "Needs attention" }
                FilterChip(tr("Android") + " · ${projects.count { it.android }}", filter == "Android") { filter = "Android" }
                FilterChip(tr("Other"), filter == "Other") { filter = "Other" }
            }
        }) { pad ->
            if (shown.isEmpty()) {
                Txt(if (projects.isEmpty()) "No projects yet. Create one or import a ZIP." else "No matching projects.", T.body, p.secondary, Modifier.padding(pad).padding(20.dp))
            } else LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 168.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // The first project whose last build failed is pointed out on top, with a way straight to the cause.
                val bad = if (filter == "All" && query.isBlank()) projects.firstOrNull { it.buildFailed && !isBuilding(it) } else null
                if (bad != null) item {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(p.error.copy(alpha = if (p.dark) 0.18f else 0.12f)).padding(16.dp)) {
                        Row(verticalAlignment = Alignment.Top) {
                            Ico(I.alert, tint = p.error, size = 22.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Txt(bad.name + " " + tr("failed to build"), T.body.copy(fontWeight = FontWeight.Bold), maxLines = 2)
                                Txt("Open it to see the cause and a one-tap fix.", T.secondary.copy(fontSize = 13.sp), p.secondary, Modifier.padding(top = 2.dp))
                            }
                        }
                        Box(Modifier.heightIn(min = 44.dp).tap({ onBuild(bad) }, "See the cause and fix").padding(top = 6.dp), contentAlignment = Alignment.CenterStart) {
                            Txt("See the cause and fix", T.button.copy(fontSize = 14.sp), p.error)
                        }
                    }
                }
                // Design B: the project being built, or the one opened last, is a big lime card.
                val featured = if (filter == "All" && query.isBlank()) (shown.firstOrNull { isBuilding(it) } ?: shown.firstOrNull()) else null
                if (featured != null) item(key = "featured") {
                    val live = isBuilding(featured)
                    val ink = Color(0xFF14171C)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.accent).tap({ onOpen(featured) }, featured.name).padding(20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Txt(if (live) "Building now" else "Last opened", T.label, ink.copy(alpha = 0.65f))
                                Txt(featured.name, T.title.copy(fontSize = 26.sp, lineHeight = 30.sp), ink, Modifier.padding(top = 2.dp), maxLines = 1)
                                Txt(featured.pkg.ifEmpty { featured.language }, T.code, ink.copy(alpha = 0.65f), Modifier.padding(top = 2.dp), maxLines = 1)
                            }
                            Box(Modifier.size(52.dp).clip(CircleShape).background(ink).tap({ onBuild(featured) }, if (live) "Open build" else "Build"), contentAlignment = Alignment.Center) {
                                Ico(if (live) I.cube else I.play, tint = p.accent, size = 24.dp)
                            }
                        }
                        if (live) {
                            Txt("${(build.progress.coerceIn(0f, 1f) * 100).toInt()}%", T.title.copy(fontSize = 56.sp, lineHeight = 60.sp), ink, Modifier.padding(top = 14.dp))
                            val stepNow = if (build.flutter || build.remote) build.step else BuildSteps.current(build.log)
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                repeat(5) { i -> Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (i <= stepNow) ink else ink.copy(alpha = 0.2f))) }
                            }
                        } else Txt(timeAgo(featured.modified), T.secondary, ink.copy(alpha = 0.7f), Modifier.padding(top = 10.dp))
                    }
                }
                items(shown.filter { it != featured }.chunked(2), key = { row -> row.first().dir.path }) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { pr ->
                            ProjectGridCell(pr, build, isBuilding(pr), Modifier.weight(1f), onOpen = { onOpen(pr) }, onAction = { onBuild(pr) }, onMore = { menuFor = pr })
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        Row(
            Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 100.dp).height(56.dp).clip(RoundedCornerShape(28.dp))
                .background(p.accent).tap({ addOpen = true }, "Add project").padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Ico(I.plus, tint = Color(0xFF14171C), size = 24.dp)
            Spacer(Modifier.width(10.dp))
            Txt("New project", T.button.copy(fontWeight = FontWeight.Bold), Color(0xFF14171C), maxLines = 1)
        }
    }
    // One door for every way to add a project, grouped by what the person wants to do.
    menuFor?.let { pr ->
        Sheet({ menuFor = null }) {
            Txt(pr.name, T.section, modifier = Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp, bottom = 8.dp), maxLines = 1)
            SheetItem("Open", icon = I.folder) { menuFor = null; onOpen(pr) }
            SheetItem(if (pr.external) StorageMsg.REMOVE else "Delete project", icon = I.trash, danger = true) { menuFor = null; deleteFor = pr }
        }
    }
    deleteFor?.let { pr ->
        DeleteProjectSheet(pr, { deleteFor = null }) { deleteFor = null; onDelete(pr) }
    }
    if (addOpen) Sheet({ addOpen = false }) {
        Label(StorageMsg.START, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp))
        SheetItem("New project", icon = I.plus) { addOpen = false; onNew() }
        SheetItem("Clone repository", icon = I.download) { addOpen = false; onClone() }
        Label(StorageMsg.OPEN_FROM_STORAGE, Modifier.padding(start = 20.dp, top = 12.dp, bottom = 4.dp))
        SheetItem(StorageMsg.BROWSE, icon = I.folder) { addOpen = false; onBrowse() }
        SheetItem(StorageMsg.OPEN_FOLDER, icon = I.folder) { addOpen = false; onImportFolder() }
        SheetItem("Import ZIP", icon = I.upload) { addOpen = false; onImport() }
    }
    if (sortMenu) Sheet({ sortMenu = false }) {
        Txt("Sort", T.section, modifier = Modifier.padding(20.dp))
        SheetItem("Recent first") { sortMenu = false; sortByName = false }
        SheetItem("Name") { sortMenu = false; sortByName = true }
    }
}

/** One project: tonal tile, name, where it lives, status tags and one 48 dp action (build for Android and Flutter, open for the rest). */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
/** A project as a square tonal tile (design B): icon, name, one status chip, and the build button. */
@Composable
private fun ProjectGridCell(pr: Project, build: BuildState, building: Boolean, modifier: Modifier, onOpen: () -> Unit, onAction: () -> Unit, onMore: () -> Unit) {
    val p = LocalPalette.current
    val buildable = pr.android || pr.flutter
    Column(modifier.heightIn(min = 168.dp).clip(RoundedCornerShape(26.dp)).background(p.card).combinedClickable(onClick = onOpen, onLongClick = onMore).padding(16.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            ProjectTile(pr.name, 44)
            Spacer(Modifier.weight(1f))
            Box(Modifier.size(32.dp).clip(CircleShape).tap(onMore, "More options for ${pr.name}"), contentAlignment = Alignment.Center) { Ico(I.more, tint = p.secondary, size = 20.dp) }
        }
        Spacer(Modifier.weight(1f))
        Txt(pr.name, T.section.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp), maxLines = 1, modifier = Modifier.padding(top = 12.dp))
        Txt(pr.language.ifBlank { pr.displayPath }, T.secondary, p.secondary, maxLines = 1)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                when {
                    building -> SoftTag("Building ${(build.progress.coerceIn(0f, 1f) * 100).toInt()}%", p.ink)
                    pr.buildFailed -> SoftTag("Failed", p.error)
                    buildable && pr.apk.exists() -> SoftTag("Succeeded", p.success)
                    buildable -> SoftTag("Never built")
                    else -> SoftTag(timeAgo(pr.modified))
                }
            }
            if (buildable && !building) Box(Modifier.size(40.dp).clip(CircleShape).background(p.accent).tap(onAction, "Build ${pr.name}"), contentAlignment = Alignment.Center) { Ico(I.play, tint = Color(0xFF14171C), size = 20.dp) }
        }
    }
}

@Composable
private fun ProjectCard(pr: Project, build: BuildState, building: Boolean, onOpen: () -> Unit, onAction: () -> Unit, onMore: () -> Unit) {
    val p = LocalPalette.current
    val dark = Color(0xFF14171C)
    val buildable = pr.android || pr.flutter
    val branch = remember(pr.dir, pr.modified) { ProjectInfo.branch(pr.dir) }
    val err = if (pr.buildFailed && !building) remember(pr.modified, pr.dir) { ProjectInfo.errorOf(pr.log) } else null
    Column(Modifier.fillMaxWidth().card().combinedClickable(onClick = onOpen, onLongClick = onMore).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProjectTile(pr.name, 48)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Txt(pr.name, T.section.copy(fontWeight = FontWeight.Bold, fontSize = 16.sp), maxLines = 1)
                Txt(listOf(pr.language, pr.pkg.ifEmpty { pr.displayPath }).filter { it.isNotBlank() }.joinToString(" · "), T.secondary, p.secondary, maxLines = 1)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    val pct = (build.progress.coerceIn(0f, 1f) * 100).toInt()
                    when {
                        building -> SoftTag("Building $pct%", p.ink)
                        pr.buildFailed -> SoftTag("Failed", p.error)
                        buildable && pr.apk.exists() -> { SoftTag("Succeeded", p.success); SoftTag(formatSize(pr.apk.length())) }
                        buildable -> SoftTag("Never built")
                        else -> {}
                    }
                    if (pr.external) SoftTag(StorageMsg.IN_PLACE)
                    if (!building) SoftTag(timeAgo(pr.modified))
                    if (building && build.startedAt > 0) SoftTag("%d:%02d".format((System.currentTimeMillis() - build.startedAt) / 60000, (System.currentTimeMillis() - build.startedAt) / 1000 % 60))
                    if (branch != null && branch.isNotBlank()) SoftTag(branch)
                }
            }
            Box(Modifier.size(40.dp).clip(CircleShape).tap(onMore, "More options for ${pr.name}"), contentAlignment = Alignment.Center) { Ico(I.more, tint = p.secondary, size = 20.dp) }
            Spacer(Modifier.width(4.dp))
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(if (buildable && !building) p.accent else p.surface).tap(if (buildable) onAction else onOpen, if (buildable) "Build ${pr.name}" else "Open ${pr.name}"),
                contentAlignment = Alignment.Center,
            ) { Ico(if (buildable && !building) I.play else I.chevron, tint = if (buildable && !building) dark else p.ink, size = 22.dp) }
        }
        if (building) {
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(p.surface)) {
                Box(Modifier.fillMaxWidth(build.progress.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(4.dp)).background(p.ink))
            }
        }
        if (err != null) {
            Spacer(Modifier.height(12.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.error.copy(alpha = if (p.dark) 0.18f else 0.10f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Txt(err.first, T.code.copy(fontSize = 12.sp), p.ink, maxLines = 1)
                Txt(err.second, T.code.copy(fontSize = 12.sp), p.secondary, maxLines = 2)
            }
        }
    }
}

// ---------------------------------------------------------------- New project

@Composable
fun NewProjectScreen(repo: ProjectRepo, onBack: () -> Unit, onCreated: (Project) -> Unit, withAccess: (() -> Unit) -> Unit = { it() }, onBrowse: () -> Unit = {}, onOpenFolder: () -> Unit = {}, onImportZip: () -> Unit = {}) {
    val p = LocalPalette.current
    val ctxNew = androidx.compose.ui.platform.LocalContext.current
    val prefsNew = remember { Prefs(ctxNew) }
    var name by remember { mutableStateOf("") }
    var pkg by remember { mutableStateOf("com.example.") }
    var lang by remember { mutableStateOf("Kotlin") }
    var ui by remember { mutableStateOf("Compose") }
    var kind by remember { mutableStateOf("android") }   // "android" or a PlainTemplate id
    var tried by remember { mutableStateOf(false) }
    val plain = PlainTemplates.all.firstOrNull { it.id == kind }
    // Python, JavaScript and the other plain templates are saved in the phone's storage by default.
    var inStorage by remember { mutableStateOf(true) }
    var parentPath by remember { mutableStateOf(prefsNew.projectFolder.ifBlank { ExternalFolders.defaultParent() }) }
    var createError by remember { mutableStateOf<String?>(null) }
    val toStorage = plain != null && ExternalFolders.canLiveInStorage(plain.id) && inStorage
    val parentPick = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching { ExternalFolders.treeToPath(android.provider.DocumentsContract.getTreeDocumentId(uri)) }.getOrNull()?.let { parentPath = it }
    }
    val nameErr = if (tried) repo.validateName(name.trim(), if (toStorage) File(parentPath) else null) else null
    val pkgErr = if (tried) repo.validatePackage(pkg) else null
    Column(Modifier.fillMaxSize()) {
        TopBar("New project", onBack = onBack)
        Divider()
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column {
                Txt("Start from a template", T.secondary, p.secondary); Spacer(Modifier.height(8.dp))
                val tiles = buildList<Triple<String, String, Boolean>> {
                    add(Triple("Android Compose", "android", kind == "android" && ui == "Compose"))
                    add(Triple("Android XML", "android", kind == "android" && ui == "XML"))
                    PlainTemplates.all.forEach { t -> add(Triple(t.label, t.id, kind == t.id)) }
                }
                tiles.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (label, id, on) ->
                            Column(
                                Modifier.weight(1f).heightIn(min = 84.dp).clip(RoundedCornerShape(16.dp)).background(if (on) p.accent.copy(alpha = 0.22f) else p.card)
                                    .tap({ kind = id; if (label == "Android Compose") { ui = "Compose"; lang = "Kotlin" } else if (label == "Android XML") { ui = "XML" } }, label).padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                            ) {
                                ProjectTile(label, 36)
                                Txt(label, T.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = androidx.compose.ui.text.style.TextAlign.Center), p.ink, Modifier.padding(top = 6.dp), maxLines = 2)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            Column {
                Txt("Or open an existing one", T.secondary, p.secondary); Spacer(Modifier.height(6.dp))
                Column(Modifier.fillMaxWidth().card()) {
                    listOf(Triple(StorageMsg.BROWSE, I.folder, onBrowse), Triple(StorageMsg.OPEN_FOLDER, I.folder, onOpenFolder), Triple("Import ZIP", I.upload, onImportZip)).forEachIndexed { i, (label, icon, go) ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap(go, label).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ico(icon, tint = p.secondary, size = 22.dp); Spacer(Modifier.width(12.dp)); Txt(label, T.body, modifier = Modifier.weight(1f))
                            Ico(I.chevron, tint = p.secondary, size = 16.dp)
                        }
                        if (i < 2) Divider(Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
            Field("Project name", name, { name = it }, error = nameErr)
            if (plain == null) {
                Field("Package name", pkg, { pkg = it.lowercase() }, mono = true, error = pkgErr, keyboard = KeyboardType.Uri)
                Column { Txt("Language", T.secondary, p.secondary); Spacer(Modifier.height(6.dp))
                    Segmented(listOf("Kotlin", "Java"), lang, { lang = it; if (it == "Java") ui = "XML" }) }
                Column { Txt("UI", T.secondary, p.secondary); Spacer(Modifier.height(6.dp))
                    Segmented(listOf("Compose", "XML"), ui, { ui = it }, enabled = if (lang == "Java") listOf("XML") else listOf("Compose", "XML"))
                    if (lang == "Java") { Spacer(Modifier.height(6.dp)); Txt("Jetpack Compose requires Kotlin.", T.secondary, p.secondary) } }
                Column { Row2("Min SDK", "26"); Row2("Target / Compile SDK", "36"); Row2("Location", "/Projects", mono = true) }
            } else {
                if (ExternalFolders.canLiveInStorage(plain.id)) Column {
                    Txt(StorageMsg.SAVE_IN, T.secondary, p.secondary); Spacer(Modifier.height(6.dp))
                    Segmented(listOf(StorageMsg.IN_STORAGE, StorageMsg.IN_APP), if (inStorage) StorageMsg.IN_STORAGE else StorageMsg.IN_APP, { inStorage = it == StorageMsg.IN_STORAGE })
                    if (inStorage) {
                        Spacer(Modifier.height(10.dp))
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.card).tap({ parentPick.launch(null) }, StorageMsg.CHANGE_FOLDER).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ico(I.folder, size = 20.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Txt(parentPath + "/" + name.trim().ifEmpty { "…" }, T.code, maxLines = 2)
                                Txt(StorageMsg.CHANGE_FOLDER, T.secondary.copy(fontSize = 12.sp), p.secondary)
                            }
                            Ico(I.chevron, tint = p.secondary, size = 16.dp)
                        }
                    }
                }
                Column {
                    Row2("Language", plain.language); Row2("Main file", plain.main, mono = true)
                    Row2("Run", plain.run.ifEmpty { "Open in a browser" }, mono = plain.run.isNotEmpty())
                    if (!toStorage) Row2("Location", "/Projects", mono = true)
                }
                createError?.let { Txt(it, T.body, p.error) }
                Txt(
                    when (plain.id) {
                        "flutter" -> "Flutter builds the APK in a Linux environment on this phone (root needed). Set up Linux and a Flutter SDK in Toolchain first."
                        "dart" -> "Dart runs in a Linux environment on this phone (root needed). Set up Linux and a Dart SDK in Toolchain first."
                        else -> "Not an Android project: you edit the files and run them in the terminal. APK builds are only for Android projects."
                    }, T.secondary, p.secondary,
                )
            }
        }
        Box(Modifier.padding(16.dp)) {
            Btn("Create project", {
                tried = true
                if (repo.validateName(name.trim(), if (toStorage) File(parentPath) else null) != null) return@Btn
                if (plain != null && toStorage) {
                    withAccess {
                        val r = runCatching { File(parentPath).mkdirs(); repo.createPlain(name.trim(), plain, File(parentPath)) }
                        r.onSuccess { onCreated(it) }.onFailure { createError = StorageMsg.CANT_CREATE }
                    }
                }
                else if (plain != null) onCreated(repo.createPlain(name.trim(), plain))
                else if (repo.validatePackage(pkg) == null) onCreated(repo.create(name.trim(), pkg, lang, ui))
            }, Modifier.fillMaxWidth())
        }
    }
}

// ---------------------------------------------------------------- Import

@Composable
fun ImportScreen(a: Analysis, repo: ProjectRepo, env: BuildEnvironment, onBack: () -> Unit, onChoose: () -> Unit, onImported: (Project) -> Unit) {
    val p = LocalPalette.current
    val ctx = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopBar("Import project", onBack = onBack)
        when (a) {
            is Valid -> {
                var name by remember { mutableStateOf(a.suggestedName) }
                val err = repo.validateName(name.trim())
                // A Compile SDK newer than anything this device can get would stop the build later; say so now.
                val newest by produceState<Int?>(null) { value = withContext(Dispatchers.IO) { runCatching { Preflight.maxKnownPlatform(env) }.getOrNull() } }
                val wantedApi = a.compileSdk.toIntOrNull()
                val tooNew = wantedApi != null && newest != null && wantedApi > newest!!
                var lower by remember { mutableStateOf(true) }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Column(Modifier.padding(20.dp)) {
                        Txt("Android project detected", T.title.copy(fontSize = 26.sp))
                        Spacer(Modifier.height(6.dp))
                        Txt("${a.fileName} · ${formatSize(a.size)}", T.code, p.secondary)
                    }
                    Divider()
                    Row2("Build", "Gradle"); Row2("Language", a.language); Row2("UI", a.ui); Row2("Compile SDK", a.compileSdk)
                    if (tooNew) Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Txt("Compile SDK $wantedApi is not available in this app's SDK list (newest: API $newest). The build would stop.", T.body, p.secondary)
                        Btn(if (lower) "Lower Compile SDK to $newest on import" else "Keep Compile SDK $wantedApi", { lower = !lower }, Modifier.fillMaxWidth(), solid = false)
                    }
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Field("Name", name, { name = it }, error = err)
                        Field("Location", "/Projects/${name.trim()}", {}, mono = true, readOnly = true)
                    }
                }
                Box(Modifier.padding(16.dp)) {
                    Btn("Import project", {
                        if (err == null) {
                            val proj = repo.importZip(a, name)
                            Toolchain.ensureWrapperProps(proj.dir, LearnedStore.map())?.let { v ->
                                Toast.makeText(ctx, tr("Created gradle-wrapper.properties for Gradle $v"), Toast.LENGTH_LONG).show()
                            }
                            if (tooNew && lower) runCatching { GradleEdit.write(proj.dir, mapOf("compileSdk" to newest.toString())) }
                            onImported(proj)
                        }
                    }, Modifier.fillMaxWidth(), enabled = err == null, icon = I.download)
                }
            }
            is Plain -> {
                var name by remember { mutableStateOf(a.suggestedName) }
                val err = repo.validateName(name.trim())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    Column(Modifier.padding(20.dp)) {
                        Txt("Project detected", T.title.copy(fontSize = 26.sp))
                        Spacer(Modifier.height(6.dp))
                        Txt("${a.fileName} · ${formatSize(a.size)}", T.code, p.secondary)
                    }
                    Divider()
                    Row2("Type", when (a.language) { "Flutter" -> "Flutter project"; "Dart" -> "Dart project"; else -> "Not an Android project" }); Row2("Language", a.language); Row2("Main file", a.main, mono = true)
                    if (a.run.isNotEmpty()) Row2("Run", a.run, mono = true)
                    Txt(
                        when (a.language) {
                            "Flutter" -> "Flutter builds the APK in a Linux environment on this phone (root needed). Set up Linux and a Flutter SDK in Toolchain."
                            "Dart" -> "Dart runs in a Linux environment on this phone (root needed). Set up Linux and a Dart SDK in Toolchain."
                            else -> "You can edit the files, use Git and run it in the terminal. APK builds are only for Android Gradle projects."
                        }, T.body, p.secondary, Modifier.padding(20.dp),
                    )
                    Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Field("Name", name, { name = it }, error = err)
                        Field("Location", "/Projects/${name.trim()}", {}, mono = true, readOnly = true)
                    }
                    Spacer(Modifier.height(16.dp))
                }
                Box(Modifier.padding(16.dp)) {
                    Btn("Import project", { if (err == null) onImported(repo.importPlain(a, name)) }, Modifier.fillMaxWidth(), enabled = err == null, icon = I.download)
                }
            }
            is Invalid -> {
                Column(Modifier.weight(1f)) {
                    Column(Modifier.padding(20.dp)) {
                        Txt("Project cannot be imported", T.title.copy(fontSize = 26.sp))
                        Spacer(Modifier.height(6.dp))
                        Txt("${a.fileName} · ${formatSize(a.size)}", T.code, p.secondary)
                    }
                    Divider()
                    a.reason?.let { Txt(it, T.body, p.error, Modifier.padding(20.dp)) }
                    if (a.missing.isNotEmpty()) Txt("Missing", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 14.dp))
                    a.missing.forEach { m ->
                        Txt(m, T.code.copy(fontSize = 14.sp), modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
                        Divider(Modifier.padding(horizontal = 20.dp))
                    }
                    Txt("Choose a ZIP or folder that contains files. Some folders (for example the Download root or Android/data) cannot be opened by apps: pick a folder inside them.", T.body, p.secondary, Modifier.padding(20.dp))
                }
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Choose another ZIP", onChoose, Modifier.fillMaxWidth())
                    Btn("Cancel", onBack, Modifier.fillMaxWidth(), solid = false)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Builds / SDK / Settings tabs

@Composable
fun SettingsScreen(
    prefs: Prefs, env: BuildEnvironment, theme: String, onTheme: (String) -> Unit, fontSize: Int, onFont: (Int) -> Unit,
    language: String, onLanguage: (String) -> Unit, onAbout: () -> Unit, onGitHub: () -> Unit = {}, onTerminal: () -> Unit = {}, onBuilds: () -> Unit = {},
    glass: Boolean = true, onGlass: (Boolean) -> Unit = {}, onEnv: () -> Unit = {},
    exts: Set<String> = emptySet(), onExts: (Set<String>) -> Unit = {},
) {
    val p = LocalPalette.current
    var signingOpen by remember { mutableStateOf(false) }
    var extsOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var folder by remember { mutableStateOf(prefs.projectFolder.ifBlank { ExternalFolders.defaultParent() }) }
    val folderPick = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) runCatching { ExternalFolders.treeToPath(android.provider.DocumentsContract.getTreeDocumentId(uri)) }.getOrNull()?.let { folder = it; prefs.projectFolder = it }
    }
    val keyAlias = remember(signingOpen) { prefs.signing()?.alias }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // A group shows when the search is empty or one of its words matches (in English or in the shown language).
    fun hit(vararg words: String) = query.isBlank() || words.any { it.contains(query, true) || tr(it).contains(query, true) }
    val allFiles = if (android.os.Build.VERSION.SDK_INT >= 30) android.os.Environment.isExternalStorageManager()
        else ctx.checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE) == android.content.pm.PackageManager.PERMISSION_GRANTED
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    GlassScaffold(header = {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp)) {
            Txt("Settings", T.title.copy(fontSize = 24.sp, lineHeight = 28.sp))
            Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(p.surface).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico(I.search, tint = p.secondary, size = 20.dp)
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = T.body.copy(color = p.ink), cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent), modifier = Modifier.fillMaxWidth(),
                    )
                    if (query.isEmpty()) Txt("Search settings", T.body, p.secondary)
                }
            }
        }
    }) { pad ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = pad.calculateTopPadding()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hit("Appearance", "Theme", "Light", "Dark", "Language", "Glass effect")) SettingGroup("Appearance") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { Txt("Theme", T.secondary, p.secondary); Spacer(Modifier.height(6.dp)); Segmented(listOf("Light", "Dark", "System"), theme, onTheme) }
                Divider(Modifier.padding(horizontal = 16.dp))
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) { Txt("Language", T.secondary, p.secondary); Spacer(Modifier.height(6.dp)); Segmented(listOf("System", "English", "Indonesia"), language, onLanguage) }
                Divider(Modifier.padding(horizontal = 16.dp))
                ToggleRow(StorageMsg.GLASS, glass, StorageMsg.GLASS_HINT, onGlass)
            }
            if (hit("Editor", "Editor font size", "Auto save", "Extensions", "Themes")) SettingGroup(StorageMsg.SECTION_EDITOR) {
                Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt("Editor font size", T.body.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1f))
                    IconBtn(I.minus, "Smaller", { onFont(fontSize - 1) })
                    Txt("$fontSize", T.body.copy(fontWeight = FontWeight.Bold), modifier = Modifier.widthIn(min = 32.dp), maxLines = 1)
                    IconBtn(I.plus, "Larger", { onFont(fontSize + 1) })
                }
                Divider(Modifier.padding(horizontal = 16.dp))
                var auto by remember { mutableStateOf(prefs.autosave) }
                ToggleRow("Auto save", auto, "Saves while you type. When off, use the Save button.") { auto = it; prefs.autosave = it }
                Divider(Modifier.padding(horizontal = 16.dp))
                SettingLink("Extensions and editor themes", "${exts.size} " + tr("installed")) { extsOpen = true }
            }
            if (hit("Accounts and build", "Build environment", "Builds", "GitHub", "Terminal", "Signing key")) SettingGroup(StorageMsg.SECTION_TOOLS) {
                SettingLink("Build environment", "JDK, Gradle, SDK, backup", true, onEnv)
                Divider(Modifier.padding(horizontal = 16.dp))
                SettingLink("GitHub", if (GitHubSession(ctx).signedIn) "Signed in" else "Sign in to GitHub", true, onGitHub)
                Divider(Modifier.padding(horizontal = 16.dp))
                SettingLink("Signing key", keyAlias ?: "Not set") { signingOpen = true }
                Divider(Modifier.padding(horizontal = 16.dp))
                SettingLink("Builds", "Build history", true, onBuilds)
                Divider(Modifier.padding(horizontal = 16.dp))
                SettingLink("Terminal", "Prompt, theme, cursor", true, onTerminal)
            }
            if (hit("Storage", "Default project folder", "All files access")) SettingGroup("Storage") {
                SettingLink("Default project folder", folder) { folderPick.launch(null) }
                Divider(Modifier.padding(horizontal = 16.dp))
                SettingLink("All files access", if (allFiles) "Allowed" else "Not allowed") {
                    runCatching {
                        val i = if (android.os.Build.VERSION.SDK_INT >= 30) android.content.Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, android.net.Uri.parse("package:${ctx.packageName}"))
                        else android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
                        ctx.startActivity(i)
                    }
                }
            }
            if (hit("About", "App Builder", "Version")) SettingGroup("About") { SettingLink("App Builder", if (version.isEmpty()) null else tr("Version") + " $version", true, onAbout) }
            if (query.isNotBlank() && !hit("Appearance", "Theme", "Language", "Glass effect", "Editor", "Editor font size", "Auto save", "Extensions", "Accounts and build", "Build environment", "Builds", "GitHub", "Terminal", "Signing key", "Storage", "Default project folder", "All files access", "About", "App Builder", "Version"))
                Txt("No matching settings.", T.body, p.secondary, Modifier.padding(8.dp))
            Spacer(Modifier.height(112.dp))
        }
    }
    if (signingOpen) SigningManager(env, prefs) { signingOpen = false }
    if (extsOpen) Sheet({ extsOpen = false }, tall = true) { ExtensionsPanel(exts, { onExts(Extensions.toggle(exts, it)) }, Modifier.fillMaxWidth().weight(1f)) }
}

@Composable
private fun SettingGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Label(title, Modifier.padding(start = 4.dp, top = 12.dp))
    Column(Modifier.fillMaxWidth().card().padding(vertical = 4.dp), content = content)
}

@Composable
private fun SettingLink(title: String, value: String?, chevron: Boolean = true, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(onClick, title).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(title, T.body.copy(fontWeight = FontWeight.Medium))
            if (value != null) Txt(value, T.secondary, p.secondary, maxLines = 1)
        }
        if (chevron) Ico(I.chevron, tint = p.secondary, size = 18.dp)
    }
}

/** Floating navigation: a glass pill, 68 dp, three labeled tabs; the active one is a dark pill. */
@Composable
fun BottomTabs(selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val items = listOf("Projects" to I.folder, "Build" to I.cube, "Settings" to I.sliders)
    // Floating dock (design B): solid tonal pill, the selected tab is lime and shows its label.
    val onAccent = Color(0xFF14171C)
    Row(modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 16.dp).fillMaxWidth().height(64.dp).clip(RoundedCornerShape(32.dp)).background(p.surface).padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        items.forEachIndexed { i, (label, icon) ->
            val on = i == selected
            Row(
                Modifier.weight(if (on) 2f else 1f).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(if (on) p.accent else Color.Transparent).tap({ onSelect(i) }, label),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Ico(icon, tint = if (on) onAccent else p.secondary)
                if (on) { Spacer(Modifier.width(8.dp)); Txt(label, T.button.copy(fontSize = 14.sp), onAccent, maxLines = 1) }
            }
        }
    }
}

/** Asks before a project goes: a copy kept inside App Builder is erased, a folder opened in place is only taken off the list. */
@Composable
fun DeleteProjectSheet(pr: Project, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Sheet(onCancel) {
        Txt(if (pr.external) StorageMsg.REMOVE_TITLE else pr.name + " " + tr("will be deleted"), T.section, modifier = Modifier.padding(20.dp))
        Txt(if (pr.external) StorageMsg.REMOVE_BODY else "All project files will be removed from this device.", T.body, LocalPalette.current.secondary, Modifier.padding(horizontal = 20.dp))
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", onCancel, Modifier.weight(1f), solid = false)
            Btn(if (pr.external) StorageMsg.REMOVE else "Delete", onConfirm, Modifier.weight(1f), danger = true)
        }
    }
}
