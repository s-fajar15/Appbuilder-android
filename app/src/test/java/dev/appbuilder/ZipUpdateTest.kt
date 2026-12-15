package dev.appbuilder

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ZipUpdateTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun zip(vararg files: Pair<String, String>): File {
        val f = tmp.newFile()
        ZipOutputStream(f.outputStream()).use { z ->
            for ((n, c) in files) { z.putNextEntry(ZipEntry(n)); z.write(c.toByteArray()); z.closeEntry() }
        }
        return f
    }
    private fun project(vararg files: Pair<String, String>): File {
        val d = tmp.newFolder()
        for ((n, c) in files) { val f = File(d, n); f.parentFile.mkdirs(); f.writeText(c) }
        return d
    }

    @Test fun classifiesAddedChangedUnchangedAndOnlyInProject() {
        val d = project("a.kt" to "1", "b.kt" to "old", "keep.kt" to "k")
        val p = ZipUpdate.plan(zip("a.kt" to "1", "b.kt" to "new", "c.kt" to "c"), d)
        assertEquals(listOf("c.kt"), p.added); assertEquals(listOf("b.kt"), p.changed)
        assertEquals(listOf("a.kt"), p.unchanged); assertEquals(listOf("keep.kt"), p.onlyInProject)
    }

    @Test fun stripsWrapperFolderFromGitHubStyleZip() {
        val d = project("app/x.kt" to "old")
        val p = ZipUpdate.plan(zip("repo-main/app/x.kt" to "new", "repo-main/README.md" to "r"), d)
        assertEquals("repo-main/", p.prefix)
        assertEquals(listOf("app/x.kt"), p.changed); assertEquals(listOf("README.md"), p.added)
    }

    @Test fun keepsFolderThatIsARealProjectFolder() {
        val d = project("app/x.kt" to "old")
        val p = ZipUpdate.plan(zip("app/x.kt" to "new"), d)
        assertEquals("", p.prefix); assertEquals(listOf("app/x.kt"), p.changed)
    }

    @Test fun ignoresBuildOutputGitAndLocalProperties() {
        val d = project("a" to "1")
        val p = ZipUpdate.plan(zip("a" to "1", "build/out.apk" to "x", ".git/HEAD" to "x", "local.properties" to "x", "__MACOSX/a" to "x"), d)
        assertTrue(p.isEmpty); assertEquals(4, p.ignored)
    }

    @Test fun rejectsPathTraversal() {
        assertNull(ZipUpdate.clean("../evil.txt")); assertNull(ZipUpdate.clean("a/../../b")); assertNull(ZipUpdate.clean("/"))
        assertEquals("a/b.txt", ZipUpdate.clean("/a\\b.txt"))
        val d = project("a" to "1")
        ZipUpdate.apply(zip("../evil.txt" to "x", "ok.txt" to "y"), d, File(tmp.root, "bk.zip"))
        assertFalse(File(d.parentFile, "evil.txt").exists()); assertTrue(File(d, "ok.txt").exists())
    }

    @Test fun applyOverwritesAndKeepsOtherFilesByDefault() {
        val d = project("a.kt" to "old", "keep.kt" to "k")
        val r = ZipUpdate.apply(zip("a.kt" to "new", "n/c.kt" to "c"), d, File(tmp.root, "bk.zip"))
        assertEquals(1, r.changed); assertEquals(1, r.added); assertEquals(0, r.deleted)
        assertEquals("new", File(d, "a.kt").readText()); assertEquals("c", File(d, "n/c.kt").readText()); assertEquals("k", File(d, "keep.kt").readText())
    }

    @Test fun deleteMissingRemovesFilesNotInZip() {
        val d = project("a.kt" to "old", "gone.kt" to "g", "build/x" to "keepme")
        val r = ZipUpdate.apply(zip("a.kt" to "new"), d, File(tmp.root, "bk.zip"), deleteMissing = true)
        assertEquals(1, r.deleted); assertFalse(File(d, "gone.kt").exists()); assertTrue(File(d, "build/x").exists())
    }

    @Test fun undoRestoresEverything() {
        val d = project("a.kt" to "old", "gone.kt" to "g")
        val bk = File(tmp.root, "bk.zip")
        ZipUpdate.apply(zip("a.kt" to "new", "dir/added.kt" to "c"), d, bk, deleteMissing = true)
        ZipUpdate.undo(bk, d)
        assertEquals("old", File(d, "a.kt").readText()); assertEquals("g", File(d, "gone.kt").readText())
        assertFalse(File(d, "dir/added.kt").exists()); assertFalse(File(d, "dir").exists())
    }
}
