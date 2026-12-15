package dev.appbuilder

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val BINARY = setOf("png", "jpg", "jpeg", "gif", "webp", "apk", "aab", "jar", "zip", "so", "class", "ttf", "otf", "woff", "woff2", "mp3", "mp4", "pdf", "ico", "keystore", "jks", "bin", "dex")

/** The text files edited most recently, newest first, for the "Recent files" list. Skips build output and hidden folders. */
internal fun recentFiles(root: File, limit: Int = 4): List<File> {
    val skip = setOf("build", "node_modules", ".git", ".gradle", "venv", "__pycache__", ".idea")
    return root.walkTopDown().maxDepth(7).onEnter { it == root || (it.name !in skip && !it.name.startsWith(".")) }
        .filter { it.isFile && it.length() in 1..400_000 && !it.name.startsWith(".") && it.extension.lowercase() !in BINARY }
        .sortedByDescending { it.lastModified() }.take(limit).toList()
}

/**
 * The home of one project: build button and last result on top, every tool as one tile, and the files edited last.
 * Everything the editor menu offered is here in the open, so nothing has to be searched for.
 */
@Composable
fun ProjectHub(
    project: Project, onBack: () -> Unit,
    onEditor: (String?) -> Unit, onBuild: () -> Unit, onLastBuild: () -> Unit,
    onGit: () -> Unit, onTerminal: () -> Unit, onPreview: () -> Unit, onDeps: () -> Unit, onConfig: () -> Unit, onRun: () -> Unit, onActions: () -> Unit = {}, onUpdateZip: () -> Unit = {}, onDelete: () -> Unit = {},
) {
    val p = LocalPalette.current
    var confirmDelete by remember { mutableStateOf(false) }
    val build by BuildManager.state.collectAsState()
    val building = build.running && build.project == project.name
    val buildable = project.android || project.flutter
    val built = project.apk.exists() && !project.buildFailed
    val recent by produceState<List<File>>(emptyList(), project.dir) { value = withContext(Dispatchers.IO) { runCatching { recentFiles(project.dir) }.getOrDefault(emptyList()) } }
    Column(Modifier.fillMaxSize()) {
        TopBar(project.name, project.pkg.ifBlank { project.language }, onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
            Column(Modifier.fillMaxWidth().card().padding(16.dp)) {
                if (buildable) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        when {
                            building -> SoftTag("Building", p.accent)
                            project.buildFailed -> SoftTag("Last build failed", p.error)
                            built -> SoftTag("Last build succeeded", p.success)
                            else -> SoftTag("Never built")
                        }
                    }
                    if (project.buildFailed && !building) {
                        Txt("See what went wrong and how to fix it.", T.body, p.secondary, Modifier.padding(top = 8.dp))
                        Box(Modifier.heightIn(min = 44.dp).tap(onLastBuild, "See what went wrong").padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) { Txt("See the cause", T.button.copy(fontSize = 14.sp), p.ink) }
                    } else if (built && !building) {
                        Txt("Your APK is ready to install or share.", T.body, p.secondary, Modifier.padding(top = 8.dp))
                        Box(Modifier.heightIn(min = 44.dp).tap(onLastBuild, "Open the last build").padding(vertical = 8.dp), contentAlignment = Alignment.CenterStart) { Txt("Open the last build", T.button.copy(fontSize = 14.sp), p.ink) }
                    }
                    Spacer(Modifier.height(10.dp))
                    Btn(if (building) "Show the running build" else "Build", { if (building) onLastBuild() else onBuild() }, Modifier.fillMaxWidth(), accent = true, icon = I.play)
                } else {
                    Txt(project.language, T.body.copy(fontWeight = FontWeight.Bold))
                    Txt(project.displayPath, T.code.copy(fontSize = 12.sp), p.secondary, Modifier.padding(top = 2.dp), maxLines = 2)
                    Spacer(Modifier.height(12.dp))
                    Btn(if (project.language == "Web") "Open preview" else "Run", onRun, Modifier.fillMaxWidth(), accent = true, icon = I.play)
                }
            }
            Label("Project tools", Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
            val tools = buildList<Triple<String, String, () -> Unit>> {
                add(Triple("Editor", I.code, { onEditor(null) }))
                add(Triple("Git", I.branch, onGit))
                add(Triple("Terminal", I.terminal, onTerminal))
                add(Triple("Actions", I.play, onActions))
                add(Triple("Update ZIP", I.upload, onUpdateZip))
                if (project.android) { add(Triple("Preview", I.eye, onPreview)); add(Triple("Dependencies", I.cube, onDeps)); add(Triple("Configuration", I.sliders, onConfig)) }
            }
            tools.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { (label, icon, go) ->
                        Column(Modifier.weight(1f).tap(go, label).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.size(56.dp).clip(CircleShape).background(p.surface), contentAlignment = Alignment.Center) { Ico(icon, tint = p.ink, size = 24.dp) }
                            Txt(label, T.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center), p.ink, Modifier.padding(top = 6.dp), maxLines = 1)
                        }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            if (recent.isNotEmpty()) {
                Label("Recent files", Modifier.padding(start = 8.dp, top = 22.dp, bottom = 8.dp))
                Column(Modifier.fillMaxWidth().card()) {
                    recent.forEachIndexed { i, f ->
                        val rel = f.relativeTo(project.dir).path
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap({ onEditor(rel) }, "Open $rel").padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Ico(I.file, tint = p.secondary, size = 22.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Txt(f.name, T.body.copy(fontWeight = FontWeight.Medium), maxLines = 1)
                                Txt(f.parentFile?.relativeTo(project.dir)?.path?.ifEmpty { "/" } ?: "/", T.secondary.copy(fontSize = 12.sp), p.secondary, maxLines = 1)
                            }
                        }
                        if (i < recent.lastIndex) Divider(Modifier.padding(horizontal = 16.dp))
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Btn(if (project.external) StorageMsg.REMOVE_BUTTON else "Delete project", { confirmDelete = true }, Modifier.fillMaxWidth(), solid = false, danger = true, icon = I.trash)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete) DeleteProjectSheet(project, { confirmDelete = false }) { confirmDelete = false; onDelete() }
}
