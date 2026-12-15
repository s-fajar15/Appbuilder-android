package dev.appbuilder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAliveJobsTest {
    @Test fun jobsComeAndGo() {
        val j = KeepAliveJobs()
        assertTrue(j.isEmpty())
        assertTrue(j.set("a", "Downloading Gradle 42%")); assertFalse(j.set("a", "Downloading Gradle 42%")); assertTrue(j.set("a", "Downloading Gradle 43%"))
        assertEquals("Downloading Gradle 43%" to "", j.summary())
        j.set("terminal", "Terminal · 1 session")
        assertEquals("2 tasks running" to "Terminal · 1 session", j.summary())
        assertTrue(j.remove("a")); assertFalse(j.remove("a")); assertEquals(1, j.count())
        assertTrue(j.remove("terminal")); assertTrue(j.isEmpty()); assertEquals("" to "", j.summary())
    }

    @Test fun percentAndFinishedStatus() {
        assertEquals(42, KeepAliveJobs.percent("jdk · Downloading JDK 42%")); assertEquals(100, KeepAliveJobs.percent("x 250%")); assertNull(KeepAliveJobs.percent("Extracting"))
        assertTrue(KeepAliveJobs.finished(null)); assertTrue(KeepAliveJobs.finished("Failed: HTTP 404")); assertFalse(KeepAliveJobs.finished("Extracting Gradle"))
    }
}
