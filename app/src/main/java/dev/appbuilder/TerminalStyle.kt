package dev.appbuilder

/** One terminal color theme. Colors are 0xRRGGBB. [ansi] holds the 16 standard colors. */
class TermTheme(
    val id: String, val label: String, val bg: Int, val fg: Int, val cursor: Int,
    val accent: Int, val dir: Int, val branch: Int, val err: Int, val ansi: List<Int>,
)

object TermThemes {
    val all: List<TermTheme> = listOf(
        TermTheme("appbuilder", "App Builder", 0x0E1013, 0xC9CED6, 0xD4FF4F, 0xD4FF4F, 0x7CB7FF, 0xC792EA, 0xFF8E8E,
            listOf(0x0E1013, 0xFF8A80, 0x4CC27F, 0xF2C14E, 0x7CB7FF, 0xC792EA, 0x56D4DD, 0xC9CED6, 0x6B7684, 0xFFA79F, 0x7EE0A3, 0xFFD479, 0xA5CDFF, 0xDDB3F5, 0x8BE4EA, 0xFFFFFF)),
        TermTheme("ocean", "Ocean", 0x0F2230, 0xCFE3F2, 0x7CB7FF, 0x7CB7FF, 0x8BE4EA, 0xC792EA, 0xFF8A80,
            listOf(0x0F2230, 0xFF8A80, 0x7EE0A3, 0xF2C14E, 0x7CB7FF, 0xC792EA, 0x56D4DD, 0xCFE3F2, 0x4A6A82, 0xFFA79F, 0xA5F0C0, 0xFFD479, 0xA5CDFF, 0xDDB3F5, 0x8BE4EA, 0xFFFFFF)),
        TermTheme("solarized", "Solarized Dark", 0x002B36, 0x93A1A1, 0xB58900, 0xB58900, 0x268BD2, 0x6C71C4, 0xDC322F,
            listOf(0x073642, 0xDC322F, 0x859900, 0xB58900, 0x268BD2, 0xD33682, 0x2AA198, 0xEEE8D5, 0x002B36, 0xCB4B16, 0x586E75, 0x657B83, 0x839496, 0x6C71C4, 0x93A1A1, 0xFDF6E3)),
        TermTheme("dracula", "Dracula", 0x282A36, 0xF8F8F2, 0xBD93F9, 0xBD93F9, 0x8BE9FD, 0xFF79C6, 0xFF5555,
            listOf(0x21222C, 0xFF5555, 0x50FA7B, 0xF1FA8C, 0xBD93F9, 0xFF79C6, 0x8BE9FD, 0xF8F8F2, 0x6272A4, 0xFF6E6E, 0x69FF94, 0xFFFFA5, 0xD6ACFF, 0xFF92DF, 0xA4FFFF, 0xFFFFFF)),
        TermTheme("nord", "Nord", 0x2E3440, 0xD8DEE9, 0x88C0D0, 0x88C0D0, 0x81A1C1, 0xB48EAD, 0xBF616A,
            listOf(0x3B4252, 0xBF616A, 0xA3BE8C, 0xEBCB8B, 0x81A1C1, 0xB48EAD, 0x88C0D0, 0xE5E9F0, 0x4C566A, 0xBF616A, 0xA3BE8C, 0xEBCB8B, 0x81A1C1, 0xB48EAD, 0x8FBCBB, 0xECEFF4)),
        TermTheme("gruvbox", "Gruvbox", 0x282828, 0xEBDBB2, 0xFABD2F, 0xFABD2F, 0x83A598, 0xD3869B, 0xFB4934,
            listOf(0x282828, 0xCC241D, 0x98971A, 0xD79921, 0x458588, 0xB16286, 0x689D6A, 0xA89984, 0x928374, 0xFB4934, 0xB8BB26, 0xFABD2F, 0x83A598, 0xD3869B, 0x8EC07C, 0xEBDBB2)),
        TermTheme("monokai", "Monokai", 0x272822, 0xF8F8F2, 0xA6E22E, 0xA6E22E, 0x66D9EF, 0xAE81FF, 0xF92672,
            listOf(0x272822, 0xF92672, 0xA6E22E, 0xF4BF75, 0x66D9EF, 0xAE81FF, 0xA1EFE4, 0xF8F8F2, 0x75715E, 0xF92672, 0xA6E22E, 0xF4BF75, 0x66D9EF, 0xAE81FF, 0xA1EFE4, 0xF9F8F5)),
        TermTheme("matrix", "Matrix", 0x000000, 0x00FF66, 0x00FF66, 0x00FF66, 0x00C8FF, 0x00FF66, 0xFF4D4D,
            listOf(0x000000, 0xFF4D4D, 0x00FF66, 0xE6E600, 0x00C8FF, 0xFF66FF, 0x00FFFF, 0xC8FFD8, 0x2E5E40, 0xFF8080, 0x66FF99, 0xFFFF66, 0x66DDFF, 0xFF99FF, 0x66FFFF, 0xFFFFFF)),
        TermTheme("light", "Light", 0xF4F5F7, 0x1B1F24, 0x1B7F45, 0x1B7F45, 0x2B50C8, 0x7A3FC0, 0xC62828,
            listOf(0xF4F5F7, 0xC62828, 0x1B7F45, 0x9A6700, 0x2B50C8, 0x7A3FC0, 0x0E7C86, 0x3D444D, 0x6B7684, 0xE5484D, 0x2DA44E, 0xBF8700, 0x0969DA, 0x8250DF, 0x1B7C83, 0x1B1F24)),
    )
    fun byId(id: String): TermTheme = all.firstOrNull { it.id == id } ?: all.first()
}

/** What the person can change about the terminal. Stored as key=value lines. */
data class TermSettings(
    val name: String = "appbuilder",
    val style: String = "classic",        // minimal, compact, classic, twoline, plain
    val symbol: String = "❯",
    val fullPath: Boolean = false,
    val showGit: Boolean = true,
    val theme: String = "appbuilder",
    val fontSp: Int = 12,
    val cursor: String = "block",         // block, bar, underline
    val blink: Boolean = false,
    val startInProject: Boolean = true,
    val shell: String = "sh",             // sh or termux
    val quickRow: Boolean = true,
    val keepRunning: Boolean = true,
) {
    fun encode(): String = listOf(
        "name" to name, "style" to style, "symbol" to symbol, "fullPath" to fullPath, "showGit" to showGit, "theme" to theme,
        "fontSp" to fontSp, "cursor" to cursor, "blink" to blink, "startInProject" to startInProject, "shell" to shell,
        "quickRow" to quickRow, "keepRunning" to keepRunning,
    ).joinToString("\n") { "${it.first}=${it.second}" }

    companion object {
        val styles = listOf("minimal", "compact", "classic", "twoline", "plain")
        val symbols = listOf("$", "❯", "λ", ">", "#", "➜", "»")
        val cursors = listOf("block", "bar", "underline")
        val NAME_RE = Regex("^[A-Za-z0-9_-]{1,20}$")

        fun validateName(n: String): String? = if (NAME_RE.matches(n)) null else "Letters, numbers, - and _ (1 to 20)"

        /** Reads what [encode] wrote. Unknown keys and bad values fall back to the defaults, so an old or damaged file never breaks the terminal. */
        fun decode(text: String): TermSettings {
            val m = text.lines().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            val d = TermSettings()
            fun b(k: String, def: Boolean) = m[k]?.let { if (it == "true") true else if (it == "false") false else null } ?: def
            return TermSettings(
                name = m["name"]?.takeIf { validateName(it) == null } ?: d.name,
                style = m["style"]?.takeIf { it in styles } ?: d.style,
                symbol = m["symbol"]?.takeIf { it in symbols } ?: d.symbol,
                fullPath = b("fullPath", d.fullPath), showGit = b("showGit", d.showGit),
                theme = m["theme"]?.takeIf { t -> TermThemes.all.any { it.id == t } } ?: d.theme,
                fontSp = m["fontSp"]?.toIntOrNull()?.coerceIn(8, 28) ?: d.fontSp,
                cursor = m["cursor"]?.takeIf { it in cursors } ?: d.cursor,
                blink = b("blink", d.blink), startInProject = b("startInProject", d.startInProject),
                shell = m["shell"]?.takeIf { it == "sh" || it == "termux" } ?: d.shell,
                quickRow = b("quickRow", d.quickRow), keepRunning = b("keepRunning", d.keepRunning),
            )
        }
    }
}

/** A piece of the prompt with its color, for the preview in the settings screen. */
class PromptSeg(val text: String, val color: Int, val bold: Boolean = false)

object TerminalStyle {
    private fun rgb(c: Int) = "38;2;${(c shr 16) and 255};${(c shr 8) and 255};${c and 255}"

    /** The prompt as the settings preview draws it, for a sample folder and branch. */
    fun preview(s: TermSettings, t: TermTheme, dir: String = "~/main", branch: String? = "main", status: Int = 0): List<List<PromptSeg>> {
        val sym = PromptSeg(s.symbol + " ", t.accent, true)
        val name = PromptSeg(s.name, t.accent, true)
        val d = PromptSeg(if (s.fullPath) "/data/user/0/dev.appbuilder/files/Projects/main" else dir, t.dir)
        val sp = PromptSeg(" ", t.fg)
        return when (s.style) {
            "minimal" -> listOf(listOf(sym))
            "plain" -> listOf(listOf(d, sp, PromptSeg(s.symbol + " ", t.fg)))
            "compact" -> listOf(listOf(name, PromptSeg(":", t.fg), d, sp, sym))
            else -> {
                val head = mutableListOf(name, sp, d)
                if (s.showGit && branch != null) { head += sp; head += PromptSeg("⎇ $branch", t.branch) }
                if (status != 0) { head += sp; head += PromptSeg("✗ $status", t.err) }
                if (s.style == "twoline") listOf(head, listOf(sym)) else listOf(head + sp + sym)
            }
        }
    }

    private fun cursorCode(s: TermSettings): Int =
        (when (s.cursor) { "underline" -> 3; "bar" -> 5; else -> 1 }) + if (s.blink) 0 else 1

    /**
     * The startup file of the Android shell (mksh reads $ENV). It builds the prompt, draws the cursor shape and sets two aliases.
     * Written with § where the shell needs a dollar sign, so Kotlin does not read it as a template.
     */
    fun rc(s: TermSettings, t: TermTheme): String {
        val sym = s.symbol
        val body = """
# Generated by App Builder from Terminal settings. Changes here are overwritten.
ab_n='@NAME@'; ab_s='@SYM@'; ab_full=@FULL@; ab_git=@GIT@; ab_style=@STYLE@
c_name='1;@C_NAME@'; c_dir='@C_DIR@'; c_br='@C_BR@'; c_err='@C_ERR@'; c_sym='1;@C_SYM@'; c_dim='@C_DIM@'
ab_c() { printf '\001\033[%sm\001' "§1"; }
ab_r() { printf '\001\033[0m\001'; }
ab_prompt() {
  st=§1
  case "§ab_style" in
    minimal) ab_c "§c_sym"; printf '%s ' "§ab_s"; ab_r; return ;;
  esac
  ab_d=§PWD
  if [ "§ab_full" != 1 ]; then
    if [ -n "§HOME" ] && [ "§PWD" = "§HOME" ]; then ab_d='~'
    elif [ -n "§HOME" ] && [ "§{PWD#§HOME/}" != "§PWD" ]; then ab_d="~/§{PWD#§HOME/}"
    elif [ -n "§AB_PROJECTS" ] && [ "§PWD" = "§AB_PROJECTS" ]; then ab_d='~'
    elif [ -n "§AB_PROJECTS" ] && [ "§{PWD#§AB_PROJECTS/}" != "§PWD" ]; then ab_d="~/§{PWD#§AB_PROJECTS/}"
    else
      case "§PWD" in /*/*/*) p2=§{PWD%/*}; ab_d="…/§{p2##*/}/§{PWD##*/}" ;; esac
    fi
  fi
  case "§ab_style" in
    plain) ab_c "§c_dir"; printf '%s' "§ab_d"; ab_r; printf ' %s ' "§ab_s"; return ;;
    compact) ab_c "§c_name"; printf '%s' "§ab_n"; ab_r; printf ':'; ab_c "§c_dir"; printf '%s' "§ab_d"; ab_r; printf ' '; ab_c "§c_sym"; printf '%s ' "§ab_s"; ab_r; return ;;
  esac
  br=
  if [ "§ab_git" = 1 ]; then
    d=§PWD
    while [ -n "§d" ]; do
      if [ -f "§d/.git/HEAD" ]; then
        read h < "§d/.git/HEAD"
        case "§h" in "ref: refs/heads/"*) br=§{h#ref: refs/heads/} ;; *) br=detached ;; esac
        break
      fi
      d=§{d%/*}
    done
  fi
  ab_c "§c_name"; printf '%s' "§ab_n"; ab_r
  printf ' '; ab_c "§c_dir"; printf '%s' "§ab_d"; ab_r
  if [ -n "§br" ]; then printf ' '; ab_c "§c_br"; printf '⎇ %s' "§br"; ab_r; fi
  if [ "§st" != 0 ]; then printf ' '; ab_c "§c_err"; printf '✗ %s' "§st"; ab_r; fi
  if [ "§ab_style" = twoline ]; then printf '\n'; else printf ' '; fi
  ab_c "§c_sym"; printf '%s ' "§ab_s"; ab_r
}
PS1='§(ab_prompt §?)'
printf '\033[@CUR@ q'
ls --color=auto / >/dev/null 2>&1 && alias ls='ls --color=auto'
alias ll='ls -la'
alias ..='cd ..'
""".trimStart()
        return body.replace('§', '$')
            .replace("@NAME@", s.name).replace("@SYM@", sym)
            .replace("@FULL@", if (s.fullPath) "1" else "0").replace("@GIT@", if (s.showGit) "1" else "0").replace("@STYLE@", s.style)
            .replace("@C_NAME@", rgb(t.accent)).replace("@C_DIR@", rgb(t.dir)).replace("@C_BR@", rgb(t.branch)).replace("@C_ERR@", rgb(t.err))
            .replace("@C_SYM@", rgb(t.accent)).replace("@C_DIM@", rgb(t.ansi[8]))
            .replace("@CUR@", cursorCode(s).toString())
    }

    /** The prompt for bash in the Termux shell, which reads PS1 from the environment. */
    fun bashPs1(s: TermSettings, t: TermTheme): String {
        fun c(col: Int, bold: Boolean = false) = "\\[\\e[${if (bold) "1;" else ""}${rgb(col)}m\\]"
        val r = "\\[\\e[0m\\]"
        val sym = "${c(t.accent, true)}${s.symbol}$r "
        return when (s.style) {
            "minimal" -> sym
            "plain" -> "${c(t.dir)}\\w$r ${s.symbol} "
            "compact" -> "${c(t.accent, true)}${s.name}$r:${c(t.dir)}\\w$r $sym"
            "twoline" -> "${c(t.accent, true)}${s.name}$r ${c(t.dir)}\\w$r\\n$sym"
            else -> "${c(t.accent, true)}${s.name}$r ${c(t.dir)}\\w$r $sym"
        }
    }

    /** Termux color scheme properties for [t]. */
    fun colorProps(t: TermTheme): Map<String, String> {
        fun hex(c: Int) = "#%06X".format(c)
        val m = linkedMapOf("foreground" to hex(t.fg), "background" to hex(t.bg), "cursor" to hex(t.cursor))
        t.ansi.forEachIndexed { i, c -> m["color$i"] = hex(c) }
        return m
    }
}
