package dev.appbuilder

/** What an extension adds to the editor. */
enum class ExtKind(val label: String) { THEME("Theme"), TOOL("Tool"), SNIPPETS("Snippets") }

/** One bundled extension. The name and description are English keys; [ExtensionTexts] translates them. */
class Ext(val id: String, val name: String, val desc: String, val kind: ExtKind)

/** Editor colours as 0xAARRGGBB so this file needs no Compose class. */
class ThemeDef(
    val id: String, val dark: Boolean,
    val bg: Long, val card: Long, val surface: Long, val ink: Long, val secondary: Long,
    val keyword: Long, val type: Long, val string: Long, val comment: Long,
)

/** A snippet; "$0" marks where the caret goes after it is inserted. */
class Snippet(val title: String, val body: String)

/** Every English message of the extensions screens. Translations live in [ExtensionTexts]. */
object ExtMsg {
    const val TITLE = "Extensions"
    const val SEARCH_HINT = "Search extensions"
    const val INSTALLED = "Installed"
    const val BROWSE = "Browse"
    const val INSTALL = "Install"
    const val UNINSTALL = "Uninstall"
    const val NOTE = "Bundled extensions work offline. Marketplace extensions (VSIX) are not supported."
    const val NONE_INSTALLED = "No extensions installed yet. Open Browse to add one."
    const val NO_MATCH = "No extensions match."
    const val EXPLORER = "Explorer"
    const val SEARCH = "Search"
    const val SEARCH_FILES = "Search in files"
    const val NO_RESULTS = "No results."
    const val SEARCHING = "Searching..."
    const val PALETTE = "Command palette"
    const val PALETTE_HINT = "Type a command"
    const val NO_COMMANDS = "No commands match."
    const val DONE = "Done"
    const val BAD_JSON = "This is not valid JSON."
    const val NEEDS_SELECTION = "Select some text first."
    const val NO_COMMENT = "This language has no line comment."
    const val SNIPPET = "Snippet"
    const val ACTIVE_THEME = "Active theme"
    const val DEFAULT_THEME = "App Builder (default)"
}

object Extensions {
    val catalog: List<Ext> = listOf(
        Ext("theme.onedark", "One Dark", "Calm dark colours with soft blue and orange for code.", ExtKind.THEME),
        Ext("theme.monokai", "Monokai", "The classic warm dark theme with pink keywords and yellow strings.", ExtKind.THEME),
        Ext("theme.dracula", "Dracula", "Dark purple theme with high contrast.", ExtKind.THEME),
        Ext("theme.solarized", "Solarized Dark", "Low-glare teal theme made for long sessions.", ExtKind.THEME),
        Ext("theme.githublight", "GitHub Light", "A bright theme for reading code outdoors.", ExtKind.THEME),
        Ext("tool.brackets", "Bracket Pair Colorizer", "Colours matching brackets by depth so nesting is easy to follow.", ExtKind.TOOL),
        Ext("tool.todo", "Todo Highlight", "Highlights TODO, FIXME, NOTE and HACK inside comments.", ExtKind.TOOL),
        Ext("tool.trim", "Trim Trailing Whitespace", "Removes spaces at the end of lines when a file is saved.", ExtKind.TOOL),
        Ext("tool.finalnl", "Insert Final Newline", "Makes every saved file end with one new line.", ExtKind.TOOL),
        Ext("tool.json", "JSON Tools", "Adds Format JSON and Minify JSON to the command palette.", ExtKind.TOOL),
        Ext("tool.text", "Text Tools", "Sort lines, remove duplicate lines, change case and duplicate a line.", ExtKind.TOOL),
        Ext("snip.python", "Python Snippets", "Ready-made def, class, loop, try and main blocks.", ExtKind.SNIPPETS),
        Ext("snip.js", "JavaScript Snippets", "Ready-made function, arrow, fetch, loop and class blocks for JS and TS.", ExtKind.SNIPPETS),
        Ext("snip.html", "HTML Snippets", "A page skeleton, link, script and form blocks.", ExtKind.SNIPPETS),
    )

    private val ids = catalog.map { it.id }.toSet()
    fun find(id: String): Ext? = catalog.firstOrNull { it.id == id }

    private fun c(v: Long) = v or 0xFF000000L
    val themes: Map<String, ThemeDef> = listOf(
        ThemeDef("theme.onedark", true, c(0x282C34), c(0x21252B), c(0x2C313A), c(0xABB2BF), c(0x7F848E), c(0xC678DD), c(0xE5C07B), c(0x98C379), c(0x5C6370)),
        ThemeDef("theme.monokai", true, c(0x272822), c(0x1F201B), c(0x34352D), c(0xF8F8F2), c(0x9A9A8C), c(0xF92672), c(0x66D9EF), c(0xE6DB74), c(0x75715E)),
        ThemeDef("theme.dracula", true, c(0x282A36), c(0x21222C), c(0x343746), c(0xF8F8F2), c(0x8F94B4), c(0xFF79C6), c(0x8BE9FD), c(0xF1FA8C), c(0x6272A4)),
        ThemeDef("theme.solarized", true, c(0x002B36), c(0x00232C), c(0x0A3A46), c(0x93A1A1), c(0x657B83), c(0x859900), c(0xB58900), c(0x2AA198), c(0x586E75)),
        ThemeDef("theme.githublight", false, c(0xFFFFFF), c(0xF6F8FA), c(0xEAEEF2), c(0x1F2328), c(0x59636E), c(0xCF222E), c(0x0550AE), c(0x0A3069), c(0x6E7781)),
    ).associateBy { it.id }

    /** Saved as comma separated ids; unknown ids are dropped. */
    fun parse(text: String): Set<String> = text.split(',').map { it.trim() }.filter { it in ids }.toSet()
    fun format(set: Set<String>): String = set.filter { it in ids }.sorted().joinToString(",")

    /** Installs or removes [id]. Only one theme can be active, so installing a theme removes the other themes. */
    fun toggle(set: Set<String>, id: String): Set<String> {
        if (id !in ids) return set
        if (id in set) return set - id
        return if (id in themes) (set.filter { it !in themes }.toSet() + id) else set + id
    }

    fun activeTheme(set: Set<String>): ThemeDef? = set.firstNotNullOfOrNull { themes[it] }

    /** Which extensions match a search text (name or description, any case). */
    fun filter(list: List<Ext>, query: String): List<Ext> {
        val q = query.trim().lowercase()
        return if (q.isEmpty()) list else list.filter { it.name.lowercase().contains(q) || it.desc.lowercase().contains(q) || it.kind.label.lowercase().contains(q) }
    }

    private val PY = listOf(
        Snippet("def: function", "def name(args):\n    \$0\n"),
        Snippet("class: class with __init__", "class Name:\n    def __init__(self):\n        \$0\n"),
        Snippet("main: if __name__", "if __name__ == \"__main__\":\n    \$0\n"),
        Snippet("for: loop over range", "for i in range(10):\n    \$0\n"),
        Snippet("try: try and except", "try:\n    \$0\nexcept Exception as e:\n    print(e)\n"),
        Snippet("with: open a file", "with open(\"file.txt\", \"r\", encoding=\"utf-8\") as f:\n    \$0\n"),
        Snippet("list: comprehension", "[x for x in items if \$0]"),
    )
    private val JS = listOf(
        Snippet("function: function", "function name(args) {\n  \$0\n}\n"),
        Snippet("arrow: arrow function", "const name = (args) => {\n  \$0\n};\n"),
        Snippet("fetch: async fetch", "async function load() {\n  const res = await fetch(\"https://\$0\");\n  return await res.json();\n}\n"),
        Snippet("for: for of loop", "for (const item of items) {\n  \$0\n}\n"),
        Snippet("log: console.log", "console.log(\$0);"),
        Snippet("try: try and catch", "try {\n  \$0\n} catch (e) {\n  console.error(e);\n}\n"),
        Snippet("class: class", "class Name {\n  constructor() {\n    \$0\n  }\n}\n"),
    )
    private val HTML = listOf(
        Snippet("html: page skeleton", "<!doctype html>\n<html lang=\"en\">\n<head>\n  <meta charset=\"utf-8\">\n  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n  <title>\$0</title>\n</head>\n<body>\n\n</body>\n</html>\n"),
        Snippet("link: stylesheet", "<link rel=\"stylesheet\" href=\"\$0\">"),
        Snippet("script: script tag", "<script src=\"\$0\"></script>"),
        Snippet("form: form with button", "<form action=\"\" method=\"post\">\n  <input type=\"text\" name=\"\$0\">\n  <button type=\"submit\">Send</button>\n</form>\n"),
    )

    /** Snippets of the installed packs that fit the language [key] of the open file. */
    fun snippetsFor(set: Set<String>, key: String): List<Snippet> = buildList {
        if ("snip.python" in set && key in setOf("py", "pyw", "pyi")) addAll(PY)
        if ("snip.js" in set && key in setOf("js", "jsx", "ts", "tsx", "mjs", "cjs")) addAll(JS)
        if ("snip.html" in set && key in setOf("html", "htm")) addAll(HTML)
    }
}

/** Pure text commands behind the extensions. Tested on the JVM. */
object TextTools {
    /** Removes spaces and tabs at line ends. The line [keepLine] (0-based, the one being typed on) is left alone. */
    fun trimTrailing(text: String, keepLine: Int = -1): String {
        val lines = text.split("\n")
        return lines.mapIndexed { i, l ->
            if (i == keepLine) l else {
                val cr = l.endsWith("\r")
                val body = if (cr) l.dropLast(1) else l
                body.trimEnd(' ', '\t') + if (cr) "\r" else ""
            }
        }.joinToString("\n")
    }

    fun ensureFinalNewline(text: String): String = if (text.isEmpty() || text.endsWith("\n")) text else text + "\n"

    /** What a save writes: applies the installed save-time extensions. */
    fun onSave(text: String, enabled: Set<String>, caretLine: Int): String {
        var t = text
        if ("tool.trim" in enabled) t = trimTrailing(t, caretLine)
        if ("tool.finalnl" in enabled) t = ensureFinalNewline(t)
        return t
    }

    fun lineOfOffset(text: String, offset: Int): Int = text.substring(0, offset.coerceIn(0, text.length)).count { it == '\n' }

    /** Start of the first and end (before its newline) of the last line touched by the selection. */
    private fun block(text: String, s: Int, e: Int): Pair<Int, Int> {
        val a = text.lastIndexOf('\n', (minOf(s, e) - 1).coerceAtLeast(-1)) + 1
        val endAt = maxOf(s, e).let { if (it > minOf(s, e) && it > 0 && text[it - 1] == '\n') it - 1 else it }
        val b = text.indexOf('\n', endAt).let { if (it < 0) text.length else it }
        return a to b
    }

    private fun mapLines(text: String, s: Int, e: Int, wholeIfCollapsed: Boolean, f: (List<String>) -> List<String>): EditState {
        val (a, b) = if (s == e && wholeIfCollapsed) 0 to text.length else block(text, s, e)
        val out = f(text.substring(a, b).split("\n")).joinToString("\n")
        val t = text.substring(0, a) + out + text.substring(b)
        return EditState(t, a, a + out.length)
    }

    fun sortLines(text: String, s: Int, e: Int): EditState =
        mapLines(text, s, e, true) { l -> l.sortedWith(compareBy({ it.lowercase() }, { it })) }

    fun dedupeLines(text: String, s: Int, e: Int): EditState =
        mapLines(text, s, e, true) { l -> val seen = HashSet<String>(); l.filter { seen.add(it) } }

    /** Upper or lower case for the selection; null when nothing is selected. */
    fun changeCase(text: String, s: Int, e: Int, upper: Boolean): EditState? {
        if (s == e) return null
        val a = minOf(s, e); val b = maxOf(s, e)
        val mid = text.substring(a, b).let { if (upper) it.uppercase() else it.lowercase() }
        return EditState(text.substring(0, a) + mid + text.substring(b), a, a + mid.length)
    }

    /** Copies the caret's line below it; the caret moves to the same column on the copy. */
    fun duplicateLine(text: String, caret: Int): EditState {
        val c = caret.coerceIn(0, text.length)
        val a = text.lastIndexOf('\n', c - 1) + 1
        val b = text.indexOf('\n', c).let { if (it < 0) text.length else it }
        val line = text.substring(a, b)
        return EditState(text.substring(0, b) + "\n" + line + text.substring(b), b + 1 + (c - a), b + 1 + (c - a))
    }

    /** Comments or uncomments the lines of the selection with [prefix] ("#", "//", "--"). */
    fun toggleComment(text: String, s: Int, e: Int, prefix: String): EditState {
        val (a, b) = block(text, s, e)
        val lines = text.substring(a, b).split("\n")
        val live = lines.filter { it.isNotBlank() }
        val allCommented = live.isNotEmpty() && live.all { it.trimStart().startsWith(prefix) }
        val indent = live.minOfOrNull { l -> l.length - l.trimStart().length } ?: 0
        val out = lines.map { l ->
            when {
                l.isBlank() -> l
                allCommented -> {
                    val lead = l.length - l.trimStart().length
                    val rest = l.substring(lead + prefix.length)
                    l.substring(0, lead) + (if (rest.startsWith(" ")) rest.drop(1) else rest)
                }
                else -> l.substring(0, indent) + prefix + " " + l.substring(indent)
            }
        }.joinToString("\n")
        val t = text.substring(0, a) + out + text.substring(b)
        if (s == e) {
            val delta = out.length - (b - a)
            return EditState(t, (s + delta).coerceIn(a, a + out.length), (s + delta).coerceIn(a, a + out.length))
        }
        return EditState(t, a, a + out.length)
    }

    /** Pretty or compact JSON, or null when the text is not valid JSON. */
    fun json(text: String, pretty: Boolean): String? =
        try { Json.stringify(Json.parse(text), pretty) + if (pretty) "\n" else "" } catch (e: JsonException) { null }

    /** Inserts a snippet at the selection. The "$0" marker becomes the caret. */
    fun insert(text: String, s: Int, e: Int, body: String): EditState {
        val a = minOf(s, e); val b = maxOf(s, e)
        val m = body.indexOf("\$0")
        val clean = body.replace("\$0", "")
        val caret = a + if (m >= 0) m else clean.length
        return EditState(text.substring(0, a) + clean + text.substring(b), caret, caret)
    }

    /** Offsets of brackets in code (not in strings or comments) with their nesting depth; an unmatched closing bracket is skipped. */
    fun bracketDepths(text: String, spans: List<Span>): List<Pair<Int, Int>> {
        val skip = BooleanArray(text.length)
        for (sp in spans) if (sp.tok == SynTok.COMMENT || sp.tok == SynTok.STRING) for (i in sp.start until minOf(sp.end, text.length)) skip[i] = true
        val out = ArrayList<Pair<Int, Int>>()
        val stack = ArrayList<Char>()
        for (i in text.indices) {
            if (skip[i]) continue
            when (val ch = text[i]) {
                '(', '[', '{' -> { out += i to stack.size; stack += ch }
                ')', ']', '}' -> {
                    val open = when (ch) { ')' -> '('; ']' -> '['; else -> '{' }
                    if (stack.isNotEmpty() && stack.last() == open) { stack.removeAt(stack.lastIndex); out += i to stack.size }
                }
            }
        }
        return out
    }

    private val TODO_RE = Regex("\\b(TODO|FIXME|NOTE|HACK|XXX)\\b")

    /** Ranges of TODO-style words inside comments. */
    fun todoRanges(text: String, spans: List<Span>): List<IntRange> = buildList {
        for (sp in spans) if (sp.tok == SynTok.COMMENT) {
            val part = text.substring(sp.start, minOf(sp.end, text.length))
            for (m in TODO_RE.findAll(part)) add((sp.start + m.range.first)..(sp.start + m.range.last))
        }
    }
}

/** The commands of the palette, as plain data so the screen only has to show them. */
class Command(val title: String, val group: String, val run: () -> Unit)

/** Search in the files of a project: one hit per matching line. */
class Hit(val file: java.io.File, val line: Int, val text: String)

object ProjectSearch {
    private val SKIP = setOf("build", ".git", ".gradle", ".idea", ".appbuilder", "node_modules", ".dart_tool", "__pycache__", ".venv", "venv")

    /** Plain, case-insensitive search of the text files below [root] (under 1 MB, no binaries). Stops at [limit] hits. */
    fun search(root: java.io.File, query: String, limit: Int = 200): List<Hit> {
        val q = query.trim()
        if (q.length < 2) return emptyList()
        val out = ArrayList<Hit>()
        root.walkTopDown().onEnter { it.name !in SKIP }.forEach { f ->
            if (out.size >= limit || !f.isFile || f.length() > 1_000_000) return@forEach
            val text = runCatching { f.readText() }.getOrNull() ?: return@forEach
            if (text.indexOf('\u0000') >= 0) return@forEach
            var n = 0
            for (line in text.lineSequence()) {
                n++
                if (line.contains(q, ignoreCase = true)) { out += Hit(f, n, line.trim().take(160)); if (out.size >= limit) break }
            }
        }
        return out
    }
}
