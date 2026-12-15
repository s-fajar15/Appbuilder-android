package dev.appbuilder

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private fun mmss(ms: Long): String { val s = (ms / 1000).coerceAtLeast(0); return "%02d:%02d".format(s / 60, s % 60) }
private fun secs(ms: Long): String = if (ms < 10_000) "%.1f s".format(ms / 1000.0) else "${ms / 1000} s"

/**
 * What a running build looks like (design v3): a dark hero with the timer, a list of the five steps with the current one
 * in lime, and a short live log. [now] ticks once a second.
 */
@Composable
fun BuildRunning(s: BuildState, now: Long, onViewLog: (() -> Unit)? = null) {
    val p = LocalPalette.current
    val ink = Color(0xFF14171C)
    val lime = Color(0xFFD4FF4F)
    val step = if (s.flutter || s.remote) s.step else BuildSteps.current(s.log)
    val labels = if (s.remote) RemoteSteps.labels else if (s.flutter) FlutterSteps.labels else BuildSteps.labels
    // When each step was first seen, to show how long it took.
    val starts = remember(s.startedAt) { mutableStateMapOf(0 to s.startedAt) }
    LaunchedEffect(step) { for (i in 0..step) if (i !in starts) starts[i] = System.currentTimeMillis() }
    val heap = BuildSteps.heapMb(s.log)
    val pct = (s.progress.coerceIn(0f, 1f) * 100).toInt()

    val stepIdx = step.coerceIn(0, labels.lastIndex)
    val big = if (p.dark) p.accent else p.ink
    val eta = BuildSteps.etaMs(s.progress, now - s.startedAt)
    // Hero: the percentage is the one thing to read from across the room.
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics { contentDescription = "Build progress $pct%" }, verticalAlignment = Alignment.Bottom) {
        Txt("$pct", T.title.copy(fontSize = 120.sp, lineHeight = 112.sp, fontWeight = FontWeight.Bold), big)
        Txt("%", T.title.copy(fontSize = 40.sp), big, Modifier.padding(bottom = 14.dp, start = 2.dp))
        Spacer(Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(bottom = 14.dp)) {
            Txt(mmss(now - s.startedAt), T.section, p.ink)
            Txt(if (eta != null) "About ${mmss(eta)} left" else "Estimating time", T.secondary, p.secondary)
        }
    }
    // Five segments, one per step: done = lime, current = half lime, waiting = tonal.
    Row(Modifier.fillMaxWidth().padding(top = 14.dp, start = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, _ ->
            Box(Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp)).background(
                when { i < step -> p.accent; i == step -> p.accent.copy(alpha = 0.45f); else -> p.surface }))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp, start = 4.dp, end = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { i, l ->
            Txt(tr(l).substringBefore(' '), T.caption.copy(fontSize = 10.sp), if (i <= step) p.ink else p.secondary, Modifier.weight(1f), maxLines = 1)
        }
    }
    Spacer(Modifier.height(18.dp))

    // "Now" card: what is happening this second.
    val nowBg = if (p.dark) Color(0xFFECEEF1) else p.ink
    val nowFg = if (p.dark) Color(0xFF14171C) else Color.White
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(nowBg).padding(20.dp)) {
        Txt(tr("Step") + " ${stepIdx + 1} " + tr("of") + " ${labels.size}", T.label, nowFg.copy(alpha = 0.6f))
        Txt(labels[stepIdx], T.title, nowFg, Modifier.padding(top = 2.dp), maxLines = 1)
        Txt(s.task.ifEmpty { if (s.remote) ActionsMsg.STARTING else if (s.flutter) "Starting Flutter" else "Starting Gradle" }, T.code, nowFg.copy(alpha = 0.7f), Modifier.padding(top = 6.dp), maxLines = 1)
    }
    Spacer(Modifier.height(10.dp))

    // Four numbers that say whether the build is healthy.
    val inStep = now - (starts[stepIdx] ?: s.startedAt)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Metric("Time in this step", secs(inStep), Modifier.weight(1f), lead = true)
        Metric("Gradle memory", if (heap != null) "$heap MB" else "-", Modifier.weight(1f))
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val dl = BuildSteps.downloadCount(s.log)
        Metric(if (dl > 0) "Downloads" else "Tasks", "${if (dl > 0) dl else BuildSteps.taskCount(s.log)}", Modifier.weight(1f))
        Metric("Warnings / errors", "${s.warnings} / ${s.errors.size}", Modifier.weight(1f), bad = s.errors.isNotEmpty())
    }
    Spacer(Modifier.height(18.dp))
    Label("Steps", Modifier.padding(start = 8.dp, bottom = 8.dp))
    Column(Modifier.fillMaxWidth().card().padding(horizontal = 18.dp, vertical = 8.dp)) {
        labels.forEachIndexed { i, label ->
            val done = i < step
            val cur = i == step
            val took = when {
                done -> (starts[i + 1] ?: now) - (starts[i] ?: now)
                cur -> now - (starts[i] ?: now)
                else -> null
            }
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
                StepMark(done, cur)
                Spacer(Modifier.width(14.dp))
                Txt(label, T.body.copy(fontWeight = if (cur) FontWeight.Bold else FontWeight.Normal), if (done || cur) p.ink else p.secondary, Modifier.weight(1f), maxLines = 1)
                if (took != null) Txt(secs(took), T.secondary, p.secondary)
            }
        }
    }
    Spacer(Modifier.height(12.dp))

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xFF14171C)).padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Txt("Live log", T.secondary.copy(fontWeight = FontWeight.Bold), Color(0xFFECEEF1), Modifier.weight(1f))
            if (onViewLog != null) Box(Modifier.heightIn(min = 44.dp).tap(onViewLog, "View all").padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Txt("View all", T.button.copy(fontSize = 13.sp), lime, maxLines = 1)
            }
        }
        var lf by remember { mutableIntStateOf(0) }
        Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("All", "Warnings", "Errors").forEachIndexed { i, label ->
                Box(Modifier.heightIn(min = 36.dp).clip(RoundedCornerShape(18.dp)).background(if (lf == i) lime else Color(0xFF23272D)).tap({ lf = i }, label).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                    Txt(label, T.caption.copy(fontSize = 12.sp), if (lf == i) Color(0xFF14171C) else Color(0xFFECEEF1), maxLines = 1)
                }
            }
        }
        val lines = if (s.flutter) BuildSteps.filterLog(FlutterSteps.tail(s.log), lf) else BuildSteps.filterLog(BuildSteps.tail(s.log, 400), lf).takeLast(6)
        if (lines.isEmpty()) Txt(if (lf == 0) "No log yet." else "Nothing matches this filter.", T.code.copy(fontSize = 12.sp), Color(0xFF9AA3AF))
        lines.forEachIndexed { i, l -> Txt(l, T.code.copy(fontSize = 12.sp, lineHeight = 19.sp), if (i == lines.lastIndex) lime else Color(0xFFC9CFD8), maxLines = 1) }
    }
}

/** Small tonal tile: label on top, one big value. [lead] = the lime one. */
@Composable
fun Metric(label: String, value: String, modifier: Modifier = Modifier, lead: Boolean = false, bad: Boolean = false) {
    val p = LocalPalette.current
    val fg = if (lead) Color(0xFF14171C) else p.ink
    Column(modifier.clip(RoundedCornerShape(24.dp)).background(if (lead) p.accent else p.card).padding(16.dp)) {
        Txt(label, T.caption, if (lead) fg.copy(alpha = 0.7f) else p.secondary, maxLines = 1)
        Txt(value, T.title.copy(fontSize = 24.sp), if (bad) p.error else fg, Modifier.padding(top = 4.dp), maxLines = 1)
    }
}

@Composable
private fun StepMark(done: Boolean, current: Boolean) {
    val p = LocalPalette.current
    when {
        done -> Box(Modifier.size(28.dp).clip(CircleShape).background(p.success), contentAlignment = Alignment.Center) {
            Ico(I.check, tint = if (p.dark) Color(0xFF14171C) else Color.White, size = 16.dp)
        }
        current -> {
            val t = rememberInfiniteTransition(label = "spin")
            val a by t.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "a")
            val ink = Color(0xFF14171C)
            Canvas(Modifier.size(28.dp).clip(CircleShape).background(p.accent)) {
                val w = 3.dp.toPx()
                drawCircle(ink.copy(alpha = 0.18f), radius = (size.minDimension - w) / 2, style = Stroke(w))
                drawArc(ink, a, 110f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
            }
        }
        else -> Canvas(Modifier.size(28.dp)) {
            val w = 2.dp.toPx()
            drawCircle(p.border, radius = (size.minDimension - w) / 2, style = Stroke(w))
        }
    }
}
