package dev.appbuilder

import android.content.Context
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.termux.view.TerminalView

/**
 * In-app terminal (Termux's emulator and view libraries). Besides a normal shell it has the `ab` command
 * for installing the JDK, Gradle and Android SDK packages; the older tap-to-install screens stay available.
 */
/** The terminal ground is the theme's own background, so there is no panel edge between screen and emulator. */
fun termColor(rgb: Int) = Color(0xFF000000.toInt() or rgb)

@Composable
fun TerminalScreen(env: BuildEnvironment, project: Project?, command: String?, onBack: () -> Unit, onOpenSdk: () -> Unit, onSettings: () -> Unit = {}) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    val st = remember { Prefs(ctx).term }
    val theme = TermThemes.byId(st.theme)
    val TERM_BG = termColor(theme.bg)
    val density = LocalDensity.current
    var menu by remember { mutableStateOf(false) }
    var newMenu by remember { mutableStateOf(false) }
    var install by remember { mutableStateOf(false) }
    var fontSp by rememberSaveable { mutableIntStateOf(st.fontSp) }
    val cur = TerminalHub.current()
    val active = TerminalHub.active

    LaunchedEffect(Unit) {
        val live = TerminalHub.current()?.takeIf { !it.finished }
        if (live == null) TerminalHub.open(ctx, env, project?.dir, first = command)
        else if (command != null) TerminalHub.send(command + "\n")
    }

    Column(Modifier.fillMaxSize().background(TERM_BG)) {
        TopBar("Terminal", (project?.name ?: "App Builder") + " · " + (cur?.title ?: "sh"), onBack = onBack) {
            IconBtn(I.download, "Install tools", { install = true })
            IconBtn(I.copy, "Copy output", {
                Toast.makeText(ctx, tr(if (TerminalHub.copyScreen(ctx)) "Output copied" else "Nothing to copy"), Toast.LENGTH_SHORT).show()
            })
            IconBtn(I.more, "More", { menu = true })
        }
        TermTabs(TerminalHub.tabs, active, { TerminalHub.active = it }, { TerminalHub.close(it) }, { newMenu = true })

        Box(Modifier.weight(1f).fillMaxWidth().background(TERM_BG)) {
            AndroidView(
                modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 6.dp),
                factory = { c ->
                    TerminalView(c, null).apply {
                        val view = this
                        var size = fontSp
                        fun px() = (size * density.density * 1.0f).toInt()
                        setTerminalViewClient(TerminalHub.ViewClient(
                            onZoom = { s ->
                                if (s > 1.1f) { size = (size + 1).coerceAtMost(30); view.setTextSize(px()); 1f }
                                else if (s < 0.9f) { size = (size - 1).coerceAtLeast(8); view.setTextSize(px()); 1f }
                                else s
                            },
                            onTap = {
                                view.requestFocus()
                                (c.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).showSoftInput(view, InputMethodManager.SHOW_IMPLICIT)
                            },
                        ))
                        isFocusable = true; isFocusableInTouchMode = true
                        setTextSize(px())
                        setTerminalCursorBlinkerRate(if (st.blink) 600 else 0)
                        setTerminalCursorBlinkerState(true, true)
                        TerminalHub.view = this
                    }
                },
                update = { v ->
                    TerminalHub.view = v
                    val s = cur?.session
                    if (s != null && v.currentSession !== s) v.attachSession(s)
                    v.setTextSize((fontSp * density.density).toInt())
                    v.onScreenUpdated()
                },
                onRelease = { if (TerminalHub.view === it) TerminalHub.view = null },
            )
        }

        Row(Modifier.fillMaxWidth().height(32.dp).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            val t = cur
            val dot = when { t == null -> p.border; t.finished && t.exitStatus != 0 -> p.error; t.finished -> p.secondary; else -> p.success }
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(8.dp))
            Txt(when { t == null -> "No session"; t.finished -> "Finished (exit ${t.exitStatus})"; else -> "Running" }, T.caption, p.secondary)
            Spacer(Modifier.weight(1f))
            Txt("ab help", T.code.copy(fontSize = 11.sp), p.secondary)
        }
        if (st.quickRow) QuickRow()
        ExtraKeys()
    }

    if (newMenu) Sheet({ newMenu = false }) {
        Txt("New session", T.section, modifier = Modifier.padding(20.dp))
        SheetItem("Android shell", icon = I.terminal) { newMenu = false; TerminalHub.open(ctx, env, project?.dir) }
        SheetItem("Termux shell (needs Termux and root)", icon = I.terminal) { newMenu = false; TerminalHub.open(ctx, env, project?.dir, TermShell.TERMUX) }
    }
    if (menu) Sheet({ menu = false }) {
        Txt("Terminal", T.section, modifier = Modifier.padding(20.dp))
        SheetItem("New session", icon = I.plus) { menu = false; newMenu = true }
        SheetItem("Install tools", icon = I.download) { menu = false; install = true }
        SheetItem("Terminal settings", icon = I.sliders) { menu = false; onSettings() }
        SheetItem("Paste", icon = I.paste) { menu = false; TerminalHub.paste(ctx) }
        SheetItem("Larger text", icon = I.plus) { fontSp = (fontSp + 1).coerceAtMost(30) }
        SheetItem("Smaller text", icon = I.minus) { fontSp = (fontSp - 1).coerceAtLeast(8) }
        SheetItem("Older install method (SDK screen)", icon = I.cube) { menu = false; onOpenSdk() }
        if (cur != null) SheetItem("Close session", danger = true, icon = I.close) { menu = false; TerminalHub.close(TerminalHub.active) }
    }
    if (install) InstallSheet(
        onRun = { c -> install = false; TerminalHub.send(c + "\n") },
        onLegacy = { install = false; onOpenSdk() },
        onClose = { install = false },
    )
}

@Composable
private fun TermTabs(tabs: List<TermTab>, active: Int, onSelect: (Int) -> Unit, onClose: (Int) -> Unit, onNew: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tabs.forEachIndexed { i, t ->
                val on = i == active
                Row(
                    Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(if (on) p.ink else p.surface).tap({ onSelect(i) }, t.title).padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (t.finished) p.secondary else if (on) p.accent else p.success))
                    Spacer(Modifier.width(8.dp))
                    Txt(t.title, T.secondary.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), if (on) p.onInk else p.ink, maxLines = 1)
                    Box(Modifier.size(36.dp).tap({ onClose(i) }, "Close session"), contentAlignment = Alignment.Center) { Ico(I.close, tint = if (on) p.onInk else p.secondary, size = 14.dp) }
                }
            }
        }
        IconBtn(I.plus, "New session", onNew)
    }
}

/** One-tap commands above the keys. The folder-changing ones are typed and run in the current session. */
@Composable
private fun QuickRow() {
    val p = LocalPalette.current
    val cmds = listOf("ls", "ls -la", "cd ..", "pwd", "git status", "git log --oneline -5", "ab help", "clear")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        cmds.forEach { c ->
            Box(Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(p.surface).tap({ TerminalHub.send(c + "\n") }, c).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Txt(c, T.code.copy(fontSize = 12.sp), p.ink, maxLines = 1)
            }
        }
    }
}

@Composable
private fun ExtraKeys() {
    val p = LocalPalette.current
    @Composable fun RowScope.K(label: String? = null, icon: String? = null, on: Boolean = false, tint: Color? = null, desc: String = label ?: "", act: () -> Unit) {
        Box(
            Modifier.weight(1f).padding(horizontal = 3.dp).height(44.dp).clip(RoundedCornerShape(12.dp)).background(if (on) p.accent else p.surface).tap(act, desc),
            contentAlignment = Alignment.Center,
        ) {
            val c = if (on) Color(0xFF14171C) else tint ?: p.ink
            if (icon != null) Ico(icon, tint = c, size = 20.dp) else Txt(label ?: "", T.code.copy(fontSize = 13.sp), c)
        }
    }
    Column(Modifier.padding(horizontal = 9.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            K("ESC") { TerminalHub.sendCode(27) }
            K(icon = I.tab, desc = "Tab") { TerminalHub.sendCode(9) }
            K("CTRL", on = TerminalHub.ctrl) { TerminalHub.ctrl = !TerminalHub.ctrl }
            K("ALT", on = TerminalHub.alt) { TerminalHub.alt = !TerminalHub.alt }
            K(icon = I.arrowUp, desc = "Up") { TerminalHub.key(KeyEvent.KEYCODE_DPAD_UP) }
            K(icon = I.arrowDown, desc = "Down") { TerminalHub.key(KeyEvent.KEYCODE_DPAD_DOWN) }
            K(icon = I.arrowLeft, desc = "Left") { TerminalHub.key(KeyEvent.KEYCODE_DPAD_LEFT) }
            K(icon = I.arrowRight, desc = "Right") { TerminalHub.key(KeyEvent.KEYCODE_DPAD_RIGHT) }
        }
        val ctx = LocalContext.current
        Row(Modifier.fillMaxWidth()) {
            listOf("|", "/", "-", "~", "&", "*").forEach { s -> K(s) { TerminalHub.send(s) } }
            K(icon = I.paste, desc = "Paste") { TerminalHub.paste(ctx) }
            K(icon = I.stop, desc = "Stop process", tint = p.error) { TerminalHub.stop() }
        }
    }
}

/** Builds `ab …` commands for the person and types them into the terminal. Nothing runs until they tap. */
@Composable
private fun InstallSheet(onRun: (String) -> Unit, onLegacy: () -> Unit, onClose: () -> Unit) {
    val p = LocalPalette.current
    val kinds = listOf("JDK", "Gradle", "Platform", "Build-Tools", "aapt2")
    var kind by remember { mutableStateOf("Gradle") }
    val defaults = mapOf("JDK" to "21", "aapt2" to "", "Gradle" to Toolchain.TESTED_GRADLE, "Platform" to Toolchain.TESTED_API.toString(), "Build-Tools" to "${Toolchain.TESTED_API}.0.0")
    var version by remember { mutableStateOf(defaults.getValue("Gradle")) }
    val word = mapOf("JDK" to "jdk", "Gradle" to "gradle", "Platform" to "platform", "Build-Tools" to "buildtools", "aapt2" to "aapt2").getValue(kind)
    val v = version.trim()
    val validVersion = kind == "aapt2" || (kind == "JDK" && (v.isEmpty() || v.startsWith("github://") || v.startsWith("https://"))) || Regex("^\\d+(\\.\\d+)*$").matches(v)
    Sheet(onClose, tall = false) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Txt("Install tools", T.section, modifier = Modifier.padding(20.dp))
            Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Segmented(kinds, kind, { kind = it; version = defaults.getValue(it) })
                if (kind != "aapt2") Field(if (kind == "JDK") "Version (17, 21, 25) or download URL" else "Version", version, { version = it.trim() }, mono = true)
                Txt("Command", T.secondary, p.secondary)
                Box(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(p.bg).padding(12.dp)) {
                    Txt("ab install $word" + if (v.isNotEmpty()) " $v" else "", T.code, p.ink)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (kind != "aapt2") Btn("List versions", { onRun("ab list $word") }, Modifier.weight(1f), solid = false)
                    Btn("Install", { onRun("ab install $word" + if (v.isNotEmpty()) " $v" else "") }, Modifier.weight(1f), icon = I.download, accent = true, enabled = validVersion)
                }
                if (kind == "Platform" || kind == "Build-Tools") Txt("SDK packages need the Android SDK license: run it once.", T.secondary, p.secondary)
            }
            Spacer(Modifier.height(8.dp))
            Divider()
            SheetItem("Accept Android SDK license", icon = I.check) { onRun("ab licenses") }
            SheetItem("Show what is installed", icon = I.terminal) { onRun("ab status") }
            SheetItem("Terminal could not install? Use the older method", icon = I.cube) { onLegacy() }
        }
    }
}
