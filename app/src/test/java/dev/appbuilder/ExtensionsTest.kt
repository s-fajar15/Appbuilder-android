package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test

class ExtensionsTest {
    @Test fun parseDropsUnknown() {
        assertEquals(setOf("tool.trim", "theme.dracula"), Extensions.parse(" tool.trim, nope ,theme.dracula,"))
        assertEquals("theme.dracula,tool.trim", Extensions.format(setOf("tool.trim", "theme.dracula")))
    }
    @Test fun onlyOneTheme() {
        var s = Extensions.toggle(emptySet(), "theme.onedark")
        s = Extensions.toggle(s, "tool.todo")
        s = Extensions.toggle(s, "theme.monokai")
        assertEquals(setOf("tool.todo", "theme.monokai"), s)
        assertEquals("theme.monokai", Extensions.activeTheme(s)?.id)
        assertNull(Extensions.activeTheme(Extensions.toggle(s, "theme.monokai")))
        assertEquals(s, Extensions.toggle(s, "bogus"))
    }
    @Test fun everyThemeHasColours() {
        for (e in Extensions.catalog.filter { it.kind == ExtKind.THEME }) assertNotNull(e.id, Extensions.themes[e.id])
        assertEquals(Extensions.catalog.size, Extensions.catalog.map { it.id }.toSet().size)
    }
    @Test fun filterByNameKindAndText() {
        assertEquals(listOf("tool.todo"), Extensions.filter(Extensions.catalog, "todo").map { it.id })
        assertTrue(Extensions.filter(Extensions.catalog, "snippets").size >= 3)
        assertEquals(Extensions.catalog.size, Extensions.filter(Extensions.catalog, " ").size)
    }
    @Test fun snippetsFollowLanguage() {
        val s = setOf("snip.python", "snip.js")
        assertTrue(Extensions.snippetsFor(s, "py").isNotEmpty())
        assertTrue(Extensions.snippetsFor(s, "ts").isNotEmpty())
        assertTrue(Extensions.snippetsFor(s, "html").isEmpty())
        assertTrue(Extensions.snippetsFor(emptySet(), "py").isEmpty())
    }
    @Test fun trimKeepsTheCaretLine() {
        assertEquals("a\nb  \nc", TextTools.trimTrailing("a  \nb  \nc \t", 1))
        assertEquals("a\r\nb", TextTools.trimTrailing("a  \r\nb "))
    }
    @Test fun saveHooks() {
        assertEquals("a\n", TextTools.onSave("a ", setOf("tool.trim", "tool.finalnl"), -1))
        assertEquals("a ", TextTools.onSave("a ", emptySet(), -1))
        assertEquals("", TextTools.onSave("", setOf("tool.finalnl"), 0))
    }
    @Test fun sortAndDedupe() {
        assertEquals("a\nB\nc", TextTools.sortLines("c\nB\na", 0, 0).text)
        assertEquals("x\nb\nc", TextTools.sortLines("x\nc\nb", 2, 5).text)
        assertEquals("a\nb\nc", TextTools.dedupeLines("a\nb\na\nc\nb", 0, 0).text)
    }
    @Test fun caseOfSelection() {
        assertEquals("aBC d", TextTools.changeCase("abc d", 1, 3, true)!!.text)
        assertNull(TextTools.changeCase("abc", 1, 1, true))
        assertEquals("ABC", TextTools.changeCase("ABC", 0, 3, false)!!.text.uppercase())
    }
    @Test fun duplicate() {
        val r = TextTools.duplicateLine("one\ntwo\nthree", 5)
        assertEquals("one\ntwo\ntwo\nthree", r.text)
        assertEquals(9, r.selStart)
        assertEquals("a\na", TextTools.duplicateLine("a", 1).text)
    }
    @Test fun commentToggle() {
        val on = TextTools.toggleComment("x = 1\n    y = 2\n", 0, 12, "#")
        assertEquals("# x = 1\n#     y = 2\n", on.text.let { it })
        val off = TextTools.toggleComment(on.text, 0, on.text.length - 1, "#")
        assertEquals("x = 1\n    y = 2\n", off.text)
        assertEquals("  # a\n", TextTools.toggleComment("  a\n", 2, 2, "#").text)
        assertEquals("  a\n", TextTools.toggleComment("  # a\n", 4, 4, "#").text)
    }
    @Test fun jsonFormat() {
        assertEquals("{\n  \"a\": 1,\n  \"b\": [\n    1,\n    2\n  ]\n}\n", TextTools.json("{\"a\":1,\"b\":[1,2]}", true))
        assertEquals("{\"a\":1}", TextTools.json("{ \"a\" : 1 }", false))
        assertNull(TextTools.json("{oops", true))
    }
    @Test fun insertSnippet() {
        val r = TextTools.insert("ab", 1, 1, "f(\$0)")
        assertEquals("af()b", r.text)
        assertEquals(3, r.selStart)
        assertEquals("a!b", TextTools.insert("axb", 1, 2, "!").text)
    }
    @Test fun bracketDepthSkipsStringsAndComments() {
        val src = "f(a[1], \"(\") # )\n{"
        val d = TextTools.bracketDepths(src, Syntax.spans("py", src))
        assertEquals(listOf(1 to 0, 3 to 1, 5 to 1, 11 to 0), d.filter { it.first < 12 })
        assertEquals(1, d.count { it.first == src.indexOf('{') })
    }
    @Test fun unmatchedClosingIsIgnored() {
        assertTrue(TextTools.bracketDepths(")", emptyList()).isEmpty())
        assertEquals(listOf(0 to 0, 1 to 1, 2 to 1, 3 to 0), TextTools.bracketDepths("([])", emptyList()).let { it })
    }
    @Test fun todoOnlyInComments() {
        val src = "x = 'TODO'  # TODO fix\n# NOTE: a\n"
        val r = TextTools.todoRanges(src, Syntax.spans("py", src))
        assertEquals(listOf(src.indexOf("TODO fix")..src.indexOf("TODO fix") + 3, src.indexOf("NOTE")..src.indexOf("NOTE") + 3), r)
    }
    @Test fun projectSearch() {
        val d = java.nio.file.Files.createTempDirectory("ps").toFile()
        java.io.File(d, "a.py").writeText("import os\nprint('Hello')\n")
        java.io.File(d, "node_modules").mkdirs(); java.io.File(d, "node_modules/x.js").writeText("hello")
        java.io.File(d, "bin.dat").writeBytes(byteArrayOf(104, 101, 108, 108, 111, 0, 1))
        val r = ProjectSearch.search(d, "hello")
        assertEquals(1, r.size)
        assertEquals(2, r[0].line)
        assertTrue(ProjectSearch.search(d, "h").isEmpty())
        d.deleteRecursively()
    }
    @Test fun texts() {
        val t = ExtensionTexts.exact
        for (c in listOf(ExtMsg.TITLE, ExtMsg.SEARCH_HINT, ExtMsg.BROWSE, ExtMsg.INSTALL, ExtMsg.UNINSTALL, ExtMsg.NOTE, ExtMsg.PALETTE, ExtMsg.NO_RESULTS)) assertTrue(c, t.containsKey(c))
        for (e in Extensions.catalog) assertTrue(e.desc, t.containsKey(e.desc))
    }
}
