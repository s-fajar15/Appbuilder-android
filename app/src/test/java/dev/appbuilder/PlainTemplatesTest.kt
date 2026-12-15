package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test

class PlainTemplatesTest {
    @Test fun everyTemplateHasItsMainFile() {
        for (t in PlainTemplates.all) {
            val f = PlainTemplates.files(t, "My App")
            assertTrue("${t.id} main", t.main in f)
            assertTrue("${t.id} text", f.values.any { it.contains("My App") })
        }
    }
    @Test fun templateIdsAreUnique() = assertEquals(PlainTemplates.all.size, PlainTemplates.all.map { it.id }.toSet().size)
    @Test fun goAndRustNamesAreSlugs() {
        assertTrue(PlainTemplates.files(PlainTemplates.byLanguage("Go")!!, "My App!")["go.mod"]!!.startsWith("module my-app\n"))
        assertTrue(PlainTemplates.files(PlainTemplates.byLanguage("Rust")!!, "My App")["Cargo.toml"]!!.contains("name = \"my-app\""))
    }
    @Test fun detectPython() {
        val d = PlainTemplates.detect(listOf("README.md", "src/util.py", "main.py", "a.py"))!!
        assertEquals("Python", d.language); assertEquals("main.py", d.main); assertEquals("python main.py", d.run)
    }
    @Test fun detectWebEvenWithMoreScripts() {
        val d = PlainTemplates.detect(listOf("index.html", "a.js", "b.js", "c.js", "style.css"))!!
        assertEquals("Web", d.language); assertEquals("", d.run); assertEquals("index.html", d.main)
    }
    @Test fun detectNodeUsesNpmStart() = assertEquals("npm start", PlainTemplates.detect(listOf("package.json", "index.js"))!!.run)
    @Test fun detectGoAndRust() {
        assertEquals("go run .", PlainTemplates.detect(listOf("main.go", "go.mod"))!!.run)
        assertEquals("cargo run", PlainTemplates.detect(listOf("Cargo.toml", "src/main.rs"))!!.run)
    }
    @Test fun unknownFilesAreText() {
        val d = PlainTemplates.detect(listOf("notes.md", "photo.jpg"))!!
        assertEquals("Text", d.language); assertEquals("", d.run)
    }
    @Test fun emptyIsNull() { assertNull(PlainTemplates.detect(emptyList())); assertNull(PlainTemplates.detect(listOf("dir/"))) }
    @Test fun dotFilesAreIgnoredForDetection() = assertNull(PlainTemplates.detect(listOf(".gitignore", ".appbuilder")))
    @Test fun commonPrefix() {
        assertEquals("proj/", PlainTemplates.commonPrefix(listOf("proj/a.py", "proj/src/b.py", "proj/")))
        assertEquals("", PlainTemplates.commonPrefix(listOf("proj/a.py", "other/b.py")))
        assertEquals("", PlainTemplates.commonPrefix(listOf("a.py")))
    }
}
