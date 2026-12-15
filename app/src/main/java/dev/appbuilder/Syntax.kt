package dev.appbuilder

enum class SynTok { COMMENT, STRING, KEYWORD, TYPE, NUMBER }

class Span(val start: Int, val end: Int, val tok: SynTok) {
    override fun toString() = "$tok[$start,$end)"
}

/**
 * Syntax colouring for many languages without any Android or Compose class. One table of language families
 * (keywords, comment and string styles) produces one cached regex per family; unknown files are shown plain.
 */
object Syntax {
    private class Lang(
        val keywords: String,
        val line: List<String> = listOf("//"),
        val block: Boolean = true,
        val triple: Boolean = false,
        val backtick: Boolean = false,
        val singleQuote: Boolean = true,
        val types: Boolean = true,
        val at: Boolean = true,
        val ignoreCase: Boolean = false,
        val dollar: Boolean = false,
    )

    private fun kw(s: String) = s.trim().split(Regex("\\s+")).joinToString("|")

    private val JVM = Lang(kw("""package import class interface object fun val var override private public protected internal if else when for while do return true false null
        this super is as in new static final void extends implements throw throws try catch finally companion data sealed enum abstract open lateinit by suspend const typealias
        plugins dependencies android int long boolean double float char byte short instanceof switch case default break continue synchronized volatile transient native
        def trait with it init constructor where inline reified operator infix tailrec vararg out annotation"""))
    private val C = Lang(kw("""auto break case char const continue default do double else enum extern float for goto if inline int long register restrict return short signed sizeof static struct
        switch typedef union unsigned void volatile while class namespace template typename public private protected virtual override new delete using this true false nullptr bool try catch throw
        constexpr noexcept operator friend explicit mutable final include define ifdef ifndef endif pragma string var foreach in is as base abstract sealed readonly async await get set"""), at = false)
    private val GO = Lang(kw("""break case chan const continue default defer else fallthrough for func go goto if import interface map package range return select struct switch type var true false nil iota
        int int8 int16 int32 int64 uint uint8 uint16 uint32 uint64 float32 float64 string bool byte rune error any"""), at = false, backtick = true, singleQuote = true)
    private val RUST = Lang(kw("""as async await break const continue crate dyn else enum extern false fn for if impl in let loop match mod move mut pub ref return self Self static struct super trait true type
        unsafe use where while i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 bool char str String Vec Option Result Box macro_rules"""), at = false)
    private val PY = Lang(kw("""False None True and as assert async await break class continue def del elif else except finally for from global if import in is lambda nonlocal not or pass raise return try while with
        yield self cls match case print len range int str float bool list dict set tuple"""), line = listOf("#"), block = false, triple = true)
    private val JS = Lang(kw("""var let const function return if else for while do switch case default break continue new delete typeof instanceof in of this super class extends import export from as async await
        yield try catch finally throw null undefined true false void static get set constructor interface type enum implements namespace declare readonly abstract public private protected keyof
        number string boolean any never unknown object symbol bigint"""), backtick = true)
    private val SWIFT = Lang(kw("""import class struct enum protocol extension func var let if else guard switch case default for while repeat return break continue in is as try catch throw throws rethrows defer
        init deinit self Self super nil true false public private fileprivate internal open static final lazy weak unowned override mutating async await some any where associatedtype typealias"""))
    private val DART = Lang(kw("""abstract as assert async await base break case catch class const continue covariant default deferred do dynamic else enum export extends extension external factory false final finally for
        Function get hide if implements import in interface is late library mixin new null of on operator part required rethrow return sealed set show static super switch sync this throw true try typedef var void when while with yield
        int double num String bool List Map Set Future Stream Iterable Object Never Null Type Record Duration DateTime"""), triple = true)
    private val PHP = Lang(kw("""abstract and array as break callable case catch class clone const continue declare default do echo else elseif empty enddeclare endfor endforeach endif endswitch endwhile extends final
        finally fn for foreach function global goto if implements include include_once instanceof insteadof interface isset list match namespace new null or print private protected public require require_once return static
        switch throw trait true false try unset use var while xor yield"""), line = listOf("//", "#"), at = false, dollar = true)
    private val RUBY = Lang(kw("""alias and begin break case class def defined do else elsif end ensure false for if in module next nil not or redo rescue retry return self super then true undef unless until when while yield
        require require_relative attr_accessor attr_reader attr_writer puts lambda proc"""), line = listOf("#"), block = false, at = false)
    private val LUA = Lang(kw("""and break do else elseif end false for function goto if in local nil not or repeat return then true until while self require"""), line = listOf("--"), block = false, at = false, types = false)
    private val SH = Lang(kw("""if then else elif fi case esac for select while until do done in function time coproc return exit break continue export local readonly declare unset shift source alias echo cd set eval exec
        trap test true false read printf"""), line = listOf("#"), block = false, backtick = true, at = false, types = false, dollar = true)
    private val SQL = Lang(kw("""select from where and or not null insert into values update set delete create table alter drop index view primary key foreign references join inner left right outer full cross on as group by order
        having limit offset union all distinct case when then else end like in is between exists asc desc default constraint unique check begin commit rollback transaction int integer varchar text boolean date timestamp
        float double decimal serial with returning"""), line = listOf("--"), ignoreCase = true, at = false, types = false)
    private val CONF = Lang(kw("true false null yes no on off"), line = listOf("#", ";"), block = false, at = false, types = false)
    private val GRADLE_PROPS = CONF
    private val YAML = Lang(kw("true false null yes no on off"), line = listOf("#"), block = false, at = false, types = false)
    private val MAKE = Lang(kw("""ifeq ifneq ifdef ifndef else endif include define endef export override .PHONY all clean"""), line = listOf("#"), block = false, at = false, types = false, dollar = true)
    private val DOCKER = Lang(kw("""FROM RUN CMD LABEL EXPOSE ENV ADD COPY ENTRYPOINT VOLUME USER WORKDIR ARG ONBUILD STOPSIGNAL HEALTHCHECK SHELL AS"""), line = listOf("#"), block = false, at = false, types = false, dollar = true)
    private val JSON = Lang(kw("true false null"), line = emptyList(), block = false, singleQuote = false, at = false, types = false)

    private val byExt: Map<String, Lang> = buildMap {
        for (e in listOf("kt", "kts", "java", "gradle", "groovy", "scala")) put(e, JVM)
        for (e in listOf("c", "h", "cc", "cpp", "cxx", "hpp", "hh", "cs", "m", "mm", "cu", "proto", "glsl")) put(e, C)
        put("go", GO); put("rs", RUST); put("swift", SWIFT); put("dart", DART); put("php", PHP); put("rb", RUBY); put("lua", LUA)
        for (e in listOf("py", "pyw", "pyi", "gyp")) put(e, PY)
        for (e in listOf("js", "mjs", "cjs", "jsx", "ts", "tsx", "mts", "cts", "vue", "svelte")) put(e, JS)
        for (e in listOf("sh", "bash", "zsh", "ksh", "fish", "bat_unix")) put(e, SH)
        put("sql", SQL); put("mk", MAKE); put("makefile", MAKE); put("dockerfile", DOCKER)
        for (e in listOf("properties", "toml", "ini", "conf", "cfg", "env", "editorconfig", "gitignore", "gitattributes")) put(e, CONF)
        put("yaml", YAML); put("yml", YAML); put("json", JSON); put("jsonc", JSON); put("json5", JSON)
    }

    private val MARKUP = setOf("xml", "html", "htm", "svg", "xhtml", "xaml", "plist", "iml", "manifest")
    private val STYLE = setOf("css", "scss", "less")
    private val MARKDOWN = setOf("md", "markdown", "mdx", "txt_md")

    /** The language key for a file name: its extension, or the name itself for Dockerfile, Makefile and dot files. */
    fun key(fileName: String): String {
        val n = fileName.lowercase()
        if (n == "dockerfile" || n.startsWith("dockerfile.")) return "dockerfile"
        if (n == "makefile" || n == "gnumakefile") return "makefile"
        if (n.startsWith(".") && '.' !in n.drop(1)) return n.drop(1)           // .gitignore, .env, .editorconfig
        return n.substringAfterLast('.', "")
    }

    fun supported(key: String): Boolean = key in byExt || key in MARKUP || key in STYLE || key in MARKDOWN

    private val cache = HashMap<Lang, Regex>()

    private fun regexFor(l: Lang): Regex = synchronized(cache) {
        cache.getOrPut(l) {
            val comments = ArrayList<String>()
            if (l.block) comments += "/\\*[\\s\\S]*?\\*/"
            for (p in l.line) comments += Regex.escape(p) + "[^\\n]*"
            val strings = ArrayList<String>()
            if (l.triple) { strings += "\"\"\"[\\s\\S]*?\"\"\""; strings += "'''[\\s\\S]*?'''" }
            if (l.block && !l.triple && l.line.contains("//")) strings += "\"\"\"[\\s\\S]*?\"\"\""
            strings += "\"(?:\\\\.|[^\"\\\\\\n])*\""
            if (l.singleQuote) strings += "'(?:\\\\.|[^'\\\\\\n])*'"
            if (l.backtick) strings += "`(?:\\\\.|[^`\\\\])*`"
            val third = buildString {
                append(if (l.at) "(@\\w+)" else "((?!x)x)")        // group 3: annotations/decorators, or never
            }
            val kwPart = if (l.ignoreCase) "(?i:\\b(${l.keywords})\\b)" else "\\b(${l.keywords})\\b"
            val typePart = if (l.types) "\\b([A-Z]\\w*)\\b" else "((?!x)x)"
            val dollar = if (l.dollar) "|(\\$\\{?\\w+\\}?)" else "|((?!x)x)"
            Regex("(${comments.joinToString("|").ifEmpty { "(?!x)x" }})|(${strings.joinToString("|")})|$third|$kwPart|$typePart|(\\b0[xX][0-9a-fA-F_]+\\b|\\b\\d[\\d_]*\\.?\\d*(?:[eE][+-]?\\d+)?[fFLlUu]*\\b)$dollar",
                RegexOption.MULTILINE)
        }
    }

    private val XML = Regex("(<!--[\\s\\S]*?-->)|(\"[^\"]*\"|'[^']*')|(</?[\\w.:-]+|/?>)|([\\w:.-]+(?==))|(&\\w+;)")
    private val CSS = Regex("(/\\*[\\s\\S]*?\\*/)|(\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*')|(@[\\w-]+)|(--[\\w-]+|[a-z-]+(?=\\s*:))|(#[0-9a-fA-F]{3,8}\\b)|([.#][A-Za-z_][\\w-]*)|(\\b\\d+(?:\\.\\d+)?(?:px|em|rem|%|vh|vw|s|ms|deg|fr)?)")
    private val MD = Regex("(?m)(^#{1,6} .*$)|(```[\\s\\S]*?```|`[^`\\n]+`)|(\\[[^\\]\\n]*]\\([^)\\n]*\\))|(^\\s*(?:[-*+]|\\d+\\.) )|(\\*\\*[^*\\n]+\\*\\*)")
    private val YAML_KEY = Regex("(?m)^\\s*(?:- )?([\\w.\\-/\"']+)(?=\\s*:(?:\\s|$))")

    fun spans(key: String, src: String): List<Span> {
        if (src.length > 200_000) return emptyList()
        val out = ArrayList<Span>()
        fun add(m: MatchResult, t: SynTok) { out += Span(m.range.first, m.range.last + 1, t) }
        when {
            key in MARKUP -> for (m in XML.findAll(src)) add(m, when {
                m.groups[1] != null -> SynTok.COMMENT; m.groups[2] != null -> SynTok.STRING; m.groups[3] != null -> SynTok.TYPE
                m.groups[4] != null -> SynTok.KEYWORD; else -> SynTok.NUMBER })
            key in STYLE -> for (m in CSS.findAll(src)) add(m, when {
                m.groups[1] != null -> SynTok.COMMENT; m.groups[2] != null -> SynTok.STRING; m.groups[3] != null -> SynTok.KEYWORD
                m.groups[4] != null -> SynTok.KEYWORD; m.groups[5] != null -> SynTok.NUMBER; m.groups[6] != null -> SynTok.TYPE; else -> SynTok.NUMBER })
            key in MARKDOWN -> for (m in MD.findAll(src)) add(m, when {
                m.groups[1] != null -> SynTok.KEYWORD; m.groups[2] != null -> SynTok.STRING; m.groups[3] != null -> SynTok.TYPE
                m.groups[4] != null -> SynTok.KEYWORD; else -> SynTok.TYPE })
            else -> {
                val l = byExt[key] ?: return emptyList()
                // YAML keys first, then everything else on top (comments and strings win because they come later in the list).
                if (l === YAML) for (m in YAML_KEY.findAll(src)) { val g = m.groups[1]!!; out += Span(g.range.first, g.range.last + 1, SynTok.KEYWORD) }
                if (l === JSON) for (m in Regex("\"(?:\\\\.|[^\"\\\\\\n])*\"(?=\\s*:)").findAll(src)) add(m, SynTok.KEYWORD)
                for (m in regexFor(l).findAll(src)) {
                    val t = when {
                        m.groups[1] != null -> SynTok.COMMENT
                        m.groups[2] != null -> SynTok.STRING
                        m.groups[3] != null -> SynTok.KEYWORD
                        m.groups[4] != null -> SynTok.KEYWORD
                        m.groups[5] != null -> SynTok.TYPE
                        m.groups[6] != null -> SynTok.NUMBER
                        else -> SynTok.TYPE
                    }
                    if (l === JSON && t == SynTok.STRING && out.any { it.start == m.range.first && it.tok == SynTok.KEYWORD }) continue
                    out += Span(m.range.first, m.range.last + 1, t)
                }
            }
        }
        return out
    }

    private val names = mapOf(
        "kt" to "Kotlin", "kts" to "Kotlin", "java" to "Java", "gradle" to "Gradle", "groovy" to "Groovy", "scala" to "Scala",
        "py" to "Python", "pyw" to "Python", "pyi" to "Python", "js" to "JavaScript", "mjs" to "JavaScript", "cjs" to "JavaScript", "jsx" to "JSX",
        "ts" to "TypeScript", "tsx" to "TSX", "vue" to "Vue", "svelte" to "Svelte", "c" to "C", "h" to "C", "cpp" to "C++", "cc" to "C++", "cxx" to "C++", "hpp" to "C++",
        "cs" to "C#", "go" to "Go", "rs" to "Rust", "swift" to "Swift", "dart" to "Dart", "php" to "PHP", "rb" to "Ruby", "lua" to "Lua",
        "sh" to "Shell", "bash" to "Shell", "zsh" to "Shell", "sql" to "SQL", "json" to "JSON", "yaml" to "YAML", "yml" to "YAML",
        "xml" to "XML", "html" to "HTML", "htm" to "HTML", "svg" to "SVG", "css" to "CSS", "scss" to "SCSS", "less" to "Less", "md" to "Markdown",
        "toml" to "TOML", "properties" to "Properties", "ini" to "INI", "dockerfile" to "Dockerfile", "makefile" to "Makefile", "mk" to "Makefile", "proto" to "Proto",
    )

    /** Name shown in the status bar; plain text when the language is unknown. */
    fun label(key: String): String = names[key] ?: "Text"

    /** "Spaces: 4", "Spaces: 2" or "Tabs" for the status bar. */
    fun indentLabel(unit: String): String = if (unit == "\t") "Tabs" else "Spaces: ${unit.length}"

    /** What one Tab or one indent level inserts for this language. */
    fun indentUnit(key: String): String = when (key) {
        "go", "makefile", "mk" -> "\t"
        "dart" -> "  " // dart format uses two spaces
        "py", "pyw", "pyi", "kt", "kts", "java", "c", "h", "cc", "cpp", "cxx", "hpp", "cs", "rs", "swift", "php", "sql", "gradle", "groovy", "scala", "sh", "bash", "zsh" -> "    "
        else -> "  "
    }

    /** Block comment-free languages that open a block with a colon (Python) or "then/do" style keywords. */
    fun opensBlockWithColon(key: String): Boolean = key == "py" || key == "pyw" || key == "pyi" || key == "yaml" || key == "yml"

    /** The comment prefix used by "toggle comment", or null when the language has no line comment. */
    fun lineComment(key: String): String? = when (key) {
        in MARKUP, in MARKDOWN, "json", "jsonc", "json5" -> null
        in STYLE -> null
        else -> byExt[key]?.line?.firstOrNull()
    }
}

/** One vertical indent line: [level] 0 is the first indent column. Lines are 0-based and inclusive. */
class Guide(val level: Int, val fromLine: Int, val toLine: Int, val refLine: Int)

/** Computes the indent guides of a text. Pure, so it is tested without a screen. */
object IndentGuides {
    /** Leading columns of a line: a space is 1, a tab is [unitCols]. */
    fun columns(line: String, unitCols: Int): Int {
        var n = 0
        for (c in line) { if (c == ' ') n++ else if (c == '\t') n += unitCols else break }
        return n
    }

    /**
     * [unit] is the indent string of the file ("\t", two or four spaces). A line at depth d (columns / unit width) has guides
     * at levels 0 until d. Blank lines inside a block keep the guide going, using the shallower of their neighbours.
     */
    fun compute(text: String, unit: String, maxLines: Int = 6000, maxDepth: Int = 16): List<Guide> {
        val unitCols = if (unit == "\t") 1 else unit.length.coerceAtLeast(1)
        val lines = text.split('\n').let { if (it.size > maxLines) it.subList(0, maxLines) else it }
        val raw = IntArray(lines.size) { i -> if (lines[i].isBlank()) -1 else columns(lines[i], unitCols) / unitCols }
        val depth = raw.copyOf()
        var next = -1
        val nextDepth = IntArray(lines.size)
        for (i in lines.indices.reversed()) { if (raw[i] >= 0) next = raw[i]; nextDepth[i] = next }
        var prev = 0
        for (i in lines.indices) {
            if (raw[i] >= 0) prev = raw[i] else depth[i] = minOf(prev, maxOf(nextDepth[i], 0))
        }
        val out = ArrayList<Guide>()
        val start = IntArray(maxDepth) { -1 }
        val ref = IntArray(maxDepth) { -1 }
        fun close(level: Int, end: Int) {
            if (start[level] >= 0) { out += Guide(level, start[level], end, if (ref[level] >= 0) ref[level] else start[level]); start[level] = -1; ref[level] = -1 }
        }
        for (i in lines.indices) {
            val d = depth[i].coerceAtMost(maxDepth)
            for (lv in 0 until maxDepth) {
                if (lv < d) {
                    if (start[lv] < 0) start[lv] = i
                    if (ref[lv] < 0 && raw[i] >= 0) ref[lv] = i
                } else close(lv, i - 1)
            }
        }
        for (lv in 0 until maxDepth) close(lv, lines.lastIndex)
        return out
    }
}
