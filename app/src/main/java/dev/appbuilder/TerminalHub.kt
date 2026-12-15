package dev.appbuilder

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.util.Log
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.termux.terminal.TerminalColors
import com.termux.terminal.TerminalSession
import com.termux.terminal.TerminalSessionClient
import com.termux.view.TerminalView
import com.termux.view.TerminalViewClient
import java.io.File
import java.util.Properties

/** The `ab` launcher: runs [AbCli] from the app's own APK with app_process, so it needs neither root nor extra packages. */
const val AB_SCRIPT = "#!/system/bin/sh\n" +
    "unset LD_LIBRARY_PATH LD_PRELOAD JAVA_TOOL_OPTIONS\n" +
    "exec app_process -Djava.class.path=\"\$AB_APK\" /system/bin dev.appbuilder.AbCli \"\$@\"\n"

/** Shell choices: the plain Android shell, or Termux's bash through root (when Termux and root are available). */
enum class TermShell(val label: String) { ANDROID("Android sh"), TERMUX("Termux bash (root)") }

class TermTab(val id: Int, label: String, val session: TerminalSession) {
    var title by mutableStateOf(label)
    var finished by mutableStateOf(false)
    var exitStatus by mutableIntStateOf(0)
}

/**
 * Terminal sessions live here, not in the screen, so a running install keeps going while the person
 * leaves the screen and comes back. They end with the app process.
 */
object TerminalHub {
    val tabs = mutableStateListOf<TermTab>()
    var active by mutableIntStateOf(0)
    var ctrl by mutableStateOf(false)
    var alt by mutableStateOf(false)
    @Volatile var view: TerminalView? = null
    private var nextId = 1

    private const val TERMUX_BASH = "/data/data/com.termux/files/usr/bin/bash"
    private const val TERMUX_PREFIX = "/data/data/com.termux/files/usr"

    /** Puts the theme's 19 colors into the emulator and repaints sessions that are already running. */
    fun applyColors(t: TermTheme) {
        val p = Properties().apply { TerminalStyle.colorProps(t).forEach { (k, v) -> setProperty(k, v) } }
        runCatching { TerminalColors.COLOR_SCHEME.updateWith(p) }
        tabs.forEach { runCatching { it.session.emulator?.mColors?.reset() } }
        view?.onScreenUpdated()
    }

    /** Rewrites the shell startup file (prompt, cursor shape) from the settings; returns its path. */
    fun writeRc(env: BuildEnvironment, s: TermSettings): File {
        val f = File(env.root, ".abrc")
        val text = TerminalStyle.rc(s, TermThemes.byId(s.theme))
        if (!f.exists() || f.readText() != text) f.writeText(text)
        return f
    }

    @Volatile var cursorStyle: Int = 0 // 0 block, 1 underline, 2 bar (TerminalEmulator constants)

    /** Settings were saved: repaint now; prompt and cursor shape follow in new sessions (a running one picks it up after `. $ENV`). */
    fun applySettings(ctx: Context, env: BuildEnvironment, s: TermSettings) {
        cursorStyle = when (s.cursor) { "underline" -> 1; "bar" -> 2; else -> 0 }
        writeRc(env, s)
        applyColors(TermThemes.byId(s.theme))
        syncKeepAlive(ctx)
    }

    /** `ab` goes to env/bin so it is on PATH in every terminal session. */
    fun installLauncher(env: BuildEnvironment): File {
        val bin = File(env.root, "bin").apply { mkdirs() }
        val f = File(bin, "ab")
        if (!f.exists() || f.readText() != AB_SCRIPT) f.writeText(AB_SCRIPT)
        f.setExecutable(true, false)
        // `flutter` and `dart` typed in the terminal run inside the Linux chroot (root needed): they just call `ab`.
        for (name in listOf("flutter", "dart")) {
            val w = File(bin, name)
            val text = "#!/system/bin/sh\nexec ab $name \"\$@\"\n"
            if (!w.exists() || w.readText() != text) w.writeText(text)
            w.setExecutable(true, false)
        }
        return bin
    }

    fun environment(ctx: Context, env: BuildEnvironment, shell: TermShell, s: TermSettings = TermSettings()): Array<String> {
        val bin = installLauncher(env)
        val pb = ProcessBuilder()
        env.applyProcessEnv(pb)
        val m = pb.environment()
        m.remove("JAVA_TOOL_OPTIONS") // would print "Picked up JAVA_TOOL_OPTIONS" on every java call
        m["TERM"] = "xterm-256color"; m["COLORTERM"] = "truecolor"; m["LANG"] = "en_US.UTF-8"
        m["PATH"] = bin.path + ":" + m["PATH"]
        m["AB_ENV"] = env.root.path
        m["AB_APK"] = ctx.applicationInfo.sourceDir
        m["AB_LANG"] = if (L.indonesian) "id" else "en"
        m["AB_PROJECTS"] = File(ctx.filesDir, "Projects").path
        m["PS1"] = "\\w \\$ "
        m["ENV"] = File(env.root, ".abrc").path // mksh reads this file for every interactive shell
        if (shell == TermShell.TERMUX) {
            m["PS1"] = TerminalStyle.bashPs1(s, TermThemes.byId(s.theme))
            m["PREFIX"] = TERMUX_PREFIX
            m["PATH"] = "$TERMUX_PREFIX/bin:" + m["PATH"]
        }
        return m.map { (k, v) -> "$k=$v" }.toTypedArray()
    }

    fun termuxAvailable(): Boolean = File(TERMUX_BASH).exists() || runCatching {
        // /data/data/com.termux is hidden from other apps without root, so ask through su.
        val p = ProcessBuilder("su", "-c", "test -x $TERMUX_BASH").redirectErrorStream(true).start()
        p.waitFor() == 0
    }.getOrDefault(false)

    fun open(ctx: Context, env: BuildEnvironment, cwd: File? = null, shell: TermShell? = null, first: String? = null): TermTab {
        val st = Prefs(ctx).term
        val sh = shell ?: if (st.shell == "termux") TermShell.TERMUX else TermShell.ANDROID
        applySettings(ctx, env, st)
        val dir = ((if (st.startInProject) cwd else null)?.takeIf { it.isDirectory } ?: env.homeDir()).path
        val client = HubClient(ctx.applicationContext)
        val envp = environment(ctx, env, sh, st)
        val session = when (sh) {
            TermShell.ANDROID -> TerminalSession("/system/bin/sh", dir, arrayOf("sh"), envp, 4000, client)
            // su -c "cd … && exec bash -l": the environment is passed through `env`, because su resets most of it.
            TermShell.TERMUX -> TerminalSession(
                "su", dir,
                arrayOf("su", "-c", "cd '$dir' && exec env ${envp.joinToString(" ") { "'" + it.replace("'", "'\\''") + "'" }} $TERMUX_BASH -l"),
                envp, 4000, client,
            )
        }
        val tab = TermTab(nextId++, if (sh == TermShell.TERMUX) "termux" else "sh", session)
        tabs += tab
        active = tabs.lastIndex
        // The command is typed into the shell once it is up; the person sees it run and can stop it with Ctrl+C.
        if (first != null) pendingFirst[tab.id] = first
        syncKeepAlive(ctx)
        return tab
    }

    private val pendingFirst = HashMap<Int, String>()
    private var appContext: Context? = null

    /** A running shell holds the process (and any install typed into it) alive in the background. */
    fun syncKeepAlive(ctx: Context) {
        appContext = ctx.applicationContext
        val running = tabs.count { !it.finished }
        if (running > 0 && Prefs(ctx).term.keepRunning) KeepAlive.update(ctx, "terminal", "Terminal · $running session" + if (running > 1) "s" else "")
        else KeepAlive.end(ctx, "terminal")
    }

    /** Called by the view once the emulator exists, so typed input is not lost before the shell is ready. */
    fun flushFirst(tab: TermTab) {
        val c = pendingFirst.remove(tab.id) ?: return
        tab.session.write(c + "\n")
    }

    fun close(i: Int) {
        val t = tabs.getOrNull(i) ?: return
        t.session.finishIfRunning()
        tabs.removeAt(i)
        appContext?.let { syncKeepAlive(it) }
        active = if (tabs.isEmpty()) 0 else active.coerceIn(0, tabs.lastIndex).let { if (i < active) active - 1 else it }
    }

    fun current(): TermTab? = tabs.getOrNull(active)
    fun send(text: String) { current()?.takeIf { !it.finished }?.session?.write(text) }
    fun sendCode(cp: Int) { current()?.takeIf { !it.finished }?.session?.writeCodePoint(false, cp) }
    fun key(code: Int) { view?.handleKeyCode(code, 0) }
    fun stop() { current()?.session?.writeCodePoint(false, 3) } // Ctrl+C

    fun paste(ctx: Context) {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: return
        current()?.session?.emulator?.paste(t)
    }

    fun copyScreen(ctx: Context): Boolean {
        val s = current()?.session?.emulator?.screen ?: return false
        val text = s.transcriptTextWithoutJoinedLines?.trim() ?: return false
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("terminal", text))
        return true
    }

    // ------------------------------------------------------------------ clients

    private class HubClient(val ctx: Context) : TerminalSessionClient {
        private fun tab(s: TerminalSession?) = tabs.firstOrNull { it.session === s }
        override fun onTextChanged(changedSession: TerminalSession) { view?.onScreenUpdated() }
        override fun onTitleChanged(changedSession: TerminalSession) { tab(changedSession)?.title = changedSession.title?.takeIf { it.isNotBlank() }?.take(18) ?: "sh" }
        override fun onSessionFinished(finishedSession: TerminalSession) {
            tab(finishedSession)?.let { it.finished = true; it.exitStatus = finishedSession.exitStatus }
            syncKeepAlive(ctx)
            view?.onScreenUpdated()
        }
        override fun onCopyTextToClipboard(session: TerminalSession, text: String) {
            (ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("terminal", text))
        }
        override fun onPasteTextFromClipboard(session: TerminalSession?) {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val t = cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString() ?: return
            session?.emulator?.paste(t)
        }
        override fun onBell(session: TerminalSession) {}
        override fun onColorsChanged(session: TerminalSession) { view?.onScreenUpdated() }
        override fun onTerminalCursorStateChange(state: Boolean) {}
        override fun getTerminalCursorStyle(): Int? = cursorStyle
        override fun logError(tag: String, message: String) { Log.e(tag, message) }
        override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
        override fun logInfo(tag: String, message: String) { Log.i(tag, message) }
        override fun logDebug(tag: String, message: String) { Log.d(tag, message) }
        override fun logVerbose(tag: String, message: String) { Log.v(tag, message) }
        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) { Log.e(tag, message, e) }
        override fun logStackTrace(tag: String, e: Exception) { Log.e(tag, "terminal", e) }
    }

    /** Touch and key behaviour of the view: CTRL/ALT come from the extra-key row, pinch zooms the text. */
    class ViewClient(private val onZoom: (Float) -> Float, private val onTap: () -> Unit) : TerminalViewClient {
        override fun onScale(scale: Float): Float = onZoom(scale)
        override fun onSingleTapUp(e: MotionEvent) { onTap() }
        override fun shouldBackButtonBeMappedToEscape() = false
        override fun shouldEnforceCharBasedInput() = true
        override fun shouldUseCtrlSpaceWorkaround() = false
        override fun isTerminalViewSelected() = true
        override fun copyModeChanged(copyMode: Boolean) {}
        override fun onKeyDown(keyCode: Int, e: KeyEvent, session: TerminalSession): Boolean = false
        override fun onKeyUp(keyCode: Int, e: KeyEvent): Boolean = false
        override fun onLongPress(event: MotionEvent): Boolean = false
        override fun readControlKey(): Boolean = ctrl
        override fun readAltKey(): Boolean = alt
        override fun readShiftKey(): Boolean = false
        override fun readFnKey(): Boolean = false
        /** One key press uses the sticky CTRL/ALT, then they release (like a phone keyboard's shift). */
        override fun onCodePoint(codePoint: Int, ctrlDown: Boolean, session: TerminalSession): Boolean {
            if (ctrl) ctrl = false
            if (alt) alt = false
            return false
        }
        override fun onEmulatorSet() { current()?.let { flushFirst(it) } }
        override fun logError(tag: String, message: String) { Log.e(tag, message) }
        override fun logWarn(tag: String, message: String) { Log.w(tag, message) }
        override fun logInfo(tag: String, message: String) { Log.i(tag, message) }
        override fun logDebug(tag: String, message: String) { Log.d(tag, message) }
        override fun logVerbose(tag: String, message: String) { Log.v(tag, message) }
        override fun logStackTraceWithMessage(tag: String, message: String, e: Exception) { Log.e(tag, message, e) }
        override fun logStackTrace(tag: String, e: Exception) { Log.e(tag, "terminal", e) }
    }
}
