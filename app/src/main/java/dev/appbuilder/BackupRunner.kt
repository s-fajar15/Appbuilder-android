package dev.appbuilder

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Runs a backup or restore in its own scope, so leaving the Toolchain screen does not cancel a half-written ZIP. */
object BackupRunner {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Null when idle, otherwise e.g. "Exporting" with the file count so far. */
    val state = MutableStateFlow<Pair<String, Int>?>(null)

    private fun toast(ctx: Context, text: String) = Handler(Looper.getMainLooper()).post { Toast.makeText(ctx, text, Toast.LENGTH_LONG).show() }

    fun export(ctx: Context, env: BuildEnvironment, ids: Set<String>, uri: Uri) {
        if (state.value != null) return
        val app = ctx.applicationContext
        state.value = "Exporting" to 0
        scope.launch {
            val n = runCatching {
                app.contentResolver.openOutputStream(uri)!!.use { out -> Backup.export(env.root, ids, out) { c -> state.value = "Exporting" to c } }
            }
            state.value = null
            toast(app, n.fold({ if (it == 0) tr("Nothing to export yet.") else "$it " + tr("files exported") }, { tr("Could not export") + ": " + (it.message ?: "") }))
        }
    }

    fun import(ctx: Context, env: BuildEnvironment, uri: Uri, done: () -> Unit) {
        if (state.value != null) return
        val app = ctx.applicationContext
        state.value = "Importing" to 0
        scope.launch {
            val n = runCatching {
                app.contentResolver.openInputStream(uri)!!.use { i -> Backup.import(env.root, i) { c -> state.value = "Importing" to c } }
            }
            runCatching { env.ensureExecutables() }
            state.value = null
            toast(app, n.fold({ if (it == 0) tr("This ZIP has no App Builder toolchain files.") else "$it " + tr("files imported") }, { tr("Could not import") + ": " + (it.message ?: "") }))
            Handler(Looper.getMainLooper()).post { done() }
        }
    }
}
