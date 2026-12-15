package dev.appbuilder

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import java.text.DateFormat
import java.util.Date

/** Folders and files of a directory: folders first, then files, by name; hidden names only on request. */
fun listStorage(dir: File, showHidden: Boolean): List<File> =
    dir.listFiles().orEmpty()
        .filter { showHidden || !it.name.startsWith(".") }
        .sortedWith(compareBy<File>({ !it.isDirectory }, { it.name.lowercase() }))

private fun sizeText(n: Long): String = when {
    n < 1024 -> "$n B"
    n < 1024 * 1024 -> "%.1f KB".format(n / 1024.0)
    else -> "%.1f MB".format(n / 1024.0 / 1024.0)
}

/**
 * Picks files and folders straight from the phone's storage, like a file manager: tap a file to edit it where it is,
 * tap Open this folder to work on the whole folder. The plus button makes a new file or folder right here.
 */
@Composable
fun StorageBrowser(
    start: File,
    onOpenFile: (File) -> Unit,
    onOpenFolder: (File) -> Unit,
    onBack: () -> Unit,
) {
    val p = LocalPalette.current
    val top = remember { File(ExternalFolders.PRIMARY) }
    var dir by remember { mutableStateOf(if (start.isDirectory) start else top) }
    var tick by remember { mutableIntStateOf(0) }
    var showHidden by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var creating by remember { mutableStateOf<Boolean?>(null) } // true = file, false = folder
    var error by remember { mutableStateOf<String?>(null) }
    val entries = remember(dir, tick, showHidden) { listStorage(dir, showHidden) }

    fun up() { dir.parentFile?.takeIf { it.canRead() && it.path != "/" }?.let { dir = it } ?: onBack() }
    BackHandler { up() }

    Box(Modifier.fillMaxSize()) {
        GlassScaffold(header = {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconBtn(I.back, "Back", { onBack() })
                Txt(StorageMsg.BROWSE_TITLE, T.section.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), modifier = Modifier.weight(1f).padding(horizontal = 4.dp), maxLines = 1)
                IconBtn(I.sliders, "Show hidden files", { showHidden = !showHidden }, on = showHidden)
            }
            // Breadcrumb: tap a part to jump back to it.
            val parts = remember(dir) {
                val out = ArrayList<File>(); var f: File? = dir
                while (f != null && f.path != "/") { out += f; f = f.parentFile }
                out.reversed()
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                parts.forEachIndexed { i, f ->
                    if (i > 0) Ico(I.chevron, tint = p.secondary, size = 14.dp)
                    Txt(f.name, T.secondary.copy(fontSize = 14.sp), if (f == dir) p.ink else p.secondary, Modifier.heightIn(min = 44.dp).tap({ dir = f }, f.name).padding(horizontal = 6.dp).wrapContentHeight(Alignment.CenterVertically), maxLines = 1)
                }
            }
        }) { pad ->
            if (entries.isEmpty()) Txt(StorageMsg.EMPTY_FOLDER, T.body, p.secondary, Modifier.padding(pad).padding(20.dp))
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = pad.calculateTopPadding(), bottom = 170.dp)) {
                items(entries, key = { it.path }) { f ->
                    val tone = when (f.extension.lowercase()) { "py" -> Color(0xFFE0A000); "js", "mjs", "ts" -> Color(0xFF2B50C8); "html", "css" -> Color(0xFFD9480F); else -> null }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 64.dp).tap({ if (f.isDirectory) dir = f else onOpenFile(f) }, f.name).padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tone?.copy(alpha = 0.18f) ?: p.card), contentAlignment = Alignment.Center) {
                            Ico(if (f.isDirectory) I.folder else I.file, size = 20.dp)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Txt(f.name, T.body.copy(fontWeight = FontWeight.Medium), maxLines = 1)
                            val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(f.lastModified()))
                            Txt(if (f.isDirectory) date else sizeText(f.length()) + " · " + date, T.secondary.copy(fontSize = 13.sp), p.secondary, maxLines = 1)
                        }
                    }
                }
            }
        }
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp).fillMaxWidth().glass(RoundedCornerShape(28.dp), 1.5f).padding(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn(StorageMsg.OPEN_THIS_FOLDER, { onOpenFolder(dir) }, Modifier.fillMaxWidth(), icon = I.folder, enabled = dir.path.count { it == '/' } >= 3)
        }
        Box(Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 104.dp).size(56.dp).clip(CircleShape).background(p.accent).tap({ addMenu = true }, "New"), contentAlignment = Alignment.Center) {
            Ico(I.plus, tint = Color(0xFF14171C), size = 24.dp)
        }
    }

    if (addMenu) Sheet({ addMenu = false }) {
        SheetItem("New file", icon = I.file) { addMenu = false; error = null; creating = true }
        SheetItem(StorageMsg.NEW_FOLDER, icon = I.folder) { addMenu = false; error = null; creating = false }
    }
    creating?.let { isFile ->
        var text by remember(isFile) { mutableStateOf("") }
        val bad = !ExternalFolders.validFolderName(text)
        Sheet({ creating = null }) {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Field(if (isFile) "File name" else StorageMsg.FOLDER_NAME, text, { text = it; error = null }, mono = true, error = error)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("Cancel", { creating = null }, Modifier.weight(1f), solid = false)
                    Btn("OK", {
                        val f = File(dir, text.trim())
                        when {
                            f.exists() -> error = StorageMsg.FILE_EXISTS
                            isFile -> { val ok = runCatching { f.createNewFile() }.getOrDefault(false); creating = null; tick++; if (ok) onOpenFile(f) }
                            else -> { f.mkdirs(); creating = null; tick++; if (f.isDirectory) dir = f }
                        }
                    }, Modifier.weight(1f), enabled = !bad)
                }
            }
        }
    }
}
