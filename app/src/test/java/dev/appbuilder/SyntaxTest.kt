package dev.appbuilder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyntaxTest {
    private fun toks(key: String, src: String) = Syntax.spans(key, src).map { src.substring(it.start, it.end) to it.tok }

    @Test fun languageKeyComesFromTheFileName() {
        assertEquals("py", Syntax.key("main.py")); assertEquals("tsx", Syntax.key("App.TSX"))
        assertEquals("dockerfile", Syntax.key("Dockerfile")); assertEquals("dockerfile", Syntax.key("Dockerfile.dev"))
        assertEquals("makefile", Syntax.key("Makefile")); assertEquals("gitignore", Syntax.key(".gitignore")); assertEquals("env", Syntax.key(".env"))
        assertEquals("", Syntax.key("LICENSE"))
        assertTrue(Syntax.supported("py") && Syntax.supported("html") && Syntax.supported("css") && Syntax.supported("md"))
        assertFalse(Syntax.supported("zzz"))
    }

    @Test fun pythonComment_string_keyword_decorator_triple() {
        val t = toks("py", "@app.route('/x')\ndef f(self):  # note\n    \"\"\"doc\n    more\"\"\"\n    return None, 42")
        assertTrue("@app" to SynTok.KEYWORD in t)
        assertTrue("'/x'" to SynTok.STRING in t)
        assertTrue("def" to SynTok.KEYWORD in t); assertTrue("self" to SynTok.KEYWORD in t)
        assertTrue("# note" to SynTok.COMMENT in t)
        assertTrue("\"\"\"doc\n    more\"\"\"" to SynTok.STRING in t)
        assertTrue("None" to SynTok.KEYWORD in t); assertTrue("42" to SynTok.NUMBER in t)
        assertFalse(t.any { it.first.startsWith("//") })
    }

    @Test fun pythonHashInsideStringIsNotAComment() {
        val t = toks("py", "x = \"a # b\"  # real")
        assertTrue("\"a # b\"" to SynTok.STRING in t); assertTrue("# real" to SynTok.COMMENT in t)
        assertFalse(t.any { it.second == SynTok.COMMENT && it.first.contains("b\"") })
    }

    @Test fun javascriptTemplateStringsAndBlockComments() {
        val t = toks("js", "const a = `x\ny`; /* c */ let B = 0x1F; // end")
        assertTrue("`x\ny`" to SynTok.STRING in t); assertTrue("/* c */" to SynTok.COMMENT in t); assertTrue("// end" to SynTok.COMMENT in t)
        assertTrue("const" to SynTok.KEYWORD in t); assertTrue("0x1F" to SynTok.NUMBER in t); assertTrue("B" to SynTok.TYPE in t)
    }

    @Test fun cRustGoSwiftKeywords() {
        assertTrue("struct" to SynTok.KEYWORD in toks("c", "struct A { int x; };"))
        assertTrue("fn" to SynTok.KEYWORD in toks("rs", "pub fn main() {}")); assertTrue("pub" to SynTok.KEYWORD in toks("rs", "pub fn main() {}"))
        assertTrue("func" to SynTok.KEYWORD in toks("go", "func main() {}")); assertTrue("`raw`" to SynTok.STRING in toks("go", "x := `raw`"))
        assertTrue("guard" to SynTok.KEYWORD in toks("swift", "guard let x = y else { return }"))
        assertTrue("class" to SynTok.KEYWORD in toks("kt", "class A")); assertTrue("@Test" to SynTok.KEYWORD in toks("java", "@Test void f(){}"))
    }

    @Test fun shellVariablesAndHashComments() {
        val t = toks("sh", "if [ -n \"\$HOME\" ]; then echo \${X}; fi # done")
        assertTrue("if" to SynTok.KEYWORD in t); assertTrue("fi" to SynTok.KEYWORD in t); assertTrue("# done" to SynTok.COMMENT in t)
        assertTrue("\${X}" to SynTok.TYPE in t)
    }

    @Test fun sqlKeywordsIgnoreCase() {
        val t = toks("sql", "SELECT a FROM t where x = 1 -- c")
        assertTrue("SELECT" to SynTok.KEYWORD in t); assertTrue("FROM" to SynTok.KEYWORD in t); assertTrue("where" to SynTok.KEYWORD in t); assertTrue("-- c" to SynTok.COMMENT in t)
    }

    @Test fun jsonKeysAreKeywordsAndValuesStrings() {
        val t = toks("json", "{\"name\": \"kiln\", \"n\": 3, \"ok\": true}")
        assertTrue("\"name\"" to SynTok.KEYWORD in t); assertTrue("\"kiln\"" to SynTok.STRING in t)
        assertTrue("true" to SynTok.KEYWORD in t); assertTrue("3" to SynTok.NUMBER in t)
        assertFalse("\"name\"" to SynTok.STRING in t)
    }

    @Test fun yamlKeysAndComments() {
        val t = toks("yml", "name: ci\non:\n  push: true  # go\nlist:\n  - a: 1")
        assertTrue("name" to SynTok.KEYWORD in t); assertTrue("push" to SynTok.KEYWORD in t); assertTrue("a" to SynTok.KEYWORD in t)
        assertTrue("# go" to SynTok.COMMENT in t); assertTrue("true" to SynTok.KEYWORD in t)
    }

    @Test fun markupCssAndMarkdown() {
        val x = toks("html", "<div class=\"a\"><!-- c --></div>")
        assertTrue("<div" to SynTok.TYPE in x); assertTrue("class" to SynTok.KEYWORD in x); assertTrue("\"a\"" to SynTok.STRING in x); assertTrue("<!-- c -->" to SynTok.COMMENT in x)
        val c = toks("css", "a.b { color: #fff; margin: 4px; } /* z */ @media (x) {}")
        assertTrue("color" to SynTok.KEYWORD in c); assertTrue("#fff" to SynTok.NUMBER in c); assertTrue("4px" to SynTok.NUMBER in c)
        assertTrue("/* z */" to SynTok.COMMENT in c); assertTrue("@media" to SynTok.KEYWORD in c)
        val m = toks("md", "# Title\ntext `code` [l](u)\n- item")
        assertTrue("# Title" to SynTok.KEYWORD in m); assertTrue("`code`" to SynTok.STRING in m); assertTrue("[l](u)" to SynTok.TYPE in m)
    }

    @Test fun unknownLanguageStaysPlainAndHugeFilesAreSkipped() {
        assertTrue(Syntax.spans("zzz", "def x").isEmpty())
        assertTrue(Syntax.spans("py", "a".repeat(200_001)).isEmpty())
    }

    @Test fun indentUnitPerLanguage() {
        assertEquals("\t", Syntax.indentUnit("go")); assertEquals("\t", Syntax.indentUnit("makefile"))
        assertEquals("    ", Syntax.indentUnit("py")); assertEquals("  ", Syntax.indentUnit("js")); assertEquals("  ", Syntax.indentUnit("yml"))
        assertEquals("#", Syntax.lineComment("py")); assertEquals("//", Syntax.lineComment("kt")); assertEquals(null, Syntax.lineComment("json"))
    }

    @Test fun pythonNewlineAfterColonIndentsAndFallbackUnitIsUsed() {
        val r = AutoIndent.onNewline("def f():\n", 9, "py", "    ")
        assertEquals("def f():\n    ", r.text); assertEquals(13, r.selStart)
        val none = AutoIndent.onNewline("x = 1:\n", 7, "kt", "    ")
        assertEquals("x = 1:\n", none.text)
        assertEquals("\t", AutoIndent.detectUnit("a\nb\n", "\t"))
        assertEquals("    ", AutoIndent.detectUnit("a\n    b\n    c\n    d\n"))
        assertEquals("  ", AutoIndent.detectUnit("a\n  b\nc\n  d\ne\n  f\n", "\t"))
    }

    @Test fun statusBarLabels() {
        assertEquals("Python", Syntax.label("py")); assertEquals("C++", Syntax.label("cpp")); assertEquals("Text", Syntax.label("zzz")); assertEquals("Text", Syntax.label(""))
        assertEquals("Spaces: 4", Syntax.indentLabel("    ")); assertEquals("Spaces: 2", Syntax.indentLabel("  ")); assertEquals("Tabs", Syntax.indentLabel("\t"))
    }

    // ---- indent guides ----

    private fun gl(text: String, unit: String = "    ") = IndentGuides.compute(text, unit).map { Triple(it.level, it.fromLine, it.toLine) }

    @Test fun guidesFollowNestedBlocks() {
        val g = gl("def f():\n    if x:\n        a()\n        b()\n    c()\nz()")
        assertTrue(Triple(0, 1, 4) in g)    // the function body
        assertTrue(Triple(1, 2, 3) in g)    // the if body
        assertEquals(2, g.size)
    }

    @Test fun blankLinesInsideABlockKeepTheGuide() {
        val g = gl("a:\n    x\n\n    y\nz")
        assertEquals(listOf(Triple(0, 1, 3)), g)
        assertEquals(emptyList<Triple<Int, Int, Int>>(), gl("a\n\n\nb"))
    }

    @Test fun guidesUnderTabsAndTwoSpaceFiles() {
        assertEquals(listOf(Triple(0, 1, 2), Triple(1, 2, 2)), gl("f {\n\ta\n\t\tb\n}", "\t").sortedBy { it.first })
        assertEquals(listOf(Triple(0, 1, 1)), gl("a\n  b\nc", "  "))
        val g = IndentGuides.compute("a\n  b\n    c\nd", "  ")
        assertEquals(setOf(0, 1), g.map { it.level }.toSet())
        assertEquals(2, g.first { it.level == 1 }.refLine)
    }

    @Test fun guidesAreCappedForHugeFiles() {
        val big = (1..20000).joinToString("\n") { "    x" }
        assertTrue(IndentGuides.compute(big, "    ").all { it.toLine < 6000 })
    }
}
