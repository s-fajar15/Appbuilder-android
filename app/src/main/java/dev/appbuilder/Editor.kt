package dev.appbuilder

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.*
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class OpenFile(val file: File, text: String) {
    var value by mutableStateOf(TextFieldValue(text))
    var saved by mutableStateOf(text)
    val dirty get() = value.text != saved
    val undo = UndoStack()
    /** Language key from the file name (extension, or Dockerfile/Makefile). */
    val lang: String get() = Syntax.key(file.name)
    private fun TextFieldValue.state() = EditState(text, selection.start, selection.end)
    private fun EditState.value() = TextFieldValue(text, TextRange(selStart, selEnd))

    /** Every typed change goes through here so it can be undone. Newline and Tab keep the indentation. */
    fun edit(new: TextFieldValue, ext: String) {
        val old = value
        val result = smartEdit2(old, new, ext)
        if (result.text != old.text) undo.record(old.state(), result.state())
        value = result
    }
    fun replaceWith(text: String, selStart: Int = value.selection.start, selEnd: Int = selStart) {
        val old = value
        val after = EditState(text, selStart.coerceIn(0, text.length), selEnd.coerceIn(0, text.length))
        if (text != old.text) undo.record(old.state(), after)
        value = after.value()
    }
    fun doUndo() { undo.undo(value.state())?.let { value = it.value() } }
    fun doRedo() { undo.redo(value.state())?.let { value = it.value() } }
    fun indent(outdent: Boolean) {
        val v = value
        val r = AutoIndent.indentSelection(v.text, v.selection.start, v.selection.end, AutoIndent.detectUnit(v.text, Syntax.indentUnit(lang)), outdent)
        replaceWith(r.text, r.selStart, r.selEnd)
    }
    fun select(a: Int, b: Int) { value = value.copy(selection = TextRange(a.coerceIn(0, value.text.length), b.coerceIn(0, value.text.length))) }

    fun goTo(line: Int) {
        val t = value.text
        var off = 0; var n = 1
        while (n < line) { val i = t.indexOf('\n', off); if (i < 0) break; off = i + 1; n++ }
        value = value.copy(selection = TextRange(off))
    }
}

/** Newline keeps the indentation (extra after an opening bracket); a typed closing bracket steps back one unit; the rest is [smartEdit]. */
fun smartEdit2(old: TextFieldValue, new: TextFieldValue, ext: String): TextFieldValue {
    if (old.selection.collapsed && new.selection.collapsed && new.text.length == old.text.length + 1) {
        val i = new.selection.start - 1
        val c = new.text.getOrNull(i)
        val unit = AutoIndent.detectUnit(old.text, Syntax.indentUnit(ext))
        if (c == '\n') {
            val r = AutoIndent.onNewline(new.text, new.selection.start, ext, unit)
            return TextFieldValue(r.text, TextRange(r.selStart, r.selEnd))
        }
        if (c != null && c in "})]" && old.text.getOrNull(i) != c) {
            AutoIndent.onCloseBracket(new.text, new.selection.start, c, unit)?.let { return TextFieldValue(it.text, TextRange(it.selStart, it.selEnd)) }
        }
    }
    // Backspace inside the indentation goes back one whole level, not one space.
    if (old.selection.collapsed && new.selection.collapsed && new.text.length == old.text.length - 1 &&
        new.selection.start == old.selection.start - 1 && old.text.getOrNull(new.selection.start) == ' ') {
        val unit = AutoIndent.detectUnit(old.text, Syntax.indentUnit(ext))
        AutoIndent.onBackspace(new.text, new.selection.start, unit)?.let { return TextFieldValue(it.text, TextRange(it.selStart, it.selEnd)) }
    }
    return smartEdit(old, new)
}

/** Atomic write: temp file + rename, so a crash can never leave a half-written source file. */
fun saveAtomic(f: File, text: String) {
    val tmp = File(f.parentFile, f.name + ".tmp")
    tmp.writeText(text)
    Files.move(tmp.toPath(), f.toPath(), StandardCopyOption.REPLACE_EXISTING)
}

/** Tab strip: a row of pills (active = solid ink) and a count button that opens the full list. */
@Composable
fun FileTabs(files: List<OpenFile>, active: Int, onSelect: (Int) -> Unit, onClose: (Int) -> Unit, onList: () -> Unit = {}) {
    val p = LocalPalette.current
    // Flat, 44 dp: the active tab has a lime underline; a dot marks an unsaved file.
    Column(Modifier.fillMaxWidth().background(p.bg)) {
        Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().horizontalScroll(rememberScrollState())) {
                files.forEachIndexed { i, f ->
                    val on = i == active
                    Box(Modifier.fillMaxHeight().tap({ onSelect(i) }, f.file.name)) {
                        Row(Modifier.fillMaxHeight().padding(start = 14.dp, end = if (on) 0.dp else 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Txt(f.file.name, T.secondary.copy(fontSize = 14.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), if (on) p.ink else p.secondary, maxLines = 1)
                            if (f.dirty) { Spacer(Modifier.width(8.dp)); Box(Modifier.size(8.dp).clip(androidx.compose.foundation.shape.CircleShape).background(p.accent)) }
                            if (on) Box(Modifier.size(width = 40.dp, height = 44.dp).tap({ onClose(i) }, "Close ${f.file.name}"), contentAlignment = Alignment.Center) {
                                Ico(I.close, tint = p.secondary, size = 14.dp)
                            }
                        }
                        if (on) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).background(p.accent))
                    }
                }
            }
            Row(Modifier.fillMaxHeight().tap(onList, "Open files").padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Ico(I.tabs, size = 20.dp)
                Spacer(Modifier.width(6.dp))
                Txt("${files.size}", T.code.copy(fontSize = 13.sp), p.ink)
            }
        }
        Divider()
    }
}

@Composable
fun CodeEditor(
    of: OpenFile, fontSize: Int, wrap: Boolean, onSave: () -> Unit, onFontSize: (Int) -> Unit, onWrap: () -> Unit,
    modifier: Modifier = Modifier, goToLine: Int? = null,
    marks: Map<Int, Char> = emptyMap(), errorLines: Set<Int> = emptySet(), exts: Set<String> = emptySet(),
) {
    val p = LocalPalette.current
    val ext = of.lang
    var zoom by remember(fontSize) { mutableFloatStateOf(fontSize.toFloat()) }
    val fs = zoom.roundToInt()
    val lineH = (fs * 1.6f).sp
    val style = T.code.copy(
        fontSize = fs.sp, lineHeight = lineH, color = p.ink,
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
    val brackets = "tool.brackets" in exts
    val todo = "tool.todo" in exts
    val highlighter = remember(ext, p, brackets, todo) { Highlighter(ext, p, brackets, todo) }
    val indentUnit = remember(ext, of.file) { AutoIndent.detectUnit(of.value.text, Syntax.indentUnit(ext)) }
    val text = of.value.text
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val fresh = layout?.takeIf { it.layoutInput.text.text.length == text.length }

    // Line numbers come from the real layout, so they stay aligned when long lines wrap.
    // rowOfLine[n-1] = the visual row where logical line n starts (used to place the change bars).
    val rowOfLine = remember(fresh, text) {
        val l = fresh
        if (l == null) text.split('\n').indices.toList()
        else {
            val rows = ArrayList<Int>()
            for (v in 0 until l.lineCount) { val st = l.getLineStart(v); if (st == 0 || text[st - 1] == '\n') rows += v }
            rows
        }
    }
    val gutter = remember(rowOfLine) { (1..rowOfLine.size.coerceAtLeast(1)).joinToString("\n") }
    // wrapped continuation rows need blank gutter lines, so rebuild with blanks when the layout is known
    val gutterText = remember(fresh, rowOfLine) {
        val l = fresh
        if (l == null) gutter
        else {
            val sb = StringBuilder(); var n = 0
            for (v in 0 until l.lineCount) {
                if (v > 0) sb.append('\n')
                if (n < rowOfLine.size && rowOfLine[n] == v) { n++; sb.append(n) }
            }
            sb.toString()
        }
    }
    val guides = remember(text, indentUnit) { IndentGuides.compute(text, indentUnit) }
    val sel0 = of.value.selection.start
    val guideColor = androidx.compose.ui.graphics.lerp(p.surface, p.secondary, 0.5f)
    val curLine = text.substring(0, sel0.coerceIn(0, text.length)).count { it == '\n' }
    // the deepest block that holds the cursor line is drawn in the accent color
    val activeGuide = guides.filter { curLine >= it.fromLine && curLine <= it.toLine }.maxByOrNull { it.level }
    val sel = of.value.selection.start.coerceIn(0, text.length)
    val curRow = fresh?.getLineForOffset(sel) ?: text.take(sel).count { it == '\n' }

    val scroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val focus = remember { FocusRequester() }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val lineDp = with(density) { lineH.toDp() }
    val reportSize by rememberUpdatedState(onFontSize)
    val scope = rememberCoroutineScope()
    LaunchedEffect(goToLine, of) {
        if (goToLine != null) scroll.animateScrollTo(with(density) { ((goToLine - 3).coerceAtLeast(0) * lineH.toPx()).toInt() })
    }

    var findOpen by remember(of) { mutableStateOf(false) }
    var goOpen by remember(of) { mutableStateOf(false) }
    fun scrollToOffset(off: Int) {
        val l = fresh ?: return
        val y = l.getLineTop(l.getLineForOffset(off.coerceIn(0, text.length)))
        scope.launch { scroll.animateScrollTo((y - 120f).toInt().coerceAtLeast(0)) }
    }
    Column(modifier) {
        if (findOpen) FindBar(of, onClose = { findOpen = false }, onReveal = ::scrollToOffset)
        Box(
            Modifier.weight(1f).fillMaxWidth().background(p.bg)
                // Two fingers zoom the text; one finger still scrolls and edits normally.
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var zoomed = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.size >= 2) {
                                val z = event.calculateZoom()
                                if (z != 1f) { zoom = (zoom * z).coerceIn(9f, 28f); zoomed = true }
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (zoomed) reportSize(zoom.roundToInt())
                    }
                }
                .verticalScroll(scroll)
                .onPreviewKeyEvent { e ->
                    if (e.type != KeyEventType.KeyDown) false
                    else when {
                        e.isCtrlPressed && e.key == Key.S -> { onSave(); true }
                        e.isCtrlPressed && e.key == Key.Z && !e.isShiftPressed -> { of.doUndo(); true }
                        (e.isCtrlPressed && e.key == Key.Y) || (e.isCtrlPressed && e.isShiftPressed && e.key == Key.Z) -> { of.doRedo(); true }
                        e.isCtrlPressed && e.key == Key.F -> { findOpen = true; true }
                        e.isCtrlPressed && e.key == Key.G -> { goOpen = true; true }
                        e.key == Key.Tab -> { of.indent(e.isShiftPressed); true }
                        else -> false
                    }
                },
        ) {
            // current line marker: tonal row + accent bar (8.dp = the padding of the text row below)
            Box(Modifier.offset(y = lineDp * curRow + 8.dp).fillMaxWidth().height(lineDp).background(p.surface))
            Box(Modifier.offset(y = lineDp * curRow + 8.dp).width(3.dp).height(lineDp).background(p.accent))
            // change bar (git) and error underline (last build)
            marks.forEach { (line, kind) ->
                val row = rowOfLine.getOrNull(line - 1) ?: return@forEach
                val c = when (kind) { 'A' -> p.success; 'D' -> p.error; else -> p.type }
                if (kind == 'D') Box(Modifier.offset(y = lineDp * row + 8.dp).width(8.dp).height(3.dp).background(c))
                else Box(Modifier.offset(x = 4.dp, y = lineDp * row + 8.dp).width(3.dp).height(lineDp).background(c))
            }
            errorLines.forEach { line ->
                val row = rowOfLine.getOrNull(line - 1) ?: return@forEach
                Box(Modifier.offset(y = lineDp * (row + 1) + 6.dp).fillMaxWidth().height(2.dp).background(p.error))
                Box(Modifier.offset(x = 0.dp, y = lineDp * row + 8.dp).width(3.dp).height(lineDp).background(p.error))
            }
            Row(Modifier.padding(vertical = 8.dp)) {
                Txt(gutterText, style.copy(textAlign = TextAlign.End), p.comment, Modifier.width(44.dp).padding(end = 12.dp))
                Box((if (wrap) Modifier.weight(1f) else Modifier.weight(1f).horizontalScroll(hScroll)).drawBehind { drawIndentGuides(guides, fresh, rowOfLine, text, indentUnit, guideColor, 1.5.dp.toPx(), activeGuide, p.accent) }) {
                    BasicTextField(
                        value = of.value,
                        onValueChange = { of.edit(it, ext) },
                        textStyle = style,
                        cursorBrush = SolidColor(p.accent),
                        visualTransformation = highlighter,
                        onTextLayout = { layout = it },
                        modifier = (
                            if (wrap) Modifier.fillMaxWidth().defaultMinSize(minHeight = 300.dp).padding(end = 12.dp)
                            else Modifier.defaultMinSize(minWidth = 300.dp, minHeight = 300.dp).padding(end = 48.dp)
                            ).focusRequester(focus),
                    )
                }
            }
        }
        if (goOpen) GoToDialog(of, { goOpen = false }, ::scrollToOffset)
        // status line: position, language, save state
        val lineNo = text.take(sel).count { it == '\n' } + 1
        val colNo = sel - (if (sel == 0) 0 else text.lastIndexOf('\n', sel - 1) + 1) + 1
        Divider()
        Row(Modifier.fillMaxWidth().height(30.dp).background(p.card).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            val mono = T.code.copy(fontSize = 11.sp)
            Txt("Ln $lineNo, Col $colNo", mono, p.secondary, maxLines = 1)
            Txt(Syntax.label(ext), mono, p.secondary, maxLines = 1)
            Txt(Syntax.indentLabel(indentUnit), mono, p.secondary, maxLines = 1)
            if (errorLines.isNotEmpty()) Txt("${errorLines.size} errors", mono, p.error, maxLines = 1)
            if (marks.isNotEmpty()) Txt("${marks.size} changed", mono, p.secondary, maxLines = 1)
            Spacer(Modifier.weight(1f))
            if (of.dirty) Txt("Unsaved", mono.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), p.accent, maxLines = 1)
            else Txt("Saved", mono, p.success, maxLines = 1)
        }
        EditingToolbar(
            onUndo = { of.doUndo() }, onRedo = { of.doRedo() }, onFind = { findOpen = !findOpen }, onGoTo = { goOpen = true },
            onIndent = { of.indent(false) }, onOutdent = { of.indent(true) }, onTab = { of.indent(false) },
            findOn = findOpen,
        ) { s, back ->
            val v = of.value
            val t = v.text
            val a = v.selection.min; val b = v.selection.max
            of.replaceWith(t.substring(0, a) + s + t.substring(b), a + s.length - back)
        }
    }
}

/** One toolbar button: 44 dp square, icon only; the screen reader gets the name. */
@Composable
private fun ToolIcon(path: String, description: String, on: Boolean = false, accent: Boolean = false, onClick: () -> Unit) {
    val p = LocalPalette.current
    val bg = when { accent -> p.accent; on -> p.ink; else -> Color.Transparent }
    val fg = when { accent -> Color(0xFF14171C); on -> p.onInk; else -> p.ink }
    Box(Modifier.size(width = 44.dp, height = 44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(bg).tap(onClick, description), contentAlignment = Alignment.Center) {
        Ico(path, tint = fg, size = 20.dp)
    }
}

/** A solid status pill: tonal by default, solid color for state. */
@Composable
private fun StatusPill(label: String, fill: Color = LocalPalette.current.surface, text: Color = LocalPalette.current.secondary, bold: Boolean = false) {
    Box(Modifier.height(28.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp)).background(fill).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Txt(label, T.caption.copy(fontSize = 12.sp, fontWeight = if (bold) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium), text, maxLines = 1)
    }
}

@Composable
private fun ToolKey(label: String, on: Boolean, width: Int, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        Modifier.size(width = (width - 4).coerceAtLeast(44).dp, height = 44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).background(if (on) p.accent else Color.Transparent).tap(onClick, label),
        contentAlignment = Alignment.Center,
    ) { Txt(label, T.code.copy(fontSize = 14.sp), if (on) Color(0xFF14171C) else p.ink) }
}

@Composable
private fun EditingToolbar(
    onUndo: () -> Unit, onRedo: () -> Unit, onFind: () -> Unit, onGoTo: () -> Unit, onIndent: () -> Unit, onOutdent: () -> Unit,
    onTab: () -> Unit, findOn: Boolean, insert: (String, Int) -> Unit,
) {
    val p = LocalPalette.current
    val keys = listOf("{ }" to "{}", "( )" to "()", "[ ]" to "[]", "\" \"" to "\"\"", "' '" to "''", "=" to "=", ":" to ":", ";" to ";", "->" to "->", "#" to "#", "_" to "_", "/" to "/", "<>" to "<>")
    Column(Modifier.background(p.card)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(0.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.height(44.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).tap(onTab, "Tab").padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Ico(I.tab, tint = p.accent, size = 20.dp)
                Txt("Tab", T.code.copy(fontSize = 13.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold), p.ink, maxLines = 1)
            }
            ToolIcon(I.undo, "Undo", onClick = onUndo)
            ToolIcon(I.redo, "Redo", onClick = onRedo)
            ToolIcon(I.search, "Find", on = findOn, onClick = onFind)
            ToolIcon(I.goTo, "Go to line", onClick = onGoTo)
            ToolIcon(I.indent, "Indent", onClick = onIndent)
            ToolIcon(I.outdent, "Outdent", onClick = onOutdent)
            keys.forEach { (label, ins) ->
                ToolKey(label, false, 48) { insert(ins, if (ins.length == 2 && (label.contains(' ') || label == "<>")) 1 else 0) }
            }
        }
    }
}

@Composable
private fun FindBar(of: OpenFile, onClose: () -> Unit, onReveal: (Int) -> Unit) {
    val p = LocalPalette.current
    var query by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var showReplace by remember { mutableStateOf(false) }
    var opts by remember { mutableStateOf(FindOptions()) }
    var index by remember { mutableIntStateOf(-1) }
    val result = remember(query, opts, of.value.text) { FindReplace.findAll(of.value.text, query, opts) }
    val matches = result.matches
    fun jump(forward: Boolean) {
        if (matches.isEmpty()) return
        val caret = if (forward) of.value.selection.max else of.value.selection.min
        val i = FindReplace.nextIndex(matches, caret, forward)
        index = i
        matches[i].let { of.select(it.start, it.end); onReveal(it.start) }
    }
    Column(Modifier.fillMaxWidth().background(p.card).padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.weight(1f)) { Field("Find in file", query, { query = it; index = -1 }, mono = true) }
            IconBtn(I.close, "Close", onClose)
        }
        Txt(when {
            result.error != null -> result.error
            query.isEmpty() -> ""
            matches.isEmpty() -> "No matches"
            index >= 0 -> "${index + 1} of ${matches.size}"
            else -> "${matches.size} matches"
        }, T.secondary, if (result.error != null) p.error else p.secondary)
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.horizontalScroll(rememberScrollState())) {
            ToolIcon(I.arrowUp, "Previous") { jump(false) }
            ToolIcon(I.arrowDown, "Next") { jump(true) }
            ToolKey("Aa", opts.caseSensitive, 44) { opts = opts.copy(caseSensitive = !opts.caseSensitive) }
            ToolKey("ab", opts.wholeWord, 44) { opts = opts.copy(wholeWord = !opts.wholeWord) }
            ToolKey(".*", opts.regex, 44) { opts = opts.copy(regex = !opts.regex) }
            ToolIcon(I.replace, "Replace", on = showReplace) { showReplace = !showReplace }
        }
        if (showReplace) {
            Field("Replace with", replacement, { replacement = it }, mono = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Btn("Replace", {
                    val sel = of.value.selection
                    val m = matches.firstOrNull { it.start == sel.min && it.end == sel.max } ?: matches.getOrNull(FindReplace.nextIndex(matches, sel.min, true))
                    if (m != null) {
                        val (t, caret) = FindReplace.replaceOne(of.value.text, m, replacement, query, opts)
                        of.replaceWith(t, caret)
                    }
                }, Modifier.weight(1f), solid = false, enabled = matches.isNotEmpty())
                Btn("Replace all", {
                    val (t, _) = FindReplace.replaceAll(of.value.text, query, replacement, opts)
                    of.replaceWith(t, 0)
                }, Modifier.weight(1f), solid = false, enabled = matches.isNotEmpty())
            }
        }
    }
}

@Composable
private fun GoToDialog(of: OpenFile, onClose: () -> Unit, onReveal: (Int) -> Unit) {
    val p = LocalPalette.current
    var input by remember { mutableStateOf("") }
    val total = GoTo.lineCount(of.value.text)
    val parsed = GoTo.parse(input)
    Sheet(onClose) {
        Txt("Go to line", T.section, modifier = Modifier.padding(20.dp))
        Box(Modifier.padding(horizontal = 20.dp)) { Field("Line or line:column", input, { input = it }, mono = true, keyboard = androidx.compose.ui.text.input.KeyboardType.Number) }
        Txt("Line 1 to $total", T.secondary, p.secondary, Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        Row(Modifier.padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Btn("Cancel", onClose, Modifier.weight(1f), solid = false)
            Btn("Go", {
                parsed?.let { (l, c) -> val off = GoTo.offsetOfLine(of.value.text, l, c); of.select(off, off); onReveal(off) }
                onClose()
            }, Modifier.weight(1f), enabled = parsed != null)
        }
    }
}

/** Draws the vertical indent lines behind the text, positioned from the real layout so wrapped lines and tabs line up. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIndentGuides(
    guides: List<Guide>, layout: TextLayoutResult?, rowOfLine: List<Int>, text: String, unit: String, color: Color, width: Float,
    active: Guide? = null, activeColor: Color = color,
) {
    val l = layout ?: return
    if (l.lineCount == 0 || rowOfLine.isEmpty()) return
    val perLevel = if (unit == "\t") 1 else unit.length
    val starts = ArrayList<Int>().also { it += 0; text.forEachIndexed { i, c -> if (c == '\n') it += i + 1 } }
    for (g in guides) {
        val rowFirst = rowOfLine.getOrNull(g.fromLine) ?: continue
        val rowEnd = (rowOfLine.getOrNull(g.toLine + 1) ?: l.lineCount) - 1
        if (rowEnd < rowFirst || rowFirst >= l.lineCount) continue
        val off = (starts.getOrNull(g.refLine) ?: continue) + g.level * perLevel
        if (off > text.length) continue
        val x = l.getHorizontalPosition(off.coerceAtMost(text.length), true) + 1f
        drawLine(if (g === active) activeColor else color, androidx.compose.ui.geometry.Offset(x, l.getLineTop(rowFirst)), androidx.compose.ui.geometry.Offset(x, l.getLineBottom(rowEnd.coerceAtMost(l.lineCount - 1))), strokeWidth = width)
    }
}
