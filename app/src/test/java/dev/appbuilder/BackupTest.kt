package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupTest {
    private fun f(root: File, p: String, text: String = p, exec: Boolean = false) = File(root, p).also { it.parentFile.mkdirs(); it.writeText(text); if (exec) it.setExecutable(true) }

    private fun env(): File = Files.createTempDirectory("env").toFile().also { r ->
        f(r, "jdk/bin/java", "J", exec = true); f(r, "jdk/release", "JAVA_VERSION=\"21\"")
        f(r, "lib-compat/libz.so.1"); f(r, "prefix/lib/libx.so")
        f(r, "gradle/gradle-8.7/lib/gradle-launcher-8.7.jar")
        f(r, "android-sdk/platforms/android-36/android.jar"); f(r, "android-sdk/platforms/android-35/android.jar"); f(r, "android-sdk/licenses/android-sdk-license")
        f(r, "android-sdk/build-tools/36.0.0/aapt2", "A", exec = true)
        f(r, "gradle-home/caches/modules-2/files-2.1/g/x/1/h/x.jar")
        f(r, "gradle-home/daemon/8.7/d.log"); f(r, "gradle-home/caches/transforms-4/abc/x.jar"); f(r, "gradle-home/caches/modules-2/files-2.1/a.jar"); f(r, "gradle-home/caches/modules-2/modules-2.lock")
        f(r, "tmp/junk"); f(r, "home/junk"); f(r, "catalog.json")
    }

    @Test fun everythingRoundTrips() {
        val a = env(); val b = Files.createTempDirectory("new").toFile()
        val out = ByteArrayOutputStream()
        val all = Backup.parts.map { it.id }.toSet()
        val n = Backup.export(a, all, out)
        assertEquals(11, n)
        assertEquals(11, Backup.import(b, ByteArrayInputStream(out.toByteArray())))
        assertEquals("J", File(b, "jdk/bin/java").readText())
        assertTrue(File(b, "jdk/bin/java").canExecute()); assertTrue(File(b, "android-sdk/build-tools/36.0.0/aapt2").canExecute())
        assertFalse(File(b, "jdk/release").canExecute())
        assertTrue(File(b, "android-sdk/platforms/android-35/android.jar").exists()); assertTrue(File(b, "android-sdk/licenses/android-sdk-license").exists())
        assertTrue(File(b, "gradle-home/caches/modules-2/files-2.1/g/x/1/h/x.jar").exists())
        for (p in listOf("gradle-home/daemon", "gradle-home/caches/transforms-4", "tmp", "home", "catalog.json")) assertFalse(p, File(b, p).exists())
    }

    @Test fun onlyChosenParts() {
        val a = env(); val b = Files.createTempDirectory("p").toFile()
        val out = ByteArrayOutputStream()
        assertEquals(2, Backup.export(a, setOf("platforms"), out).let { Backup.import(b, ByteArrayInputStream(out.toByteArray())) } - 1 + 0)
        assertTrue(File(b, "android-sdk/platforms/android-36/android.jar").exists())
        assertFalse(File(b, "jdk").exists()); assertFalse(File(b, "android-sdk/build-tools").exists())
    }

    @Test fun sizesPerPart() {
        val a = env()
        assertTrue(Backup.size(a, "jdk") > 0); assertEquals(0L, Backup.size(Files.createTempDirectory("z").toFile(), "jdk"))
    }

    @Test fun hostileEntriesIgnored() {
        val b = Files.createTempDirectory("h").toFile()
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { z ->
            for (name in listOf("../evil.txt", "jdk/../../evil2.txt", "etc/passwd", "jdk/ok.txt")) { z.putNextEntry(ZipEntry(name)); z.write(1); z.closeEntry() }
            z.putNextEntry(ZipEntry("appbuilder-executables.txt")); z.write("../evil.txt\netc/passwd".toByteArray()); z.closeEntry()
        }
        assertEquals(1, Backup.import(b, ByteArrayInputStream(bos.toByteArray())))
        assertTrue(File(b, "jdk/ok.txt").exists())
        assertFalse(File(b.parentFile, "evil.txt").exists()); assertFalse(File(b.parentFile, "evil2.txt").exists()); assertFalse(File(b, "etc").exists())
    }
}
