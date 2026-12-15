package dev.appbuilder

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun clockOf(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%d:%02d".format(s / 60, s % 60) }

/** What the history filter chips show. */
internal fun historyFilter(items: List<HistoryItem>, filter: String): List<HistoryItem> = when (filter) {
    "Succeeded" -> items.filter { it.result == "success" }
    "Failed" -> items.filter { it.result != "success" }
    else -> items
}

/**
 * The Build tab: what is building now, whether the build tools are ready, and the history of every project.
 * The tools (JDK, Gradle, SDK, backup) open from the environment card, so Toolchain is no longer a tab of its own.
 */
@Composable
fun BuildTab(
    projects: List<Project>, env: BuildEnvironment,
    onOpenRunning: (Project) -> Unit, onEnv: () -> Unit, onOpen: (HistoryItem) -> Unit,
) {
    val p = LocalPalette.current
    val build by BuildManager.state.collectAsState()
    val history = remember(projects, build.running, build.result) { History.read(projects) }
    var filter by remember { mutableStateOf("All") }
    val shown = historyFilter(history, filter)
    val ready by produceState<Boolean?>(null, build.running) { value = withContext(Dispatchers.IO) { runCatching { env.components().all { env.installed(it) } }.getOrDefault(false) } }
    val running = if (build.running) projects.firstOrNull { it.name == build.project } else null
    GlassScaffold(header = {
        Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 12.dp)) {
            Txt("Build", T.title.copy(fontSize = 24.sp, lineHeight = 28.sp))
            Txt("All builds from all projects", T.secondary, p.secondary)
        }
    }) { pad ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding(), bottom = 140.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (running != null) item {
                val ink = Color(0xFF14171C)
                val stepNow = if (build.flutter || build.remote) build.step else BuildSteps.current(build.log)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.accent).tap({ onOpenRunning(running) }, "Open the build of ${running.name}").padding(20.dp)) {
                    Txt("Building now", T.label, ink.copy(alpha = 0.65f))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Txt("${(build.progress.coerceIn(0f, 1f) * 100).toInt()}%", T.title.copy(fontSize = 56.sp, lineHeight = 60.sp), ink)
                        Spacer(Modifier.weight(1f))
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 8.dp)) {
                            Txt(running.name, T.section, ink, maxLines = 1)
                            Txt("${build.variant} · " + tr("Step") + " ${stepNow + 1} " + tr("of") + " 5", T.secondary, ink.copy(alpha = 0.7f), maxLines = 1)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        repeat(5) { i -> Box(Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (i <= stepNow) ink else ink.copy(alpha = 0.2f))) }
                    }
                    Txt(build.task.ifEmpty { "Starting Gradle" }, T.code, ink.copy(alpha = 0.7f), Modifier.padding(top = 10.dp), maxLines = 1)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().card().tap(onEnv, "Build environment").padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(if (ready == false) p.error.copy(alpha = 0.15f) else p.success.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Ico(if (ready == false) I.alert else I.check, tint = if (ready == false) p.error else p.success, size = 20.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt("Build environment", T.body.copy(fontWeight = FontWeight.Bold))
                        Txt(when (ready) { null -> "Checking…"; true -> "Ready to build · JDK, Gradle, SDK"; else -> "Some tools are missing" }, T.secondary.copy(fontSize = 13.sp), p.secondary)
                    }
                    Txt("Manage", T.button.copy(fontSize = 14.sp), p.ink)
                }
            }
            item {
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All" to history.size, "Succeeded" to history.count { it.result == "success" }, "Failed" to history.count { it.result != "success" }).forEach { (f, n) ->
                        FilterChip(tr(f) + " · $n", filter == f) { filter = f }
                    }
                }
            }
            if (shown.isEmpty()) item { Txt("No builds yet. Open a project and tap Build.", T.body, p.secondary, Modifier.padding(8.dp)) }
            items(shown) { h ->
                val ok = h.result == "success"
                Row(Modifier.fillMaxWidth().card().tap({ onOpen(h) }, "Open build of ${h.project.name}").padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background((if (ok) p.success else p.error).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Ico(if (ok) I.check else I.close, tint = if (ok) p.success else p.error, size = 18.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Txt(h.project.name, T.body.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                        Txt("${h.variant} · " + when (h.result) { "success" -> tr("Build successful"); "cancelled" -> tr("Cancelled"); else -> tr("Build failed") }, T.secondary.copy(fontSize = 13.sp), p.secondary, maxLines = 1)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Txt(clockOf(h.durationMs), T.code.copy(fontSize = 12.sp), p.secondary)
                        Txt(timeAgo(h.at), T.secondary.copy(fontSize = 12.sp), p.secondary)
                    }
                }
            }
        }
    }
}
