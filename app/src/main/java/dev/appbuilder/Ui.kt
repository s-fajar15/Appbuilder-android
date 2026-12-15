package dev.appbuilder

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.composed
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** One icon family: 24-unit grid, 1.75 stroke, round caps and joins. */
object I {
    const val back = "M15 5l-7 7 7 7"
    const val puzzle = "M4 4h7v7H4zM4 13h7v7H4zM13 13h7v7h-7zM15.5 3.5l5 5-5 5-5-5z"
    const val palette = "M5 8l4 4-4 4M12 17h7"
    const val search = "M11 4.5a6.5 6.5 0 1 0 0 13a6.5 6.5 0 0 0 0-13zM15.5 15.5L20 20"
    const val more = "M12 4.4a1.1 1.1 0 1 0 0 2.2a1.1 1.1 0 0 0 0-2.2zM12 10.9a1.1 1.1 0 1 0 0 2.2a1.1 1.1 0 0 0 0-2.2zM12 17.4a1.1 1.1 0 1 0 0 2.2a1.1 1.1 0 0 0 0-2.2z"
    const val play = "M7 5l12 7-12 7z"
    const val plus = "M12 5v14M5 12h14"
    const val minus = "M5 12h14"
    const val upload = "M12 20V9M7 14l5-5 5 5M4 4h16"
    const val download = "M12 4v11M7 10l5 5 5-5M4 20h16"
    const val share = "M3.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M15.5 6a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M15.5 18a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0-5 0M8.2 10.8l7.6-3.6M8.2 13.2l7.6 3.6"
    const val folder = "M3 7.5A1.5 1.5 0 0 1 4.5 6H9l2 2.5h8.5A1.5 1.5 0 0 1 21 10v8a1.5 1.5 0 0 1-1.5 1.5h-15A1.5 1.5 0 0 1 3 18z"
    const val file = "M7 3.5h7l4 4V19a1.5 1.5 0 0 1-1.5 1.5h-9.5A1.5 1.5 0 0 1 5.5 19V5A1.5 1.5 0 0 1 7 3.5zM14 3.5v4h4"
    const val bolt = "M13 3L5 14h6l-1 7 8-11h-6z"
    const val cube = "M12 3l8 4.5v9L12 21l-8-4.5v-9zM4 7.5l8 4.5 8-4.5M12 12v9"
    const val sliders = "M4 7h9M17 7h3M4 17h3M11 17h9M15 5a2 2 0 1 0 0 4a2 2 0 0 0 0-4zM9 15a2 2 0 1 0 0 4a2 2 0 0 0 0-4z"
    const val chevron = "M9 5l7 7-7 7"
    const val chevronDown = "M5 9l7 7 7-7"
    const val chevronUp = "M5 15l7-7 7 7"
    const val close = "M6 6l12 12M18 6L6 18"
    const val undo = "M9 6L4 11l5 5M4 11h9a5 5 0 0 1 0 10h-3"
    const val redo = "M15 6l5 5-5 5M20 11h-9a5 5 0 0 0 0 10h3"
    const val replace = "M4 7h10M10 4l4 3-4 3M20 17H10M14 14l-4 3 4 3"
    const val goTo = "M4 6h16M4 12h8M4 18h16M16 9l4 3-4 3"
    const val indent = "M4 5h16M12 10h8M12 14h8M4 19h16M4 9l4 3-4 3"
    const val outdent = "M4 5h16M12 10h8M12 14h8M4 19h16M8 9l-4 3 4 3"
    const val tabs = "M3 7h18v13H3zM3 7l2-3h6l2 3"
    const val copy = "M9 9h11v11H9zM5 15V4h11"
    const val save = "M5 4h11l3 3v13H5zM8 4v5h7V4M8 20v-6h8v6"
    const val branch = "M4 5a2 2 0 1 0 4 0a2 2 0 1 0-4 0M4 19a2 2 0 1 0 4 0a2 2 0 1 0-4 0M16 9a2 2 0 1 0 4 0a2 2 0 1 0-4 0M6 7v10M18 11c0 3-3 4-9 5"
    const val commit = "M8.5 12a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0-7 0M3 12h5.5M15.5 12H21"
    const val pull = "M12 3v13M7 11l5 5 5-5M10.4 20a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0"
    const val push = "M12 21V8M7 13l5-5 5 5M5 4h14"
    const val fetch = "M20 12a8 8 0 1 1-2.5-5.8M20 4v4h-4"
    const val terminal = "M4 5h16v14H4zM8 10l3 2-3 2M13 15h4"
    const val eye = "M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12zM9 12a3 3 0 1 0 6 0a3 3 0 1 0-6 0"
    const val check = "M5 12l5 5 9-10"
    const val alert = "M12 4l9 16H3zM12 10v5M12 17.5v.01"
    const val trash = "M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13"
    const val code = "M8 7l-5 5 5 5M16 7l5 5-5 5M14 4l-10 16"
    const val closeAll = "M4 5h16M4 12h16M4 19h16M8 9l8 6M16 9l-8 6"
    const val sun = "M8 12a4 4 0 1 0 8 0a4 4 0 1 0-8 0M12 2v3M12 19v3M2 12h3M19 12h3M5 5l2 2M17 17l2 2M19 5l-2 2M7 17l-2 2"
    const val moon = "M20 14A8 8 0 0 1 10 4a8 8 0 1 0 10 10z"
    const val refresh = "M20 12a8 8 0 1 1-2.5-5.8M20 4v4h-4"
    const val tab = "M3 12h15M13 7l5 5-5 5M21 5v14"
    const val stop = "M6 6h12v12H6z"
    const val paste = "M8 5h8v3H8zM6 6.5H5V20h14V6.5h-1"
    const val arrowUp = "M6 15l6-6 6 6"
    const val arrowDown = "M6 9l6 6 6-6"
    const val arrowLeft = "M15 6l-6 6 6 6"
    const val arrowRight = "M9 6l6 6-6 6"
    const val restore = "M9 6L4 11l5 5M4 11h9a5 5 0 0 1 0 10h-3"
}

@Composable
fun Ico(path: String, modifier: Modifier = Modifier, tint: Color = LocalPalette.current.ink, size: Dp = 22.dp, description: String? = null) {
    val parsed = remember(path) { PathParser().parsePathString(path).toPath() }
    val m = if (description != null) modifier.semantics { contentDescription = description } else modifier
    Canvas(m.size(size)) {
        scale(this.size.width / 24f, Offset.Zero) {
            drawPath(parsed, tint, style = Stroke(width = 1.75f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun Txt(
    text: String,
    style: TextStyle = T.body,
    color: Color = LocalPalette.current.ink,
    modifier: Modifier = Modifier,
    maxLines: Int = Int.MAX_VALUE,
) = androidx.compose.foundation.text.BasicText(
    text = tr(text),
    modifier = modifier,
    style = style.copy(color = color),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

/** Subtle Glass on or off (Settings > Glass effect). Off = the solid look. */
val LocalGlass = androidx.compose.runtime.staticCompositionLocalOf { true }

/**
 * Subtle Glass surface: thin translucent fill, hairline border, soft shadow. Compose has no backdrop blur,
 * so the fill stays translucent enough to show what is behind it but opaque enough to read. Off = solid card.
 */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape, strength: Float = 1f): Modifier = composed {
    val p = LocalPalette.current
    if (!LocalGlass.current) this.then(Modifier.clip(shape).background(p.card))
    else {
        val fill = if (p.dark) Color(0xFF1E2228).copy(alpha = (0.9f + 0.08f * (strength - 1f).coerceAtLeast(0f)).coerceAtMost(0.98f)) else Color.White.copy(alpha = (0.9f + 0.08f * (strength - 1f).coerceAtLeast(0f)).coerceAtMost(0.98f))
        val edge = if (p.dark) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.9f)
        this.glassShadow(shape, p.dark).clip(shape).background(fill).border(1.dp, edge, shape)
    }
}

private fun Modifier.glassShadow(shape: androidx.compose.ui.graphics.Shape, dark: Boolean): Modifier =
    this.shadow(10.dp, shape, clip = false, ambientColor = Color(0x1F14171C), spotColor = Color(if (dark) 0x66000000 else 0x2914171C))

fun Modifier.tap(onClick: () -> Unit, label: String? = null): Modifier = composed {
    val base = Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() },
        indication = null,
        role = Role.Button,
        onClick = onClick,
    )
    this.then(if (label != null) base.semantics { contentDescription = label } else base)
}

@Composable
fun Divider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(LocalPalette.current.border))
}

@Composable
fun Btn(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, solid: Boolean = true, icon: String? = null, enabled: Boolean = true, accent: Boolean = false, danger: Boolean = false) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(24.dp)
    val onAccent = Color(0xFF14171C)
    val fg = when {
        !enabled -> p.secondary
        accent -> onAccent
        danger -> p.error
        solid -> p.onInk
        else -> p.ink
    }
    Row(
        modifier
            .height(48.dp)
            .clip(shape)
            .background(if (accent && enabled) p.accent else if (solid && enabled && !danger) p.ink else p.surface)
            .then(if (enabled) Modifier.tap(onClick, label) else Modifier)
            .padding(horizontal = 22.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Ico(icon, tint = fg, size = 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Txt(label, T.button.copy(fontSize = 15.sp, fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium), fg, maxLines = 1)
    }
}

/** 44 dp touch target, 22 dp icon. [solid] = the single accent action of a screen. [on] = toggled (ink fill). */
@Composable
fun IconBtn(path: String, description: String, onClick: () -> Unit, solid: Boolean = false, on: Boolean = false, tint: Color? = null, enabled: Boolean = true, plain: Boolean = false) {
    val p = LocalPalette.current
    Box(Modifier.size(44.dp).then(if (enabled) Modifier.tap(onClick, description) else Modifier), contentAlignment = Alignment.Center) {
        when {
            solid -> Box(Modifier.size(40.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) { Ico(path, tint = Color(0xFF14171C), size = 22.dp) }
            on -> Box(Modifier.size(40.dp).clip(CircleShape).background(p.ink), contentAlignment = Alignment.Center) { Ico(path, tint = p.onInk, size = 22.dp) }
            else -> Box(Modifier.size(40.dp).clip(CircleShape).background(if (plain) Color.Transparent else p.surface), contentAlignment = Alignment.Center) {
                Ico(path, tint = (tint ?: p.ink).let { if (enabled) it else p.secondary }, size = 22.dp)
            }
        }
    }
}

/** Icon above a short label; used in bottom action bars. */
@Composable
fun ActionItem(icon: String, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color? = null, enabled: Boolean = true) {
    val p = LocalPalette.current
    val c = if (!enabled) p.border else tint ?: p.ink
    Column(
        modifier.height(64.dp).then(if (enabled) Modifier.tap(onClick, label) else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Ico(icon, tint = c, size = 22.dp)
        Spacer(Modifier.height(3.dp))
        Txt(label, T.caption, c, maxLines = 1)
    }
}

@Composable
fun ActionBar(content: @Composable RowScope.() -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(p.card)) {
        Row(Modifier.fillMaxWidth(), content = content)
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, color: Color = LocalPalette.current.secondary) {
    androidx.compose.foundation.text.BasicText(tr(text).uppercase(), modifier, T.label.copy(color = color), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun TopBar(title: String, subtitle: String? = null, onBack: (() -> Unit)? = null, flat: Boolean = false, actions: @Composable RowScope.() -> Unit = {}) {
    val p = LocalPalette.current
    // flat = the editor header: solid, 52 dp, a hairline below, no tonal buttons. Other screens: 56 dp, title 17 sp.
    if (flat) Column(Modifier.fillMaxWidth().background(p.card).statusBarsPadding()) { TopBarRow(title, subtitle, onBack, true, actions); Divider() }
    else Box(Modifier.fillMaxWidth().glass(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp), 1.6f).statusBarsPadding()) { TopBarRow(title, subtitle, onBack, false, actions) }
}

/**
 * A screen whose header floats as glass over the content: the content scrolls under it, [content] gets the header height as top padding.
 */
@Composable
fun GlassScaffold(header: @Composable ColumnScope.() -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    var headerH by remember { mutableStateOf(0.dp) }
    Box(Modifier.fillMaxSize()) {
        content(PaddingValues(top = headerH + 8.dp))
        Column(
            // onSizeChanged first, so the measured height includes the status bar inset the header grows by.
            Modifier.align(Alignment.TopCenter).fillMaxWidth().onSizeChanged { headerH = with(density) { it.height.toDp() } }
                .glass(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp), 2.2f).statusBarsPadding(),
            content = header,
        )
    }
}

/** Soft status tag: tinted fill with readable text, always has text (never color alone). */
@Composable
fun SoftTag(text: String, tone: Color? = null, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val fg = tone ?: p.secondary
    val bg = if (tone == null) p.surface else tone.copy(alpha = if (p.dark) 0.20f else 0.14f)
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 8.dp, vertical = 3.dp)) {
        Txt(text, T.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium), if (tone == null) p.ink else fg, maxLines = 1)
    }
}

/** A message that stays until dismissed or its timeout, with an optional action. Replaces toasts for things that need a decision. */
class BannerMsg(val text: String, val action: String? = null, val onAction: (() -> Unit)? = null)

@Composable
fun BannerHost(msg: BannerMsg?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    if (msg == null) return
    androidx.compose.runtime.LaunchedEffect(msg) { kotlinx.coroutines.delay(if (msg.action != null) 9000 else 5000); onDismiss() }
    Row(
        modifier.statusBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp).fillMaxWidth().glass(RoundedCornerShape(20.dp), 1.5f).padding(start = 16.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Txt(msg.text, T.secondary.copy(fontSize = 14.sp), p.ink, Modifier.weight(1f).padding(vertical = 8.dp))
        if (msg.action != null && msg.onAction != null) {
            Box(Modifier.heightIn(min = 44.dp).tap({ msg.onAction.invoke(); onDismiss() }, msg.action).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                Txt(msg.action, T.button.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), p.ink, maxLines = 1)
            }
        }
        IconBtn(I.close, "Close", onDismiss, plain = true)
    }
}

@Composable
private fun TopBarRow(title: String, subtitle: String?, onBack: (() -> Unit)?, flat: Boolean, actions: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().height(if (flat) 52.dp else 56.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconBtn(I.back, "Back", onBack, plain = flat) else Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Txt(title, T.section.copy(fontSize = if (flat) 15.sp else 17.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            if (subtitle != null) Txt(subtitle, T.code.copy(fontSize = 11.sp), LocalPalette.current.secondary, maxLines = 1)
        }
        actions()
    }
}

@Composable
fun Field(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier, mono: Boolean = false, error: String? = null, readOnly: Boolean = false, keyboard: KeyboardType = KeyboardType.Text) {
    val p = LocalPalette.current
    Column(modifier) {
        Txt(label, T.secondary, p.secondary)
        Spacer(Modifier.height(6.dp))
        val shape = RoundedCornerShape(12.dp)
        var focused by remember { mutableStateOf(false) }
        BasicTextField(
            value = value,
            onValueChange = onChange,
            readOnly = readOnly,
            singleLine = true,
            textStyle = (if (mono) T.code.copy(fontSize = 14.sp) else T.body).copy(color = p.ink),
            cursorBrush = SolidColor(p.accent),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = keyboard),
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).clip(shape).background(p.surface)
                .border(if (focused || error != null) 2.dp else 0.dp, if (error != null) p.error else if (focused) p.ink else p.surface, shape)
                .onFocusChanged { focused = it.isFocused },
            decorationBox = { inner -> Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) { inner() } },
        )
        if (error != null) {
            Spacer(Modifier.height(4.dp))
            Txt(error, T.secondary, p.error)
        }
    }
}

@Composable
fun Segmented(options: List<String>, selected: String, onSelect: (String) -> Unit, enabled: List<String> = options) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(22.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(p.surface).padding(4.dp)) {
        options.forEach { o ->
            val on = o == selected
            val ok = o in enabled
            Box(
                Modifier.weight(1f).height(36.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (on) (if (p.dark) p.ink else p.card) else p.surface)
                    .then(if (ok) Modifier.tap({ onSelect(o) }, o) else Modifier),
                contentAlignment = Alignment.Center,
            ) { Txt(o, T.button.copy(fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium), if (on) (if (p.dark) p.onInk else p.ink) else p.secondary, maxLines = 1) }
        }
    }
}

/** Bottom sheet: flat solid, 28 dp top corners, no line, no shadow. A tap on the dimmed area closes it. */
@Composable
fun Sheet(onDismiss: () -> Unit, tall: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val p = LocalPalette.current
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        Box(Modifier.fillMaxSize().tap(onDismiss), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().then(if (tall) Modifier.fillMaxHeight(0.88f) else Modifier.heightIn(max = 640.dp))
                    .clip(shape).background(p.card).border(1.dp, p.border, shape)
                    .tap({}).navigationBarsPadding().imePadding().padding(vertical = 8.dp),
                content = content,
            )
        }
    }
}

@Composable
fun SheetItem(label: String, danger: Boolean = false, icon: String? = null, onClick: () -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).tap(onClick, label).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) { Ico(icon, tint = if (danger) p.error else p.ink, size = 20.dp); Spacer(Modifier.width(14.dp)) }
        Txt(label, T.body, if (danger) p.error else p.ink)
    }
}

/** Flat switch row: title, optional hint, a pill with a round knob. 64 dp tall, the whole row is the target. */
@Composable
fun ToggleRow(label: String, on: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tap({ onChange(!on) }, label).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Txt(label, T.body.copy(fontWeight = FontWeight.Medium))
            if (hint != null) Txt(hint, T.secondary, p.secondary)
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.width(52.dp).height(30.dp).clip(CircleShape).background(if (on) p.accent else p.surface).padding(3.dp)) {
            Box(Modifier.align(if (on) Alignment.CenterEnd else Alignment.CenterStart).size(24.dp).clip(CircleShape).background(if (on) Color(0xFF14171C) else p.secondary))
        }
    }
}

@Composable
fun Row2(label: String, value: String, mono: Boolean = false) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        Txt(label, T.body, p.secondary, Modifier.weight(1f))
        Txt(value, if (mono) T.code.copy(fontSize = 13.sp) else T.body, p.ink)
    }
    Divider()
}


fun Modifier.card(): Modifier = composed {
    val p = LocalPalette.current
    this.then(Modifier.clip(RoundedCornerShape(24.dp)).background(p.card))
}

/** Status tag: solid pill with text (never color alone). Neutral = tonal fill. */
@Composable
fun Tag(text: String, color: Color = LocalPalette.current.secondary, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    val neutral = color == p.secondary
    val bg = if (neutral) p.surface else color
    val fg = if (neutral) p.ink else if (p.dark) Color(0xFF14171C) else Color.White
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Txt(text, T.caption.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold), fg, maxLines = 1)
    }
}

@Composable
fun Pill(text: String, ok: Boolean) {
    val p = LocalPalette.current
    Tag(text, if (ok) p.success else p.error)
}

@Composable
fun FilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        Modifier.height(36.dp).clip(shape).background(if (selected) p.ink else p.surface)
            .tap(onClick, label).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Txt(label, T.button.copy(fontSize = 14.sp), if (selected) p.onInk else p.ink) }
}

@Composable
fun RoundBtn(path: String, description: String, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(Modifier.size(44.dp).clip(CircleShape).background(p.surface).tap(onClick, description), contentAlignment = Alignment.Center) {
        Ico(path, size = 22.dp)
    }
}
