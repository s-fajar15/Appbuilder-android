package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class TerminalStyleTest {
    @Test fun roundTrip() {
        val s = TermSettings(name = "Kyjar15", style = "twoline", symbol = "λ", fullPath = true, showGit = false, theme = "dracula", fontSp = 15, cursor = "bar", blink = true, startInProject = false, shell = "termux", quickRow = false, keepRunning = false)
        assertEquals(s, TermSettings.decode(s.encode()))
    }
    @Test fun badValuesFallBack() {
        val d = TermSettings.decode("name=bad name!\nstyle=zzz\nsymbol=Q\ntheme=nope\nfontSp=999\ncursor=x\nshell=bash\nfullPath=maybe\nnoise")
        assertEquals(TermSettings(fontSp = 28), d)
        assertEquals(TermSettings(), TermSettings.decode(""))
    }
    @Test fun nameValidation() {
        assertNull(TermSettings.validateName("Kyjar15")); assertNull(TermSettings.validateName("a_b-c"))
        assertNotNull(TermSettings.validateName("")); assertNotNull(TermSettings.validateName("a b")); assertNotNull(TermSettings.validateName("x".repeat(21)))
        assertNotNull(TermSettings.validateName("a'; rm -rf /"))
    }
    @Test fun themesAreComplete() {
        assertTrue(TermThemes.all.size >= 9)
        assertEquals(TermThemes.all.size, TermThemes.all.map { it.id }.toSet().size)
        for (t in TermThemes.all) assertEquals(t.id, 16, t.ansi.size)
        assertEquals("appbuilder", TermThemes.byId("missing").id)
        assertEquals("#D4FF4F", TerminalStyle.colorProps(TermThemes.byId("appbuilder"))["cursor"])
        assertEquals(19, TerminalStyle.colorProps(TermThemes.all[0]).size)
    }
    @Test fun previewShapes() {
        val t = TermThemes.all[0]
        val classic = TerminalStyle.preview(TermSettings(name = "Kyjar15"), t)
        assertEquals(1, classic.size); assertEquals("Kyjar15 ~/main ⎇ main ❯ ", classic[0].joinToString("") { it.text })
        assertEquals(2, TerminalStyle.preview(TermSettings(style = "twoline"), t).size)
        assertEquals("❯ ", TerminalStyle.preview(TermSettings(style = "minimal"), t)[0].joinToString("") { it.text })
        assertTrue(TerminalStyle.preview(TermSettings(), t, status = 127)[0].any { it.text == "✗ 127" })
        assertFalse(TerminalStyle.preview(TermSettings(showGit = false), t)[0].any { it.text.startsWith("⎇") })
    }
    @Test fun bashPromptHasNameAndSymbol() {
        val p = TerminalStyle.bashPs1(TermSettings(name = "Kyjar15"), TermThemes.all[0])
        assertTrue(p.contains("Kyjar15")); assertTrue(p.contains("❯")); assertTrue(p.contains("\\w"))
    }

    private fun sh(): String? = listOf("/bin/sh", "/system/bin/sh").firstOrNull { File(it).exists() }

    /** The generated startup file must be valid shell and must print the prompt we expect, so run it for real. */
    @Test fun rcRunsInShell() {
        val sh = sh() ?: return
        for (style in TermSettings.styles) for (sym in listOf("❯", "$", "#")) {
            val s = TermSettings(name = "Kyjar15", style = style, symbol = sym)
            val dir = Files.createTempDirectory("rc").toFile()
            val rc = File(dir, "abrc").also { it.writeText(TerminalStyle.rc(s, TermThemes.all[0])) }
            val chk = ProcessBuilder(sh, "-n", rc.path).redirectErrorStream(true).start()
            val msg = chk.inputStream.bufferedReader().readText()
            assertEquals("$style/$sym: $msg", 0, chk.waitFor())
            val proj = File(dir, "Projects/main").also { File(it, ".git").mkdirs(); File(it, ".git/HEAD").writeText("ref: refs/heads/dev\n") }
            val pb = ProcessBuilder(sh, "-c", ". '${rc.path}' >/dev/null 2>&1; cd '${proj.path}'; ab_prompt 3").redirectErrorStream(true)
            pb.environment()["HOME"] = File(dir, "home").path; pb.environment()["AB_PROJECTS"] = File(dir, "Projects").path
            val out = pb.start().let { p -> p.inputStream.bufferedReader().readText().also { p.waitFor() } }
                .replace(Regex("[\u0001]|\u001b\\[[0-9;]*m"), "")
            assertTrue("$style/$sym: $out", out.contains(sym))
            if (style == "minimal") continue
            assertTrue("$style/$sym: $out", out.contains("~/main") || style == "plain")
            if (style == "classic" || style == "twoline") {
                assertTrue(out, out.contains("Kyjar15")); assertTrue(out, out.contains("⎇ dev")); assertTrue(out, out.contains("✗ 3"))
                assertEquals(style == "twoline", out.contains("\n"))
            }
            if (style == "compact") assertTrue(out, out.startsWith("Kyjar15:~/main"))
        }
    }
    @Test fun rcHasCursorAndAliases() {
        val r = TerminalStyle.rc(TermSettings(cursor = "bar", blink = false), TermThemes.all[0])
        assertTrue(r.contains("printf '\\033[6 q'")); assertTrue(r.contains("alias ll="))
        assertTrue(TerminalStyle.rc(TermSettings(cursor = "block", blink = true), TermThemes.all[0]).contains("[1 q"))
        assertFalse(r.contains("@")); assertFalse(r.contains("§"))
    }
}
