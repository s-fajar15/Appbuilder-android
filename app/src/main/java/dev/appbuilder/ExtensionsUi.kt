package dev.appbuilder

import androidx.compose.foundation.background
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/** The editor's colours: the app's dark palette, or the colours of the installed theme extension. */
fun themedPalette(t: ThemeDef?): Palette {
    val b = if (t == null || t.dark) DarkPalette else LightPalette
    if (t == null) return b
    return Palette(
        dark = t.dark, bg = Color(t.bg), surface = Color(t.surface), ink = Color(t.ink), onInk = b.onInk, secondary = Color(t.secondary),
        border = Color(t.surface), accent = b.accent, success = b.success, error = b.error,
        keyword = Color(t.keyword), type = Color(t.type), string = Color(t.string), comment = Color(t.comment), card = Color(t.card),
        okBg = b.okBg, okFg = b.okFg, badBg = b.badBg, badFg = b.badFg,
    )
}

/** The panels of the side bar, like the activity bar of VS Code. */
enum class Panel { EXPLORER, SEARCH, EXTENSIONS }

/** The narrow icon column on the left of the side bar. */
@Composable
fun ActivityRail(selected: Panel, onSelect: (Panel) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val items = listOf(Triple(Panel.EXPLORER, I.folder, ExtMsg.EXPLORER), Triple(Panel.SEARCH, I.search, ExtMsg.SEARCH), Triple(Panel.EXTENSIONS, I.puzzle, ExtMsg.TITLE))
    Column(modifier.width(56.dp).fillMaxHeight().background(p.bg), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(8.dp))
        items.forEach { (panel, icon, label) ->
            val on = panel == selected
            Box(Modifier.size(56.dp).tap({ onSelect(panel) }, label), contentAlignment = Alignment.Center) {
                if (on) Box(Modifier.align(Alignment.CenterStart).width(3.dp).height(28.dp).clip(RoundedCornerShape(2.dp)).background(p.accent))
                Ico(icon, tint = if (on) p.ink else p.secondary, size = 24.dp)
            }
        }
    }
}

private fun kindTint(k: ExtKind): Color = when (k) {
    ExtKind.THEME -> Color(0xFFB07CFF)
    ExtKind.TOOL -> Color(0xFF5CB8FF)
    ExtKind.SNIPPETS -> Color(0xFF6FD08C)
}

/** The extensions panel: Installed and Browse, one card per extension with an Install or Uninstall button. */
@Composable
fun ExtensionsPanel(installed: Set<String>, onToggle: (String) -> Unit, modifier: Modifier = Modifier, startOnBrowse: Boolean = false) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(if (startOnBrowse || installed.isEmpty()) ExtMsg.BROWSE else ExtMsg.INSTALLED) }
    val base = if (tab == ExtMsg.INSTALLED) Extensions.catalog.filter { it.id in installed } else Extensions.catalog.filter { it.id !in installed }
    val list = Extensions.filter(base.map { it }, query)
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Txt(ExtMsg.TITLE, T.section.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(top = 12.dp, bottom = 10.dp))
            Segmented(listOf(ExtMsg.INSTALLED, ExtMsg.BROWSE), tab, { tab = it })
            Spacer(Modifier.height(10.dp))
            Field(ExtMsg.SEARCH_HINT, query, { query = it })
            Spacer(Modifier.height(8.dp))
        }
        if (list.isEmpty()) Txt(if (query.isNotBlank()) ExtMsg.NO_MATCH else if (tab == ExtMsg.INSTALLED) ExtMsg.NONE_INSTALLED else ExtMsg.NO_MATCH, T.body, p.secondary, Modifier.padding(16.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(list, key = { it.id }) { e ->
                val on = e.id in installed
                val tint = kindTint(e.kind)
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.surface).padding(12.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(tint.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Txt(e.name.first().uppercase(), T.section.copy(fontWeight = FontWeight.Bold), tint)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(e.name, T.body.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        Row(Modifier.padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SoftTag(e.kind.label)
                            if (on && Extensions.themes.containsKey(e.id)) SoftTag(ExtMsg.ACTIVE_THEME, p.success)
                        }
                        Txt(e.desc, T.secondary.copy(fontSize = 13.sp), p.secondary, maxLines = 3)
                        Spacer(Modifier.height(8.dp))
                        Box(
                            Modifier.heightIn(min = 44.dp).clip(CircleShape).background(if (on) p.bg else p.accent)
                                .tap({ onToggle(e.id) }, (if (on) ExtMsg.UNINSTALL else ExtMsg.INSTALL) + " " + e.name).padding(horizontal = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) { Txt(if (on) ExtMsg.UNINSTALL else ExtMsg.INSTALL, T.button.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), if (on) p.ink else Color(0xFF14171C), maxLines = 1) }
                    }
                }
            }
            item { Txt(ExtMsg.NOTE, T.secondary.copy(fontSize = 12.sp), p.secondary, Modifier.padding(8.dp)) }
        }
    }
}

/** Search the text of every file of the project; tap a hit to open it at that line. */
@Composable
fun SearchPanel(root: File, onOpen: (File, Int) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val hits by produceState<List<Hit>>(emptyList(), query) {
        busy = query.trim().length >= 2
        if (!busy) { value = emptyList(); return@produceState }
        delay(300)
        value = withContext(Dispatchers.IO) { ProjectSearch.search(root, query) }
        busy = false
    }
    Column(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Txt(ExtMsg.SEARCH, T.section.copy(fontWeight = FontWeight.Bold), modifier = Modifier.padding(bottom = 10.dp))
            Field(ExtMsg.SEARCH_FILES, query, { query = it })
        }
        if (busy) Txt(ExtMsg.SEARCHING, T.secondary, p.secondary, Modifier.padding(horizontal = 16.dp))
        else if (query.trim().length >= 2 && hits.isEmpty()) Txt(ExtMsg.NO_RESULTS, T.secondary, p.secondary, Modifier.padding(horizontal = 16.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(hits, key = { it.file.path + ":" + it.line }) { h ->
                Column(Modifier.fillMaxWidth().heightIn(min = 56.dp).tap({ onOpen(h.file, h.line) }, h.file.name).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.Center) {
                    Txt(h.file.relativeTo(root).path + ":" + h.line, T.code.copy(fontSize = 11.sp), p.secondary, maxLines = 1)
                    Txt(h.text, T.code.copy(fontSize = 12.sp), p.ink, maxLines = 2)
                }
            }
        }
    }
}

/** Every command in one list with a filter, like the command palette of VS Code. */
@Composable
fun CommandPalette(commands: List<Command>, onDismiss: () -> Unit) {
    val p = LocalPalette.current
    var q by remember { mutableStateOf("") }
    val shown = commands.filter { q.isBlank() || it.title.contains(q.trim(), true) || it.group.contains(q.trim(), true) }
    Sheet(onDismiss, tall = true) {
        Txt(ExtMsg.PALETTE, T.section.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold), modifier = Modifier.padding(start = 20.dp, top = 16.dp, end = 20.dp))
        Box(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) { Field(ExtMsg.PALETTE_HINT, q, { q = it }) }
        if (shown.isEmpty()) Txt(ExtMsg.NO_COMMANDS, T.body, p.secondary, Modifier.padding(20.dp))
        LazyColumn(Modifier.weight(1f, fill = false)) {
            items(shown, key = { it.group + "/" + it.title }) { c ->
                Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).tap({ onDismiss(); c.run() }, c.title).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Txt(c.title, T.body, modifier = Modifier.weight(1f))
                    SoftTag(c.group)
                }
            }
        }
    }
}
