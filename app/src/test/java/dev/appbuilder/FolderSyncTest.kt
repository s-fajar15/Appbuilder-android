package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test

class FolderSyncTest {
    private fun s(size: Long, t: Long = 1) = Sig(size, t)

    @Test fun newFilesGoTheOtherWay() {
        val p = FolderSync.plan(local = mapOf("a.kt" to s(1)), remote = mapOf("res/font/b.ttf" to s(9)), base = emptyMap())
        assertEquals(listOf("res/font/b.ttf"), p.pulls.map { it.path }); assertTrue(p.pulls[0].isNew)
        assertEquals(listOf("a.kt"), p.pushes.map { it.path })
    }

    @Test fun theVideoCase_threeNewFontsAreFound() {
        val fonts = listOf("bold", "medium", "regular", "semibold").associate { "app/src/main/res/font/plus_jakarta_sans_$it.ttf" to s(92_000) }
        val local = fonts.filterKeys { it.endsWith("bold.ttf") && !it.endsWith("semibold.ttf") }
        val base = local.mapValues { it.value to it.value }
        val p = FolderSync.plan(local, fonts, base)
        assertEquals(3, p.pulls.size); assertTrue(p.pushes.isEmpty()); assertTrue(p.conflicts.isEmpty())
    }

    @Test fun changeOnOneSideOnly() {
        val base = mapOf("a" to (s(1, 1) to s(1, 1)), "b" to (s(2, 1) to s(2, 1)), "c" to (s(3, 1) to s(3, 1)))
        val p = FolderSync.plan(
            local = mapOf("a" to s(1, 5), "b" to s(2, 1), "c" to s(3, 7)),
            remote = mapOf("a" to s(1, 1), "b" to s(2, 9), "c" to s(3, 8)), base = base)
        assertEquals(listOf("b"), p.pulls.map { it.path }); assertEquals(listOf("a"), p.pushes.map { it.path }); assertEquals(listOf("c"), p.conflicts.map { it.path })
        val r = p.resolved(preferFolder = true); assertEquals(setOf("b", "c"), r.filter { it.op == SyncOp.PULL }.map { it.path }.toSet())
        val k = p.resolved(preferFolder = false); assertEquals(setOf("a", "c"), k.filter { it.op == SyncOp.PUSH }.map { it.path }.toSet())
    }

    @Test fun withoutARecordEqualSizesAreAdoptedAndDifferentOnesConflict() {
        val p = FolderSync.plan(mapOf("same" to s(5, 1), "diff" to s(5, 1)), mapOf("same" to s(5, 99), "diff" to s(6, 99)), emptyMap())
        assertEquals(listOf("same"), p.adopt); assertEquals(listOf("diff"), p.conflicts.map { it.path })
    }

    @Test fun deletionsAreNeverPropagated() {
        val base = mapOf("gone-remote" to (s(1) to s(1)), "gone-local" to (s(1) to s(1)))
        val p = FolderSync.plan(local = mapOf("gone-remote" to s(1)), remote = mapOf("gone-local" to s(1)), base = base)
        assertTrue(p.isEmpty)
        // a file deleted on one side but changed on the other comes back
        val q = FolderSync.plan(local = emptyMap(), remote = mapOf("x" to s(2)), base = mapOf("x" to (s(1) to s(1))))
        assertEquals(SyncOp.PULL, q.items.single().op)
    }

    @Test fun skippedFiles() {
        for (p in listOf("build/x.apk", "app/build/outputs/a.apk", ".gradle/x", ".git/config", "local.properties", ".appbuilder", ".appbuilder-sync", "node_modules/a/b.js", "app/.cxx/x"))
            assertTrue(p, FolderSync.skipped(p))
        for (p in listOf("app/src/main/res/font/a.ttf", "src/builder.kt", ".gitignore", ".github/workflows/appbuilder.yml", "gradle.properties"))
            assertFalse(p, FolderSync.skipped(p))
        val plan = FolderSync.plan(mapOf("build/a" to s(1)), mapOf("local.properties" to s(1)), emptyMap())
        assertTrue(plan.isEmpty)
    }

    @Test fun recordRoundTripAndNewBase() {
        val l = mapOf("a b.kt" to s(10, 100), "x/y.kt" to s(1, 2), "build/z" to s(1)); val r = mapOf("a b.kt" to s(10, 55), "x/y.kt" to s(1, 3), "only" to s(1))
        val base = FolderSync.newBase(l, r)
        assertEquals(setOf("a b.kt", "x/y.kt"), base.keys)
        assertEquals(base, FolderSync.parseBase(FolderSync.formatBase(base)))
        assertTrue(FolderSync.parseBase("garbage\nonly\t1\t2\n").isEmpty())
    }

    @Test fun safeRel() {
        assertTrue(FolderSync.safeRel("a/b.kt")); assertFalse(FolderSync.safeRel("../a")); assertFalse(FolderSync.safeRel("a//b")); assertFalse(FolderSync.safeRel("/a")); assertFalse(FolderSync.safeRel(""))
    }

    @Test fun summaryText() {
        assertEquals("3 from the folder · 1 to the folder · 2 in both", SyncMsg.summary(3, 1, 2)); assertEquals("", SyncMsg.summary(0, 0, 0))
    }

    @Test fun syncTextsCoverMessages() {
        for (m in listOf(SyncMsg.NOT_LINKED, SyncMsg.LOST_ACCESS, SyncMsg.NOTHING, SyncMsg.DONE, SyncMsg.LINKED, SyncMsg.UNLINKED, SyncMsg.READ_ONLY)) assertTrue(m, SyncTexts.exact.containsKey(m))
        for (p in SyncMsg.parts(3, 1, 2)) assertTrue(p, SyncTexts.rules.any { it.first.matches(p) })
        assertTrue(SyncTexts.rules.any { it.first.matches(SyncMsg.failed("a.ttf") + " (+2)") })
    }
}
