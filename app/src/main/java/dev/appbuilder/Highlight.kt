package dev.appbuilder

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

/** Colours the text of any language [Syntax] knows; [ext] is the language key from [Syntax.key]. */
class Highlighter(private val ext: String, private val p: Palette, private val brackets: Boolean = false, private val todo: Boolean = false) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText =
        TransformedText(highlight(text.text), OffsetMapping.Identity)

    private fun highlight(src: String): AnnotatedString = buildAnnotatedString {
        append(src)
        val spans = Syntax.spans(ext, src)
        for (sp in spans) {
            val c = when (sp.tok) {
                SynTok.COMMENT -> p.comment
                SynTok.STRING, SynTok.NUMBER -> p.string
                SynTok.KEYWORD -> p.keyword
                SynTok.TYPE -> p.type
            }
            addStyle(SpanStyle(color = c), sp.start, sp.end)
        }
        if (brackets) for ((i, d) in TextTools.bracketDepths(src, spans)) addStyle(SpanStyle(color = BRACKET[d % BRACKET.size]), i, i + 1)
        if (todo) for (r in TextTools.todoRanges(src, spans)) addStyle(SpanStyle(color = Color(0xFFFF8F40), fontWeight = FontWeight.Bold, background = Color(0x33FF8F40)), r.first, r.last + 1)
    }

    private companion object { val BRACKET = listOf(Color(0xFFFFD34D), Color(0xFFE27BE0), Color(0xFF5CB8FF)) }
}

/** Auto-indent, auto-close brackets and skip-over of closing characters. */
fun smartEdit(old: TextFieldValue, new: TextFieldValue): TextFieldValue {
    if (!old.selection.collapsed || !new.selection.collapsed) return new
    if (new.text.length != old.text.length + 1) return new
    val i = new.selection.start - 1
    if (i < 0 || i >= new.text.length) return new
    val c = new.text[i]
    val t = new.text
    when {
        c == '\n' -> {
            val ls = t.lastIndexOf('\n', i - 1) + 1
            val prev = t.substring(ls, i)
            val indent = prev.takeWhile { it == ' ' || it == '\t' }
            val opens = prev.trimEnd().lastOrNull()?.let { it in "{([" } == true
            val extra = if (opens) "    " else ""
            val next = t.getOrNull(i + 1)
            val insert = indent + extra
            return if (opens && (next == '}' || next == ')' || next == ']')) {
                val s = t.substring(0, i + 1) + insert + "\n" + indent + t.substring(i + 1)
                TextFieldValue(s, androidx.compose.ui.text.TextRange(i + 1 + insert.length))
            } else {
                TextFieldValue(
                    t.substring(0, i + 1) + insert + t.substring(i + 1),
                    androidx.compose.ui.text.TextRange(i + 1 + insert.length),
                )
            }
        }
        c in ")]}\"" && old.text.getOrNull(i) == c -> // typed a closer that already exists: step over it
            return TextFieldValue(old.text, androidx.compose.ui.text.TextRange(i + 1))
        c in "({[\"" -> {
            val next = t.getOrNull(i + 1)
            val prevCh = t.getOrNull(i - 1)
            val okNext = next == null || next.isWhitespace() || next in ")]}"
            val okPrev = c != '"' || prevCh == null || !prevCh.isLetterOrDigit()
            if (okNext && okPrev) {
                val close = when (c) { '(' -> ')'; '[' -> ']'; '{' -> '}'; else -> '"' }
                return TextFieldValue(
                    t.substring(0, i + 1) + close + t.substring(i + 1),
                    androidx.compose.ui.text.TextRange(i + 1),
                )
            }
        }
    }
    return new
}
