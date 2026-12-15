package dev.appbuilder

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

private val SKIP_DIRS = setOf("build", ".git", ".gradle", ".idea", ".appbuilder", "node_modules")

/** Shortens "app/src/main/java/dev/appbuilder/ui" to "…/appbuilder/ui" for a one-line subtitle. */
fun shortParent(project: File, f: File): String {
    val rel = f.parentFile?.relativeTo(project)?.path?.replace('\\', '/').orEmpty()
    val parts = rel.split('/').filter { it.isNotEmpty() }
    return when { parts.isEmpty() -> "/"; parts.size <= 3 -> parts.joinToString("/"); else -> "…/" + parts.takeLast(2).joinToString("/") }
}

/** Name search over the project's text files; build output and VCS folders are skipped. */
fun searchProjectFiles(root: File, query: String, limit: Int = 40): List<File> {
    if (query.isBlank()) return emptyList()
    val out = ArrayList<File>()
    root.walkTopDown().onEnter { it.name !in SKIP_DIRS }.forEach { f ->
        if (out.size >= limit) return@forEach
        if (f.isFile && f.name.contains(query, ignoreCase = true)) out += f
    }
    return out
}

@Composable
private fun TypeTile(name: String, dim: Boolean = false) {
    val p = LocalPalette.current
    val ext = name.substringAfterLast('.', "")
    val c = when (ext) {
        "kt", "java" -> Color(0xFFB9A2FF)
        "xml" -> Color(0xFF7CD0A0)
        "kts", "gradle" -> Color(0xFF7CB7FF)
        else -> p.secondary
    }
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(p.surface), contentAlignment = Alignment.Center) {
        Txt(ext.take(3).ifEmpty { "·" }, T.code.copy(fontSize = 11.sp), if (dim) c.copy(alpha = 0.7f) else c)
    }
}

/** The list of everything open: switch, close, save all, close all, reopen recently closed, find any file in the project. */
@Composable
fun OpenFilesSheet(
    project: Project, files: List<OpenFile>, active: Int, recent: List<File>,
    onSelect: (Int) -> Unit, onClose: (Int) -> Unit, onReopen: (File) -> Unit, onSaveAll: () -> Unit, onCloseAll: () -> Unit,
    onTree: () -> Unit, onNew: () -> Unit, onDismiss: () -> Unit,
) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    val found by produceState<List<File>>(emptyList(), query) {
        if (query.isBlank()) { value = emptyList(); return@produceState }
        delay(150)
        value = withContext(Dispatchers.IO) { searchProjectFiles(project.dir, query.trim()) }
    }
    Sheet(onDismiss, tall = true) {
        Row(Modifier.padding(start = 20.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Txt("Open files", T.section.copy(fontSize = 17.sp))
                Spacer(Modifier.width(8.dp))
                Txt("${files.size}", T.code.copy(fontSize = 13.sp), p.secondary)
            }
            IconBtn(I.save, "Save all", onSaveAll, enabled = files.any { it.dirty })
            IconBtn(I.closeAll, "Close all", onCloseAll, enabled = files.isNotEmpty())
            IconBtn(I.close, "Close list", onDismiss)
        }
        Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            Row(
                Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(20.dp)).background(p.surface).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Ico(I.search, tint = p.secondary, size = 18.dp)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        textStyle = T.body.copy(color = p.ink, fontSize = 14.sp),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(p.accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (query.isEmpty()) Txt("Search files in project", T.body.copy(fontSize = 14.sp), p.secondary)
                }
                if (query.isNotEmpty()) Box(Modifier.size(28.dp).tap({ query = "" }, "Clear"), contentAlignment = Alignment.Center) { Ico(I.close, tint = p.secondary, size = 14.dp) }
            }
        }
        Divider()
        LazyColumn(Modifier.weight(1f)) {
            if (query.isNotBlank()) {
                if (found.isEmpty()) item { Txt("No matches", T.body, p.secondary, Modifier.padding(20.dp)) }
                items(found, key = { "f:" + it.path }) { f ->
                    FileRow(project, f, onClick = { onReopen(f) }, trailing = { Ico(I.chevron, tint = p.secondary, size = 18.dp); Spacer(Modifier.width(12.dp)) })
                }
            } else {
                itemsIndexed(files) { i, o ->
                    val on = i == active
                    FileRow(
                        project, o.file, highlighted = on, onClick = { onSelect(i) },
                        tag = if (o.dirty) "Unsaved" else if (on) "Active" else null,
                        tagColor = p.secondary,
                        trailing = { IconBtn(I.close, "Close ${o.file.name}", { onClose(i) }) },
                    )
                }
                if (files.isEmpty()) item { Txt("No files open. Pick one from the file tree.", T.body, p.secondary, Modifier.padding(20.dp)) }
                val reopen = recent.filter { r -> files.none { it.file == r } && r.exists() }
                if (reopen.isNotEmpty()) {
                    item { Label("Recently closed", Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) }
                    items(reopen, key = { "r:" + it.path }) { f ->
                        FileRow(project, f, dim = true, onClick = { onReopen(f) }, trailing = { Ico(I.restore, tint = p.secondary, size = 18.dp); Spacer(Modifier.width(14.dp)) })
                    }
                }
            }
        }
        Divider()
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Btn("File tree", onTree, Modifier.weight(1f), solid = false, icon = I.folder)
            Btn("New file", onNew, Modifier.weight(1f), icon = I.plus, accent = true)
        }
    }
}

@Composable
private fun FileRow(
    project: Project, f: File, onClick: () -> Unit, highlighted: Boolean = false, dim: Boolean = false,
    tag: String? = null, tagColor: Color = Color.Unspecified, trailing: @Composable RowScope.() -> Unit = {},
) {
    val p = LocalPalette.current
    Column {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 56.dp).background(if (highlighted) p.surface else Color.Transparent)
                .tap(onClick, f.name).padding(start = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeTile(f.name, dim)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                androidx.compose.foundation.text.BasicText(f.name, style = T.body.copy(color = if (dim) p.secondary else p.ink, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                androidx.compose.foundation.text.BasicText(shortParent(project.dir, f), style = T.code.copy(fontSize = 11.sp, color = p.secondary), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            if (tag != null) { Tag(tag, tagColor.takeIf { it != Color.Unspecified } ?: p.secondary); Spacer(Modifier.width(4.dp)) }
            trailing()
        }
        Divider()
    }
}
