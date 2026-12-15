package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class ProjectInfoTest {
    @Test fun kotlinError() {
        val r = ProjectInfo.errorSummary("> Task :app:compileDebugKotlin FAILED\ne: file:///data/user/0/dev.appbuilder/files/Projects/x/app/src/main/java/a/BuildScreens.kt:227:30 Unresolved reference 'clip'\n")
        assertEquals("BuildScreens.kt:227" to "Unresolved reference 'clip'", r)
    }
    @Test fun javaError() {
        assertEquals("Main.java:12" to "cannot find symbol", ProjectInfo.errorSummary("/p/src/Main.java:12: error: cannot find symbol\n  foo();"))
    }
    @Test fun gradleFallback() {
        assertEquals("Gradle" to "Could not resolve x:y:1.0.", ProjectInfo.errorSummary("FAILURE: Build failed\n\n* What went wrong:\nCould not resolve x:y:1.0.\n"))
        assertNull(ProjectInfo.errorSummary("BUILD SUCCESSFUL"))
    }
    @Test fun branch() {
        val d = Files.createTempDirectory("b").toFile()
        assertNull(ProjectInfo.branch(d))
        java.io.File(d, ".git").mkdirs()
        java.io.File(d, ".git/HEAD").writeText("ref: refs/heads/dev\n"); assertEquals("dev", ProjectInfo.branch(d))
        java.io.File(d, ".git/HEAD").writeText("0123456789abcdef\n"); assertEquals("0123456", ProjectInfo.branch(d))
    }
}
