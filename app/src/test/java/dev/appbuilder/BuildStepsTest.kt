package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test

class BuildStepsTest {
    @Test fun stepsAdvance() {
        assertEquals(0, BuildSteps.current("Gradle 8.7 - x\nGradle memory: 768 MB\n"))
        assertEquals(1, BuildSteps.current("> Task :app:preBuild UP-TO-DATE"))
        assertEquals(2, BuildSteps.current("> Task :app:preBuild\n> Task :app:compileDebugKotlin"))
        assertEquals(3, BuildSteps.current("> Task :app:compileDebugKotlin\n> Task :app:dexBuilderDebug"))
        assertEquals(4, BuildSteps.current("> Task :app:dexBuilderDebug\n> Task :app:packageDebug"))
        assertEquals(4, BuildSteps.current("> Task :app:packageDebug\n> Task :app:compileDebugKotlin"))
    }
    @Test fun heapAndTail() {
        assertEquals(768, BuildSteps.heapMb("a\nGradle memory: 768 MB\nb"))
        assertNull(BuildSteps.heapMb("nothing"))
        val t = BuildSteps.tail("Picked up JAVA_TOOL_OPTIONS:\n-Dx=1\n\nl1\nl2\nl3", 2)
        assertEquals(listOf("l2", "l3"), t)
    }

    @Test fun countsTasksAndDownloads() {
        val log = "Download https://a/b.pom\nDownload https://a/c.jar\n> Task :app:preBuild\n> Task :app:compileDebugKotlin\nwarning: x"
        assertEquals(2, BuildSteps.taskCount(log)); assertEquals(2, BuildSteps.downloadCount(log))
    }

    @Test fun etaNeedsEnoughProgress() {
        assertNull(BuildSteps.etaMs(0.02f, 60_000)); assertNull(BuildSteps.etaMs(0.5f, 1_000)); assertNull(BuildSteps.etaMs(1f, 60_000))
        assertEquals(60_000L, BuildSteps.etaMs(0.5f, 60_000))
    }

    @Test fun logFilterKeepsOnlyWhatWasAsked() {
        val l = listOf("> Task :a", "w: unused", "e: Foo.kt:3 bad", "Task :b FAILED", "warning: deprecated")
        assertEquals(l, BuildSteps.filterLog(l, 0))
        assertEquals(listOf("w: unused", "warning: deprecated"), BuildSteps.filterLog(l, 1))
        assertEquals(listOf("e: Foo.kt:3 bad", "Task :b FAILED"), BuildSteps.filterLog(l, 2))
    }
}
