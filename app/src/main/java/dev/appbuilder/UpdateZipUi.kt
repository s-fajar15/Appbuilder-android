package dev.appbuilder

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File

/** A ZIP chosen to update [project]: [plan] is what would change, [zip] is a copy in the cache. */
class UpdateJob(val project: Project, val zip: File, val plan: ZipUpdate.Plan)

/** Preview before overwriting: counts, the files, and the choice to delete files that are not in the ZIP. */
@Composable
fun UpdateZipSheet(job: UpdateJob, onDismiss: () -> Unit, onApply: (deleteMissing: Boolean) -> Unit) {
    val p = LocalPalette.current
    val plan = job.plan
    var deleteMissing by remember { mutableStateOf(false) }
    var tab by remember { mutableIntStateOf(if (plan.changed.isNotEmpty()) 1 else 0) }
    val tabs = listOf(
        Triple("Added", plan.added, p.success),
        Triple("Changed", plan.changed, p.accent),
        Triple("Only in project", plan.onlyInProject, p.secondary),
    )
    Sheet(onDismiss, tall = true) {
        Txt("Update from ZIP", T.title, p.ink, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        Txt("Files in the ZIP overwrite the project's files. A backup is made first, so you can undo.", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, (label, list, color) ->
                val on = tab == i
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(20.dp)).background(if (on) p.surface else p.bg).tap({ tab = i }, label).padding(12.dp),
                ) {
                    Txt("${list.size}", T.title.copy(fontSize = 26.sp), color)
                    Txt(label, T.caption, p.secondary, maxLines = 1)
                }
            }
        }
        val shown = tabs[tab].second
        if (shown.isEmpty()) {
            Txt("No files here", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 12.dp))
        }
        LazyColumn(Modifier.weight(1f, fill = false).padding(horizontal = 20.dp)) {
            items(shown) { path ->
                Txt(path, T.code, p.ink, Modifier.padding(vertical = 5.dp), maxLines = 1)
            }
        }
        Txt("${plan.unchanged.size} files are the same and are skipped", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        ToggleRow("Delete files that are not in the ZIP", deleteMissing, "Off: only add and overwrite. On: ${plan.onlyInProject.size} files are removed (also in the backup).") { deleteMissing = it }
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", onDismiss, Modifier.weight(1f), solid = false)
            Btn("Overwrite ${plan.writes + if (deleteMissing) plan.onlyInProject.size else 0} files", { onApply(deleteMissing) }, Modifier.weight(1f), accent = true,
                enabled = !plan.isEmpty || (deleteMissing && plan.onlyInProject.isNotEmpty()))
        }
    }
}

object UpdateTexts {
    val exact: Map<String, String> = mapOf(
        "Update ZIP" to "Update ZIP",
        "Update from ZIP" to "Update dari ZIP",
        "Files in the ZIP overwrite the project's files. A backup is made first, so you can undo." to "File di dalam ZIP menimpa file proyek. Cadangan dibuat dulu, jadi bisa diurungkan.",
        "Added" to "Baru",
        "Changed" to "Berubah",
        "Only in project" to "Hanya di proyek",
        "No files here" to "Tidak ada file di sini",
        "Delete files that are not in the ZIP" to "Hapus file yang tidak ada di ZIP",
        "Not a valid ZIP file" to "Bukan file ZIP yang valid",
        "Nothing to update: the ZIP is the same as the project" to "Tidak ada yang diperbarui: ZIP sama dengan proyek",
        "Project updated" to "Proyek diperbarui",
        "Update undone" to "Update diurungkan",
        "Undo" to "Urungkan",
        "Update failed" to "Update gagal",
        "Estimating time" to "Memperkirakan waktu",
        "Time in this step" to "Waktu di langkah ini",
        "Gradle memory" to "Memori Gradle",
        "Downloads" to "Unduhan",
        "Tasks" to "Tugas",
        "Warnings / errors" to "Peringatan / error",
        "Steps" to "Langkah",
        "Nothing matches this filter." to "Tidak ada yang cocok dengan filter ini.",
        "Size" to "Ukuran",
        "Building now" to "Sedang dibangun",
        "Last opened" to "Terakhir dibuka",
        "Build" to "Build",
        "Open build" to "Buka build",
        "Time" to "Waktu",
        "Errors" to "Error",
        "Warnings" to "Peringatan",
    )
    val rules: List<Pair<Regex, String>> = listOf(
        Regex("^About (\\d+:\\d+) left$") to "Sekitar $1 lagi",
        Regex("^(\\d+) files are the same and are skipped$") to "$1 file sama dan dilewati",
        Regex("^Off: only add and overwrite\\. On: (\\d+) files are removed \\(also in the backup\\)\\.$") to "Mati: hanya menambah dan menimpa. Hidup: $1 file dihapus (tetap ada di cadangan).",
        Regex("^Overwrite (\\d+) files$") to "Timpa $1 file",
        Regex("^Project updated: (\\d+) added, (\\d+) changed, (\\d+) deleted$") to "Proyek diperbarui: $1 baru, $2 berubah, $3 dihapus",
    )
}
