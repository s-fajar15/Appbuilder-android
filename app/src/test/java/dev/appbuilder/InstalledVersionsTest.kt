package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class InstalledVersionsTest {
    private fun tmp(): File = Files.createTempDirectory("iv").toFile()

    @Test fun gradleSortedNewestFirstAndActiveMarked() {
        val r = tmp()
        for (v in listOf("8.7", "8.14.3", "9.0", "8.9")) File(r, "gradle/gradle-$v/lib").mkdirs()
        File(r, "gradle/gradle-junk").mkdirs() // no lib: ignored
        val l = InstalledVersions.gradle(r, "gradle-8.9") { 5L }
        assertEquals(listOf("9.0", "8.14.3", "8.9", "8.7"), l.map { it.id })
        assertEquals(listOf("8.9"), l.filter { it.active }.map { it.id })
    }

    @Test fun platformsNeedAndroidJarAndNewestIsActive() {
        val r = tmp()
        for (v in listOf("34", "35", "36.1")) { File(r, "platforms/android-$v").mkdirs(); File(r, "platforms/android-$v/android.jar").writeText("x") }
        File(r, "platforms/android-33").mkdirs()
        val l = InstalledVersions.platforms(r) { 1L }
        assertEquals(listOf("36.1", "35", "34"), l.map { it.id })
        assertTrue(l[0].active); assertFalse(l[1].active)
        assertEquals("Platform 36.1", l[0].label)
    }

    @Test fun buildToolsSkipEmptyFolders() {
        val r = tmp()
        File(r, "build-tools/35.0.0").mkdirs(); File(r, "build-tools/35.0.0/aapt2").writeText("x")
        File(r, "build-tools/34.0.0").mkdirs()
        assertEquals(listOf("35.0.0"), InstalledVersions.buildTools(r) { 1L }.map { it.id })
    }

    @Test fun jdkVersionFromReleaseFile() {
        val r = tmp(); File(r, "release").writeText("IMPLEMENTOR=\"x\"\nJAVA_VERSION=\"21.0.4\"\n")
        assertEquals("21.0.4", InstalledVersions.jdkVersion(r))
        assertEquals("21.0.4", InstalledVersions.jdk(r, true) { 9L }.single().label)
        assertTrue(InstalledVersions.jdk(r, false) { 9L }.isEmpty())
        assertNull(InstalledVersions.jdkVersion(File(r, "nope")))
    }
}
