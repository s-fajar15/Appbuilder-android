package dev.appbuilder

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class SyncView(val plan: SyncPlan?, val readOnly: Boolean, val error: String?)

/**
 * Keeps a project and the folder it was imported from in step: files added in the folder (for example with a file manager)
 * come into the project, and changes made here go back to the folder. Nothing is deleted on either side.
 */
@Composable
fun ProjectSyncSheet(project: Project, onClose: () -> Unit, onSynced: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf<String?>(null) }
    val linked = remember(tick) { FolderLink.get(project.dir) != null }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            FolderLink.set(project.dir, uri.toString(), "")
            Toast.makeText(ctx, tr(SyncMsg.LINKED), Toast.LENGTH_SHORT).show()
            tick++
        }
    }

    val view by produceState<SyncView?>(null, tick, linked) {
        value = null
        if (!linked) { value = SyncView(null, false, null); return@produceState }
        value = withContext(Dispatchers.IO) {
            try { FolderLink.check(ctx, project.dir).let { SyncView(it.plan, it.readOnly, null) } }
            catch (e: Exception) { SyncView(null, false, e.message ?: e.javaClass.simpleName) }
        }
    }

    fun run(preferFolder: Boolean) {
        busy = "Syncing"
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { FolderLink.apply(ctx, project.dir, preferFolder) } }
            busy = null
            r.onSuccess { (pulled, pushed, failed) ->
                val msg = if (failed.isEmpty()) SyncMsg.DONE else SyncMsg.failed(failed.first()) + if (failed.size > 1) " (+${failed.size - 1})" else ""
                Toast.makeText(ctx, tr(msg), Toast.LENGTH_LONG).show()
                if (pulled > 0) onSynced()
                tick++
            }.onFailure { Toast.makeText(ctx, tr(it.message ?: "Failed"), Toast.LENGTH_LONG).show() }
        }
    }

    Sheet(onClose) {
        Txt("Folder sync", T.section, modifier = Modifier.padding(20.dp))
        val v = view
        when {
            !linked -> {
                Txt("This project is a copy. Link it to a folder to bring in files you add there, and to send your changes back.", T.body, p.secondary, Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { Btn("Choose the folder", { picker.launch(null) }, Modifier.fillMaxWidth(), accent = true, icon = I.folder) }
            }
            v == null -> Txt("Checking the folder", T.body, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            v.error != null -> {
                Txt(v.error, T.body, p.error, Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                Box(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) { Btn("Choose the folder", { picker.launch(null) }, Modifier.fillMaxWidth(), solid = false, icon = I.folder) }
            }
            else -> {
                val plan = v.plan!!
                Txt(if (plan.isEmpty) SyncMsg.NOTHING else SyncMsg.parts(plan.pulls.size, plan.pushes.size, plan.conflicts.size).joinToString(" · ") { tr(it) }, T.body, p.secondary, Modifier.padding(horizontal = 20.dp))
                if (v.readOnly) Txt(SyncMsg.READ_ONLY, T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    plan.items.take(40).forEach {
                        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(it.path, T.secondary, modifier = Modifier.weight(1f), maxLines = 1)
                            Txt(when (it.op) { SyncOp.PULL -> "From folder"; SyncOp.PUSH -> "To folder"; SyncOp.CONFLICT -> "Both changed" }, T.secondary, if (it.op == SyncOp.CONFLICT) p.error else p.secondary)
                        }
                    }
                    if (plan.items.size > 40) Txt("+${plan.items.size - 40}", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
                }
                Spacer(Modifier.height(12.dp))
                Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (plan.conflicts.isNotEmpty()) {
                        Btn("Use the folder's version", { run(true) }, Modifier.fillMaxWidth(), enabled = busy == null, accent = true)
                        Btn("Keep the project's version", { run(false) }, Modifier.fillMaxWidth(), solid = false, enabled = busy == null)
                    } else Btn(busy ?: "Sync now", { run(true) }, Modifier.fillMaxWidth(), enabled = busy == null && !plan.isEmpty, accent = true, icon = I.download)
                    Btn("Choose another folder", { picker.launch(null) }, Modifier.fillMaxWidth(), solid = false, enabled = busy == null)
                    Btn("Remove the link", { FolderLink.clear(project.dir); Toast.makeText(ctx, tr(SyncMsg.UNLINKED), Toast.LENGTH_SHORT).show(); tick++ }, Modifier.fillMaxWidth(), solid = false, enabled = busy == null, danger = true)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}
