package dev.appbuilder

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.text.font.FontWeight

private val TEXT_EXT = setOf("kt", "java", "xml", "gradle", "kts", "properties", "json", "toml", "md", "txt", "pro", "gitignore",
    "yaml", "yml", "cfg", "ini", "conf", "env", "csv", "sql", "sh", "bash", "zsh", "bat", "cmd", "html", "htm", "css", "scss", "less", "svg",
    "js", "mjs", "cjs", "jsx", "ts", "tsx", "vue", "svelte", "py", "pyw", "pyi", "rb", "php", "go", "rs", "swift", "dart", "lua", "c", "h", "cc", "cpp", "cxx", "hpp", "cs",
    "scala", "groovy", "proto", "gitattributes", "editorconfig", "mk", "lock", "log", "mdx", "markdown", "xaml", "plist", "iml")

/** Plain-text files with no useful extension (README, LICENSE, Dockerfile, Makefile, dot files). */
private fun editableName(n: String) = n.lowercase() in setOf("readme", "license", "dockerfile", "makefile", "gradlew", "procfile", "gemfile", "rakefile") || (n.startsWith(".") && '.' !in n.drop(1))

private class Node(val file: File, val depth: Int)

private fun flatten(dir: File, depth: Int, expanded: List<String>, out: MutableList<Node>) {
    dir.listFiles()
        ?.filter { !it.name.startsWith(".appbuilder") && it.name != ".git" && !it.name.endsWith(".tmp") }
        ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
        ?.forEach { f ->
            out += Node(f, depth)
            if (f.isDirectory && f.path in expanded) flatten(f, depth + 1, expanded, out)
        }
}

private sealed interface Prompt {
    class NewFile(val dir: File) : Prompt
    class NewFolder(val dir: File) : Prompt
    class Rename(val file: File) : Prompt
    class SaveAs(val file: File) : Prompt
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectScreen(
    project: Project, repo: ProjectRepo, fontSize: Int, wrap: Boolean, onWrap: () -> Unit, onFontSize: (Int) -> Unit,
    openAt: Pair<String, Int>?, onBack: () -> Unit, onRun: () -> Unit, onExport: () -> Unit, onDeleted: () -> Unit,
    onConfig: () -> Unit, onDeps: () -> Unit, onGit: () -> Unit = {}, onPreview: () -> Unit = {}, onTerminal: () -> Unit = {},
    exts: Set<String> = emptySet(), onExts: (Set<String>) -> Unit = {},
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val open = remember { mutableStateListOf<OpenFile>() }
    var active by remember { mutableIntStateOf(-1) }
    var showTree by remember { mutableStateOf(true) }
    var drawer by remember { mutableStateOf(false) }   // the file tree as a side panel over the open file
    var menu by remember { mutableStateOf(false) }
    var nodeMenu by remember { mutableStateOf<File?>(null) }
    var prompt by remember { mutableStateOf<Prompt?>(null) }
    var confirm by remember { mutableStateOf<File?>(null) }
    var confirmProject by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }
    var listOpen by remember { mutableStateOf(false) }
    var syncOpen by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf(Panel.EXPLORER) }
    var paletteOpen by remember { mutableStateOf(false) }
    var browseExt by remember { mutableStateOf(false) }
    val recent = remember { mutableStateListOf<File>() }
    val prefs = remember { Prefs(ctx) }
    var autosave by remember { mutableStateOf(prefs.autosave) }
    val autosaveNow by rememberUpdatedState(autosave)
    var unsaved by remember { mutableStateOf<(() -> Unit)?>(null) }   // an action waiting for the answer "save or not"
    var closing by remember { mutableStateOf<Int?>(null) }              // a tab waiting for the same answer
    val build by BuildManager.state.collectAsState()
    val expanded = remember { mutableStateListOf(File(project.dir, "app").path) }
    val newDir = when {
        project.android -> project.dir.resolve("app/src/main")
        (project.flutter || project.dart) && project.dir.resolve("lib").isDirectory -> project.dir.resolve("lib")
        else -> project.dir
    }

    /** Writes a file the way a save does: the installed save-time extensions (trim, final newline) run first. */
    fun saveFile(o: OpenFile) {
        val v = o.value
        val line = TextTools.lineOfOffset(v.text, v.selection.start)
        val t = TextTools.onSave(v.text, exts, line)
        if (t != v.text) {
            // Keep the caret where it was: count only what was removed before it.
            fun at(i: Int) = if ("tool.trim" in exts) TextTools.trimTrailing(v.text.substring(0, i), line).length else i
            o.replaceWith(t, at(v.selection.start), at(v.selection.end))
        }
        saveAtomic(o.file, o.value.text); o.saved = o.value.text
    }
    fun saveAll() {
        open.filter { it.dirty }.forEach { o -> saveFile(o); repo.touch(project) }
    }
    DisposableEffect(Unit) { onDispose { if (autosaveNow) saveAll() } }
    fun softSave() { if (autosave) saveAll() }
    /** Runs [then] after the changes are saved. With auto save off and unsaved changes, asks first. */
    fun guard(then: () -> Unit) { if (autosave || open.none { it.dirty }) { saveAll(); then() } else unsaved = then }
    fun saveNow(o: OpenFile) { saveFile(o); repo.touch(project); Toast.makeText(ctx, tr("Saved"), Toast.LENGTH_SHORT).show() }

    fun openFile(f: File) {
        val i = open.indexOfFirst { it.file == f }
        if (i >= 0) { active = i; showTree = false; drawer = false; return }
        if (f.length() > 1_000_000 || (f.extension.lowercase() !in TEXT_EXT && !editableName(f.name))) {
            Toast.makeText(ctx, "This file type cannot be edited", Toast.LENGTH_SHORT).show(); return
        }
        open += OpenFile(f, f.readText()); active = open.lastIndex; showTree = false; drawer = false; recent.remove(f)
    }
    fun doClose(i: Int, save: Boolean) {
        val o = open[i]
        if (save && o.dirty) saveFile(o)
        recent.remove(o.file); recent.add(0, o.file); while (recent.size > 8) recent.removeAt(recent.lastIndex)
        open.removeAt(i)
        active = if (open.isEmpty()) -1 else minOf(i, open.lastIndex)
        if (open.isEmpty()) showTree = true
    }
    fun closeAt(i: Int) { if (open[i].dirty && !autosave) closing = i else doClose(i, true) }

    var goTo by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(openAt) {
        openAt?.let { (path, line) ->
            val f = File(project.dir, path)
            if (f.exists()) { openFile(f); open.firstOrNull { it.file == f }?.goTo(line); goTo = line }
        }
    }

    // Autosave: debounce 700 ms after the last edit, written atomically off the main thread.
    val cur = open.getOrNull(active)
    LaunchedEffect(cur, cur?.value?.text, autosave) {
        val o = cur ?: return@LaunchedEffect
        if (!autosave || !o.dirty) return@LaunchedEffect
        delay(700)
        if ("tool.trim" in exts || "tool.finalnl" in exts) { saveFile(o); repo.touch(project); return@LaunchedEffect }
        val t = o.value.text
        withContext(Dispatchers.IO) { saveAtomic(o.file, t); repo.touch(project) }
        o.saved = t
    }

    // Change bar: compare with the last commit (only in a Git project), recomputed 500 ms after typing stops.
    val gitMarks by produceState<Map<Int, Char>>(emptyMap(), cur?.file, cur?.value?.text) {
        val o = cur ?: run { value = emptyMap(); return@produceState }
        delay(500)
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (!GitRepo.isRepo(project.dir)) emptyMap<Int, Char>()
                else LineDiff.markers(GitRepo.open(project.dir).readFileAtHead(o.file.relativeTo(project.dir).path.replace('\\', '/')), o.value.text)
            }.getOrDefault(emptyMap())
        }
    }
    val errorLines = remember(build.errors, cur?.file) {
        val rel = cur?.file?.relativeTo(project.dir)?.path?.replace('\\', '/')
        if (rel == null) emptySet<Int>() else build.errors.filter { it.file == rel || it.file.endsWith("/$rel") || rel.endsWith("/" + it.file) }.map { it.line }.toSet()
    }

    // Close the keyboard and the caret handle when a panel opens over the editor, so the handle does not float above it.
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    LaunchedEffect(drawer, paletteOpen, menu, listOpen) { if (drawer || paletteOpen || menu || listOpen) focus.clearFocus() }
    BackHandlerCompat(enabled = drawer) { drawer = false }
    BackHandlerCompat(enabled = !drawer && !showTree && open.isNotEmpty()) { showTree = true }
    // With auto save off, leaving with unsaved changes asks first (registered last, so it wins over the handlers above).
    BackHandlerCompat(enabled = !autosave && !drawer && open.any { it.dirty }) { guard { onBack() } }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        TopBar(
            project.name,
            if (showTree || cur == null) project.displayPath else cur.file.relativeTo(project.dir).path,
            onBack = { guard { onBack() } },
            flat = true,
        ) {
            IconBtn(I.save, "Save", { cur?.let { saveNow(it) } }, plain = true, enabled = cur != null, tint = if (cur?.dirty == true) LocalPalette.current.accent else null)
            IconBtn(I.folder, "Files", { softSave(); if (cur != null && !showTree) drawer = !drawer else showTree = !showTree }, plain = true)
            IconBtn(I.play, if (project.android || project.flutter) "Build and run" else "Run", { guard { onRun() } }, solid = true)
            IconBtn(I.more, "More", { menu = true }, plain = true)
        }
        if (open.isNotEmpty()) FileTabs(open, if (showTree) -1 else active, { active = it; showTree = false }, ::closeAt, { listOpen = true }) else Divider()

        if (showTree || cur == null) {
            val nodes = mutableListOf<Node>().also { refresh; flatten(project.dir, 0, expanded.toList(), it) }
            FileTree(nodes, cur?.file?.path, Modifier.weight(1f), onClick = { n ->
                if (n.file.isDirectory) { if (n.file.path in expanded) expanded.remove(n.file.path) else expanded.add(n.file.path) } else openFile(n.file)
            }, onLong = { nodeMenu = it.file })
        } else {
            CodeEditor(cur, fontSize, wrap, onSave = { saveAll() }, onFontSize = onFontSize, onWrap = onWrap, modifier = Modifier.weight(1f), goToLine = goTo, marks = gitMarks, errorLines = errorLines, exts = exts)
            EditorDock(listOf(
                Triple("Files", I.folder) { panel = Panel.EXPLORER; browseExt = false; softSave(); drawer = true },
                Triple("Search", I.search) { panel = Panel.SEARCH; browseExt = false; drawer = true },
                Triple("Terminal", I.terminal) { guard { onTerminal() } },
                Triple("Git", I.branch) { guard { onGit() } },
                Triple("Extensions", I.puzzle) { panel = Panel.EXTENSIONS; browseExt = false; drawer = true },
            ))
        }
    }
    if (drawer) {
        val p = LocalPalette.current
        val nodes = mutableListOf<Node>().also { refresh; flatten(project.dir, 0, expanded.toList(), it) }
        Box(Modifier.fillMaxSize().background(Color(0x99000000)).tap({ drawer = false }, "Close files"))
        // The side bar: an activity rail (Explorer, Search, Extensions) and the panel it selects.
        Row(
            Modifier.fillMaxHeight().fillMaxWidth(0.92f).clip(androidx.compose.foundation.shape.RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
                .background(p.card).tap({}),
        ) {
            ActivityRail(panel, { panel = it; browseExt = false }, Modifier.statusBarsPadding().navigationBarsPadding())
            Column(Modifier.weight(1f).fillMaxHeight().statusBarsPadding().navigationBarsPadding()) {
                when (panel) {
                    Panel.EXPLORER -> {
                        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Txt("Files", T.section.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), maxLines = 1)
                                Txt(project.name, T.secondary, p.secondary, maxLines = 1)
                            }
                            IconBtn(I.folder, StorageMsg.NEW_FOLDER, { drawer = false; prompt = Prompt.NewFolder(newDir) }, plain = true)
                            IconBtn(I.plus, "New file", { drawer = false; prompt = Prompt.NewFile(newDir) }, plain = true)
                            IconBtn(I.close, "Close files", { drawer = false }, plain = true)
                        }
                        Spacer(Modifier.height(4.dp))
                        FileTree(nodes, cur?.file?.path, Modifier.weight(1f), onClick = { n ->
                            if (n.file.isDirectory) { if (n.file.path in expanded) expanded.remove(n.file.path) else expanded.add(n.file.path) } else openFile(n.file)
                        }, onLong = { nodeMenu = it.file })
                    }
                    Panel.SEARCH -> SearchPanel(project.dir, { f, line ->
                        openFile(f); open.firstOrNull { it.file == f }?.goTo(line); goTo = line; drawer = false
                    }, Modifier.weight(1f))
                    Panel.EXTENSIONS -> ExtensionsPanel(exts, { onExts(Extensions.toggle(exts, it)) }, Modifier.weight(1f), startOnBrowse = browseExt)
                }
            }
        }
    }
    }

    if (paletteOpen) {
        val o = cur
        val msg = { m: String -> Toast.makeText(ctx, tr(m), Toast.LENGTH_SHORT).show() }
        val cmds = buildList {
            fun cmd(title: String, group: String, run: () -> Unit) { add(Command(title, group, run)) }
            val g = ExtMsg.TITLE
            cmd("Save all", "Editor") { saveAll(); msg(ExtMsg.DONE) }
            if (o != null) { cmd("Save", "Editor") { saveNow(o) }; cmd("Save as…", "Editor") { prompt = Prompt.SaveAs(o.file) } }
            cmd(if (autosave) "Auto save: on" else "Auto save: off", "Editor") { autosave = !autosave; prefs.autosave = autosave }
            cmd("Word wrap", "Editor") { onWrap() }
            cmd("New file", "Editor") { prompt = Prompt.NewFile(newDir) }
            cmd("Go to file", "Editor") { listOpen = true }
            cmd("Search in files", "Editor") { panel = Panel.SEARCH; drawer = true }
            cmd("Extensions: Browse", g) { panel = Panel.EXTENSIONS; browseExt = true; drawer = true }
            if (o != null) {
                val v = o.value
                fun put(r: EditState?) { if (r != null) o.replaceWith(r.text, r.selStart, r.selEnd) }
                cmd("Undo", "Editor") { o.doUndo() }
                cmd("Redo", "Editor") { o.doRedo() }
                cmd("Indent", "Editor") { o.indent(false) }
                cmd("Outdent", "Editor") { o.indent(true) }
                val prefix = Syntax.lineComment(o.lang)
                cmd("Toggle line comment", "Editor") {
                    if (prefix == null) msg(ExtMsg.NO_COMMENT) else put(TextTools.toggleComment(v.text, v.selection.start, v.selection.end, prefix))
                }
                if ("tool.text" in exts) {
                    cmd("Sort lines", "Text Tools") { put(TextTools.sortLines(v.text, v.selection.start, v.selection.end)) }
                    cmd("Remove duplicate lines", "Text Tools") { put(TextTools.dedupeLines(v.text, v.selection.start, v.selection.end)) }
                    cmd("Uppercase selection", "Text Tools") { TextTools.changeCase(v.text, v.selection.start, v.selection.end, true)?.let { put(it) } ?: msg(ExtMsg.NEEDS_SELECTION) }
                    cmd("Lowercase selection", "Text Tools") { TextTools.changeCase(v.text, v.selection.start, v.selection.end, false)?.let { put(it) } ?: msg(ExtMsg.NEEDS_SELECTION) }
                    cmd("Duplicate line", "Text Tools") { put(TextTools.duplicateLine(v.text, v.selection.start)) }
                }
                if ("tool.json" in exts) {
                    cmd("Format JSON", "JSON Tools") { TextTools.json(v.text, true)?.let { o.replaceWith(it, 0) } ?: msg(ExtMsg.BAD_JSON) }
                    cmd("Minify JSON", "JSON Tools") { TextTools.json(v.text, false)?.let { o.replaceWith(it, 0) } ?: msg(ExtMsg.BAD_JSON) }
                }
                for (sn in Extensions.snippetsFor(exts, o.lang)) cmd(sn.title, ExtMsg.SNIPPET) { put(TextTools.insert(v.text, v.selection.start, v.selection.end, sn.body)) }
            }
        }
        CommandPalette(cmds) { paletteOpen = false }
    }

    if (menu) Sheet({ menu = false }) {
        SheetItem(ExtMsg.PALETTE, icon = I.palette) { menu = false; paletteOpen = true }
        SheetItem(ExtMsg.TITLE, icon = I.puzzle) { menu = false; panel = Panel.EXTENSIONS; drawer = true }
        if (cur != null) {
            SheetItem("Save", icon = I.save) { menu = false; saveNow(cur) }
            SheetItem("Save as…", icon = I.save) { menu = false; prompt = Prompt.SaveAs(cur.file) }
        }
        SheetItem(if (autosave) "Auto save: on" else "Auto save: off", icon = I.check) {
            menu = false; autosave = !autosave; prefs.autosave = autosave
            Toast.makeText(ctx, tr(if (autosave) "Auto save is on" else "Auto save is off. Use Save to keep your changes."), Toast.LENGTH_SHORT).show()
        }
        SheetItem("New file", icon = I.plus) { menu = false; prompt = Prompt.NewFile(newDir) }
        SheetItem(StorageMsg.NEW_FOLDER, icon = I.folder) { menu = false; prompt = Prompt.NewFolder(newDir) }
        SheetItem(if (wrap) "Word wrap: on" else "Word wrap: off", icon = I.goTo) { menu = false; onWrap() }
        if (project.android) {
            SheetItem("Configuration") { menu = false; guard { onConfig() } }
            SheetItem("Dependencies") { menu = false; guard { onDeps() } }
            SheetItem("Preview") { menu = false; guard { onPreview() } }
        }
        SheetItem("Git") { menu = false; guard { onGit() } }
        if (!project.external) SheetItem("Folder sync", icon = I.folder) { menu = false; guard { syncOpen = true } }
        SheetItem("Terminal") { menu = false; guard { onTerminal() } }
        SheetItem("Export ZIP") { menu = false; guard { onExport() } }
        SheetItem("Delete project", danger = true) { menu = false; confirmProject = true }
    }
    if (syncOpen) ProjectSyncSheet(project, { syncOpen = false }) {
        // Files changed on disk: close the open ones (they are already saved) and read the tree again.
        open.clear(); active = -1; showTree = true; refresh++
    }
    if (listOpen) OpenFilesSheet(
        project, open, active, recent,
        onSelect = { active = it; showTree = false; listOpen = false },
        onClose = { closeAt(it); if (open.isEmpty()) listOpen = false },
        onReopen = { f -> openFile(f); listOpen = false },
        onSaveAll = { saveAll() },
        onCloseAll = { guard { while (open.isNotEmpty()) doClose(open.lastIndex, false) }; listOpen = false },
        onTree = { listOpen = false; showTree = true },
        onNew = { listOpen = false; prompt = Prompt.NewFile(newDir) },
        onDismiss = { listOpen = false },
    )
    nodeMenu?.let { f ->
        Sheet({ nodeMenu = null }) {
            if (f.isDirectory) SheetItem("New file here") { nodeMenu = null; prompt = Prompt.NewFile(f) }
            if (f.isDirectory) SheetItem(StorageMsg.NEW_FOLDER_HERE) { nodeMenu = null; prompt = Prompt.NewFolder(f) }
            SheetItem("Rename") { nodeMenu = null; prompt = Prompt.Rename(f) }
            SheetItem("Delete", danger = true) { nodeMenu = null; confirm = f }
        }
    }
    unsaved?.let { then ->
        UnsavedSheet(
            "Some files have unsaved changes.", "Don't save",
            onSave = { unsaved = null; saveAll(); then() }, onDiscard = { unsaved = null; then() }, onCancel = { unsaved = null },
        )
    }
    closing?.let { i ->
        UnsavedSheet(
            (open.getOrNull(i)?.file?.name ?: "") + " " + tr("has unsaved changes."), "Discard changes",
            onSave = { closing = null; if (i in open.indices) doClose(i, true) }, onDiscard = { closing = null; if (i in open.indices) doClose(i, false) }, onCancel = { closing = null },
        )
    }
    prompt?.let { pr ->
        var text by remember(pr) { mutableStateOf(if (pr is Prompt.Rename) pr.file.name else if (pr is Prompt.SaveAs) pr.file.relativeTo(project.dir).path else "") }
        val asPath = pr is Prompt.SaveAs
        val exists = asPath && text.isNotBlank() && File(project.dir, text.trim()).exists()
        val bad = text.isBlank() || text.contains('\\') || (if (asPath) (text.trim().startsWith("/") || text.trim().endsWith("/") || text.split('/').any { it == ".." }) else text.contains('/')) || exists
        Sheet({ prompt = null }) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Field(if (pr is Prompt.Rename) "New name" else if (pr is Prompt.NewFolder) StorageMsg.FOLDER_NAME else if (asPath) "Save as (path in the project)" else "File name", text, { text = it }, mono = true)
                if (exists) Txt("A file with this name already exists", T.secondary, LocalPalette.current.error)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Cancel", { prompt = null }, Modifier.weight(1f), solid = false)
                    Btn("OK", {
                        when (pr) {
                            is Prompt.NewFile -> { val f = File(pr.dir, text.trim()); f.parentFile?.mkdirs(); if (!f.exists()) f.createNewFile(); openFile(f) }
                            is Prompt.NewFolder -> { repo.newFolder(pr.dir, text)?.let { if (pr.dir.path !in expanded) expanded.add(pr.dir.path) } }
                            is Prompt.Rename -> {
                                val t = File(pr.file.parentFile, text.trim())
                                open.firstOrNull { it.file == pr.file }?.let { if (it.dirty) saveFile(it) }
                                if (!t.exists() && pr.file.renameTo(t)) {
                                    val i = open.indexOfFirst { it.file == pr.file }
                                    if (i >= 0) doClose(i, false)
                                }
                            }
                            is Prompt.SaveAs -> {
                                val src = open.firstOrNull { it.file == pr.file }
                                val f = File(project.dir, text.trim())
                                if (src != null) {
                                    val ok = runCatching { f.parentFile?.mkdirs(); saveAtomic(f, src.value.text) }.isSuccess
                                    if (ok) { doClose(open.indexOf(src), false); openFile(f); repo.touch(project); Toast.makeText(ctx, tr("Saved"), Toast.LENGTH_SHORT).show() }
                                    else Toast.makeText(ctx, tr("Could not save the file"), Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                        refresh++; prompt = null
                    }, Modifier.weight(1f), enabled = !bad)
                }
            }
        }
    }
    confirm?.let { f ->
        Sheet({ confirm = null }) {
            Txt("Delete ${f.name}?", T.section, modifier = Modifier.padding(20.dp))
            Txt("This cannot be undone.", T.body, LocalPalette.current.secondary, Modifier.padding(horizontal = 20.dp))
            Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Btn("Cancel", { confirm = null }, Modifier.weight(1f), solid = false)
                Btn("Delete", {
                    open.indexOfFirst { it.file == f }.takeIf { it >= 0 }?.let { open.removeAt(it); active = open.lastIndex }
                    f.deleteRecursively(); confirm = null; refresh++
                }, Modifier.weight(1f))
            }
        }
    }
    if (confirmProject) Sheet({ confirmProject = false }) {
        Txt(if (project.external) StorageMsg.REMOVE_TITLE else "Delete ${project.name}?", T.section, modifier = Modifier.padding(20.dp))
        Txt(if (project.external) StorageMsg.REMOVE_BODY else "All project files will be removed from this device.", T.body, LocalPalette.current.secondary, Modifier.padding(horizontal = 20.dp))
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", { confirmProject = false }, Modifier.weight(1f), solid = false)
            Btn(if (project.external) StorageMsg.REMOVE else "Delete", { open.clear(); repo.delete(project); onDeleted() }, Modifier.weight(1f))
        }
    }
}

/** The project tree. Tapping a file opens it as one more tab; the file currently open is marked. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileTree(nodes: List<Node>, activePath: String?, modifier: Modifier, onClick: (Node) -> Unit, onLong: (Node) -> Unit) {
    val p = LocalPalette.current
    LazyColumn(modifier, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
        items(nodes, key = { it.file.path }) { n ->
            val on = n.file.path == activePath
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .background(if (on) p.surface else Color.Transparent)
                    .combinedClickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                        onClick = { onClick(n) },
                        onLongClick = { onLong(n) },
                    )
                    .padding(start = (10 + n.depth * 16).dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(if (n.file.isDirectory) I.folder else I.file, tint = if (on) p.ink else p.secondary, size = 18.dp)
                Spacer(Modifier.width(12.dp))
                Txt(n.file.name, T.body.copy(fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Normal), maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun BackHandlerCompat(enabled: Boolean, onBack: () -> Unit) =
    androidx.activity.compose.BackHandler(enabled = enabled, onBack = onBack)

private class ApkInfo(val label: String, val pkg: String, val version: String, val minSdk: Int = 0, val targetSdk: Int = 0)

private fun readApk(ctx: Context, f: File): ApkInfo? {
    val pm = ctx.packageManager
    val info = pm.getPackageArchiveInfo(f.path, 0) ?: return null
    val ai = info.applicationInfo?.also { it.sourceDir = f.path; it.publicSourceDir = f.path }
    val code = if (android.os.Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    return ApkInfo(ai?.loadLabel(pm)?.toString() ?: f.name, info.packageName, "${info.versionName ?: "?"} ($code)", runCatching { ai?.minSdkVersion ?: 0 }.getOrDefault(0), ai?.targetSdkVersion ?: 0)
}

@Composable
fun ResultScreen(project: Project, variant: BuildVariant, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val apk = project.output(variant)
    val info = remember(apk) { if (apk.exists()) readApk(ctx, apk) else null }
    val scope = rememberCoroutineScope()
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(variant.mime)) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { o -> apk.inputStream().use { it.copyTo(o) } } }.isSuccess
            }
            Toast.makeText(ctx, if (ok) "Saved" else "Could not save the file", Toast.LENGTH_SHORT).show()
        }
    }
    var needPermission by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        TopBar(project.name, onBack = onBack)
        val st by BuildManager.state.collectAsState()
        val mine = st.project == project.name && st.result == "success" && !st.running
        val tools by produceState<List<Pair<String, String>>>(emptyList(), project.dir) {
            value = withContext(Dispatchers.IO) {
                if (!project.android) emptyList<Pair<String, String>>() else runCatching {
                    listOfNotNull<Pair<String, String>>(
                        Preflight.pickGradle(project.dir).version?.let { "Gradle" to it },
                        Toolchain.agpVersion(project.dir)?.let { "Android Gradle Plugin" to it },
                        Toolchain.kotlinVersion(project.dir)?.let { "Kotlin" to it },
                    )
                }.getOrDefault(emptyList<Pair<String, String>>())
            }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            val heroInk = androidx.compose.ui.graphics.Color(0xFF14171C)
            val okApk = apk.exists()
            val totalMs = if (mine) st.phases.sumOf { it.ms } else 0L
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(if (okApk) p.accent else p.error.copy(alpha = 0.18f)).padding(22.dp)) {
                Box(Modifier.size(44.dp).clip(CircleShape).background(if (okApk) heroInk else p.card), contentAlignment = Alignment.Center) { Ico(if (okApk) I.check else I.alert, tint = if (okApk) p.accent else p.error, size = 24.dp) }
                Txt(if (okApk) "Build successful" else "No file found", T.title.copy(fontSize = 32.sp, lineHeight = 36.sp), if (okApk) heroInk else p.error, Modifier.padding(top = 14.dp))
                Txt((if (variant == BuildVariant.DEBUG) "Debug APK" else variant.label) + if (totalMs > 0) " · " + LogTools.format(totalMs) else "", T.secondary, if (okApk) heroInk.copy(alpha = 0.7f) else p.secondary, Modifier.padding(top = 2.dp))
            }
            if (okApk) Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("Size", formatSize(apk.length()), Modifier.weight(1f))
                Metric("Time", if (totalMs > 0) LogTools.format(totalMs) else "-", Modifier.weight(1f))
                Metric("Warnings", if (mine) "${st.warnings}" else "-", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp).card().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(apk, project.name, 52); Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Txt(info?.label ?: project.name, T.section, maxLines = 1)
                    Txt(apk.name + if (apk.exists()) " · ${formatSize(apk.length())}" else "", T.code.copy(fontSize = 12.sp), p.secondary, maxLines = 1)
                }
            }
            Label("Application", Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
            Column(Modifier.fillMaxWidth().card()) {
                ResultRow("Package name", info?.pkg ?: project.pkg)
                ResultRow("Version", info?.version ?: "?")
                if (info != null && info.targetSdk > 0) ResultRow("Minimum / target SDK", "${info.minSdk} / ${info.targetSdk}")
                ResultRow("Location", apk.toRelativeString(project.dir), last = true)
            }
            if (tools.isNotEmpty() || mine) {
                Label("Build", Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().card()) {
                    val rows = tools + (if (mine && st.warnings > 0) listOf("Warnings" to st.warnings.toString()) else emptyList())
                    rows.forEachIndexed { i, (k, v) -> ResultRow(k, v, last = i == rows.lastIndex) }
                }
            }
            if (mine && st.phases.isNotEmpty()) {
                Label("Time per step", Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().card().padding(16.dp)) {
                    val shades = listOf(p.accent, p.ink, p.secondary, p.border, p.surface)
                    val total = st.phases.sumOf { it.ms }.coerceAtLeast(1)
                    Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        st.phases.forEachIndexed { i, ph -> Box(Modifier.weight(ph.ms.coerceAtLeast(1).toFloat() / total).fillMaxHeight().background(shades[i % shades.size])) }
                    }
                    Spacer(Modifier.height(10.dp))
                    st.phases.forEachIndexed { i, ph ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(shades[i % shades.size]))
                            Spacer(Modifier.width(10.dp))
                            Txt(when (ph.phase) { Phase.DOWNLOAD -> "Download"; Phase.CONFIGURE -> "Configure"; Phase.COMPILE -> "Compile"; Phase.PACKAGE -> "Package"; Phase.OTHER -> "Other" }, T.body, modifier = Modifier.weight(1f))
                            Txt(LogTools.format(ph.ms), T.code, p.secondary)
                        }
                    }
                }
            }
            // A build split by CPU wrote several APKs: the best one is above, the others can be shared too.
            val others = remember(apk) { if (variant == BuildVariant.RELEASE_AAB) emptyList() else ApkPick.all(apk, android.os.Build.SUPPORTED_ABIS.toList()).filter { it != apk } }
            if (others.isNotEmpty()) {
                Label("Other APKs from this build", Modifier.padding(start = 8.dp, top = 20.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().card()) {
                    others.forEach { o ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap({ shareFile(ctx, o, variant.mime) }, "Share ${o.name}").padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(o.name, T.code, modifier = Modifier.weight(1f), maxLines = 1)
                            Txt(formatSize(o.length()), T.secondary, p.secondary)
                            Spacer(Modifier.width(10.dp)); Ico(I.share, tint = p.secondary, size = 18.dp)
                        }
                    }
                }
            }
            if (project.log.exists()) Box(Modifier.heightIn(min = 48.dp).tap({ showLog = true }, "View build log").padding(horizontal = 8.dp), contentAlignment = Alignment.CenterStart) { Txt("View build log", T.button, p.ink) }
            Spacer(Modifier.height(12.dp))
        }
        if (apk.exists()) Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (variant != BuildVariant.RELEASE_AAB) Btn("Install", {
                    if (ctx.packageManager.canRequestPackageInstalls()) installApk(ctx, apk) else needPermission = true
                }, Modifier.weight(1f), icon = I.download, accent = true)
                Btn("Share", { shareFile(ctx, apk, variant.mime) }, Modifier.weight(1f), solid = variant == BuildVariant.RELEASE_AAB, icon = I.share)
            }
            Btn("Save to storage", { saver.launch("${project.dir.name}-${variant.suffix}") }, Modifier.fillMaxWidth(), solid = false, icon = I.upload)
        }
    }
    if (needPermission) Sheet({ needPermission = false }) {
        Txt("Allow installs from App Builder", T.section, modifier = Modifier.padding(20.dp))
        Txt("Android needs your permission to install apps from this source. You will be taken to the setting; nothing is changed automatically.", T.body, p.secondary, Modifier.padding(horizontal = 20.dp))
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", { needPermission = false }, Modifier.weight(1f), solid = false)
            Btn("Open settings", {
                needPermission = false
                ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
            }, Modifier.weight(1f))
        }
    }
    if (showLog) Sheet({ showLog = false }) {
        Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(20.dp)) {
            Txt(project.log.readText(), T.code, p.ink)
        }
    }
}

fun installApk(ctx: Context, f: File) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
}

fun shareFile(ctx: Context, f: File, mime: String) {
    val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
    val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(Intent.createChooser(send, f.name).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun ResultRow(label: String, value: String, last: Boolean = false) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, T.body, p.secondary, Modifier.weight(0.9f))
        Txt(value, T.body.copy(fontWeight = FontWeight.Medium), modifier = Modifier.weight(1.1f), maxLines = 2)
    }
    if (!last) Divider(Modifier.padding(horizontal = 16.dp))
}

/** Asked when auto save is off and a file with changes is about to be left: save, leave them out, or stay. */
@Composable
private fun UnsavedSheet(body: String, discardLabel: String, onSave: () -> Unit, onDiscard: () -> Unit, onCancel: () -> Unit) {
    Sheet(onCancel) {
        Txt("Save changes?", T.section, modifier = Modifier.padding(start = 20.dp, top = 20.dp, end = 20.dp))
        Txt(body, T.body, LocalPalette.current.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Save", onSave, Modifier.fillMaxWidth(), accent = true, icon = I.save)
            Btn(discardLabel, onDiscard, Modifier.fillMaxWidth(), solid = false, danger = true)
            Btn("Cancel", onCancel, Modifier.fillMaxWidth(), solid = false)
        }
    }
}

/** The editor tools in one row under the code, as in the design: Files, Search, Terminal, Git, Extensions. */
@Composable
private fun EditorDock(items: List<Triple<String, String, () -> Unit>>) {
    val p = LocalPalette.current
    Divider()
    Row(Modifier.fillMaxWidth().height(56.dp).background(p.card)) {
        items.forEach { (label, icon, go) ->
            Column(Modifier.weight(1f).fillMaxHeight().tap(go, label), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Ico(icon, tint = p.secondary, size = 22.dp)
                Txt(label, T.caption.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium), p.secondary, maxLines = 1)
            }
        }
    }
}
