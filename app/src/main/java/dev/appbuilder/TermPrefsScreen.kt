package dev.appbuilder

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val STYLE_LABELS = mapOf("minimal" to "Minimal", "compact" to "Compact", "classic" to "Classic", "twoline" to "Two lines", "plain" to "Folder only")
private val STYLE_HINTS = mapOf(
    "minimal" to "Only the symbol", "compact" to "name:folder symbol", "classic" to "Name, folder, Git branch, symbol",
    "twoline" to "Info on one line, symbol below", "plain" to "Folder and symbol, no name",
)

/** How the terminal looks and starts: prompt (name, style, symbol), appearance, and session. Nothing applies until Save. */
@Composable
fun TermPrefsScreen(prefs: Prefs, env: BuildEnvironment, onBack: () -> Unit) {
    val p = LocalPalette.current
    val ctx = LocalContext.current
    var d by remember { mutableStateOf(prefs.term) }
    var sheet by remember { mutableStateOf<String?>(null) }
    val theme = TermThemes.byId(d.theme)

    Column(Modifier.fillMaxSize()) {
        TopBar("Terminal settings", onBack = onBack)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Preview(d, theme)

            Head("Prompt")
            Group {
                PickRow(I.terminal, "Name", d.name) { sheet = "name" }
                PickRow(I.indent, "Style", STYLE_LABELS[d.style] ?: d.style) { sheet = "style" }
                PickRow(I.code, "Symbol", d.symbol) { sheet = "symbol" }
                SwitchRow(I.folder, "Show full path", d.fullPath) { d = d.copy(fullPath = it) }
                SwitchRow(I.branch, "Show Git branch", d.showGit, last = true) { d = d.copy(showGit = it) }
            }

            Head("Appearance")
            Group {
                PickRow(I.sun, "Theme", theme.label) { sheet = "theme" }
                StepRow(I.tabs, "Font size", d.fontSp, { d = d.copy(fontSp = (d.fontSp - 1).coerceAtLeast(8)) }, { d = d.copy(fontSp = (d.fontSp + 1).coerceAtMost(28)) })
                PickRow(I.tab, "Cursor", cursorLabel(d.cursor)) { sheet = "cursor" }
                SwitchRow(I.eye, "Blinking cursor", d.blink, last = true) { d = d.copy(blink = it) }
            }

            Head("Session")
            Group {
                PickRow(I.folder, "Start in", if (d.startInProject) "Project folder" else "Home") { sheet = "start" }
                PickRow(I.terminal, "Shell", if (d.shell == "termux") "Termux bash (root)" else "Android sh") { sheet = "shell" }
                SwitchRow(I.bolt, "Quick commands", d.quickRow) { d = d.copy(quickRow = it) }
                SwitchRow(I.refresh, "Keep sessions running", d.keepRunning, last = true) { d = d.copy(keepRunning = it) }
            }
            Spacer(Modifier.height(4.dp))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Btn("Reset", { d = TermSettings() }, Modifier.weight(1f), solid = false)
            Btn("Save", {
                prefs.term = d
                TerminalHub.applySettings(ctx, env, d)
                Toast.makeText(ctx, tr("Saved. New sessions use the new prompt."), Toast.LENGTH_SHORT).show()
                onBack()
            }, Modifier.weight(1f), accent = true)
        }
    }

    when (sheet) {
        "name" -> NameSheet(d.name, { sheet = null }) { d = d.copy(name = it); sheet = null }
        "style" -> OptionSheet("Style", TermSettings.styles, d.style, { STYLE_LABELS[it] ?: it }, { STYLE_HINTS[it] }, { sheet = null }) { d = d.copy(style = it); sheet = null }
        "symbol" -> OptionSheet("Symbol", TermSettings.symbols, d.symbol, { it }, { null }, { sheet = null }, mono = true) { d = d.copy(symbol = it); sheet = null }
        "theme" -> OptionSheet("Theme", TermThemes.all.map { it.id }, d.theme, { TermThemes.byId(it).label }, { null }, { sheet = null }, swatch = { TermThemes.byId(it) }) { d = d.copy(theme = it); sheet = null }
        "cursor" -> OptionSheet("Cursor", TermSettings.cursors, d.cursor, { cursorLabel(it) }, { null }, { sheet = null }) { d = d.copy(cursor = it); sheet = null }
        "start" -> OptionSheet("Start in", listOf("project", "home"), if (d.startInProject) "project" else "home", { if (it == "project") "Project folder" else "Home" }, { if (it == "project") "Opens in the project you came from" else "Always starts in the app's home folder" }, { sheet = null }) { d = d.copy(startInProject = it == "project"); sheet = null }
        "shell" -> OptionSheet("Shell", listOf("sh", "termux"), d.shell, { if (it == "termux") "Termux bash (root)" else "Android sh" }, { if (it == "termux") "Needs Termux and root. Has python, git and more" else "Works everywhere, with the tools App Builder installs" }, { sheet = null }) { d = d.copy(shell = it); sheet = null }
    }
}

private fun cursorLabel(c: String) = when (c) { "bar" -> "Bar"; "underline" -> "Underline"; else -> "Block" }

@Composable
private fun Head(text: String) {
    Txt(text, T.secondary.copy(fontWeight = FontWeight.Bold), LocalPalette.current.secondary, Modifier.padding(start = 8.dp, top = 8.dp))
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().card(), content = content)
}

@Composable
private fun Tile(icon: String) {
    val p = LocalPalette.current
    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(p.surface), contentAlignment = Alignment.Center) { Ico(icon, size = 20.dp) }
}

@Composable
private fun PickRow(icon: String, label: String, value: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap(onClick, label).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(icon)
        Spacer(Modifier.width(14.dp))
        Txt(label, T.body, p.ink, Modifier.weight(1f))
        Txt(value, T.body, p.secondary, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Ico(I.chevron, tint = p.secondary, size = 18.dp)
    }
    Divider(Modifier.padding(start = 70.dp))
}

@Composable
private fun SwitchRow(icon: String, label: String, on: Boolean, last: Boolean = false, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap({ onChange(!on) }, label).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(icon)
        Spacer(Modifier.width(14.dp))
        Txt(label, T.body, p.ink, Modifier.weight(1f))
        // Flat switch: a pill with a round knob, solid colors only.
        Box(Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(if (on) p.accent else p.surface).padding(3.dp)) {
            Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(24.dp).clip(CircleShape).background(if (on) Color(0xFF14171C) else p.secondary))
        }
    }
    if (!last) Divider(Modifier.padding(start = 70.dp))
}

@Composable
private fun StepRow(icon: String, label: String, value: Int, minus: () -> Unit, plus: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Tile(icon)
        Spacer(Modifier.width(14.dp))
        Txt(label, T.body, p.ink, Modifier.weight(1f))
        IconBtn(I.minus, "Smaller", minus)
        Txt("$value", T.section, p.ink, Modifier.width(40.dp).wrapContentWidth(Alignment.CenterHorizontally))
        IconBtn(I.plus, "Larger", plus)
    }
    Divider(Modifier.padding(start = 70.dp))
}

/** A copy of the terminal in the chosen theme, so every change is visible before saving. */
@Composable
private fun Preview(d: TermSettings, t: TermTheme) {
    val lines = TerminalStyle.preview(d, t)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontSize = d.fontSp.sp, lineHeight = (d.fontSp * 1.45f).sp)
    fun seg(s: PromptSeg): AnnotatedString = buildAnnotatedString {
        withStyle(SpanStyle(color = termColor(s.color), fontWeight = if (s.bold) FontWeight.Bold else FontWeight.Normal)) { append(s.text) }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(termColor(t.bg)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(buildAnnotatedString {
            withStyle(SpanStyle(color = termColor(t.ansi[8]))) { append("# ab help\n") }
            withStyle(SpanStyle(color = termColor(t.ansi[2]))) { append("✓ ") }
            withStyle(SpanStyle(color = termColor(t.fg))) { append("Gradle 8.7 ready") }
        }, style = mono)
        BasicText(buildAnnotatedString {
            lines.forEachIndexed { i, l ->
                if (i > 0) append("\n")
                l.forEach { append(seg(it)) }
            }
            // The cursor, drawn as the chosen shape with the character cells of the mono font.
            withStyle(SpanStyle(color = termColor(t.cursor))) { append(when (d.cursor) { "bar" -> "▏"; "underline" -> "▁"; else -> "█" }) }
        }, style = mono)
    }
}

@Composable
private fun NameSheet(current: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    var v by remember { mutableStateOf(current) }
    val err = TermSettings.validateName(v)
    Sheet(onClose) {
        Txt("Prompt name", T.section, modifier = Modifier.padding(20.dp))
        Column(Modifier.padding(horizontal = 20.dp)) {
            Field("Name", v, { v = it.take(20) }, mono = true, error = err)
            Spacer(Modifier.height(8.dp))
            Txt("Shown at the start of the prompt, up to 20 letters, numbers, - or _.", T.secondary, LocalPalette.current.secondary)
            Spacer(Modifier.height(16.dp))
            Btn("Save", { onSave(v) }, Modifier.fillMaxWidth(), accent = true, enabled = err == null)
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OptionSheet(
    title: String, options: List<String>, selected: String, label: (String) -> String, hint: (String) -> String?,
    onClose: () -> Unit, mono: Boolean = false, swatch: ((String) -> TermTheme)? = null, onPick: (String) -> Unit,
) {
    val p = LocalPalette.current
    Sheet(onClose) {
        Txt(title, T.section, modifier = Modifier.padding(20.dp))
        Column(Modifier.verticalScroll(rememberScrollState())) {
            options.forEach { o ->
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap({ onPick(o) }, label(o)).padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (swatch != null) {
                        val t = swatch(o)
                        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(termColor(t.bg)).padding(horizontal = 8.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(t.accent, t.dir, t.branch, t.err).forEach { Box(Modifier.size(10.dp).clip(CircleShape).background(termColor(it))) }
                        }
                        Spacer(Modifier.width(14.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        Txt(label(o), if (mono) T.code.copy(fontSize = 18.sp) else T.body, p.ink)
                        hint(o)?.let { Txt(it, T.secondary, p.secondary) }
                    }
                    if (o == selected) Ico(I.check, tint = p.ink, size = 20.dp)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}
