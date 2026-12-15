package dev.appbuilder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream

class TermuxRepoTest {
    private val index = """
Package: openjdk-21
Version: 21.0.11
Architecture: aarch64
Depends: libandroid-shmem, libandroid-spawn, zlib (>= 1.2), ca-certificates-java, openjdk-21-x, termux-exec, openjdk-17 | openjdk-25
Filename: ./pool/main/o/openjdk-21/openjdk-21_21.0.11_aarch64.deb
Size: 105000000
SHA256: aa11

Package: openjdk-17
Version: 17.0.17
Architecture: aarch64
Depends: zlib
Filename: pool/main/o/openjdk-17/openjdk-17_17.0.17_aarch64.deb
Size: 91000000

Package: openjdk-25
Version: 25.0.3
Architecture: aarch64
Filename: pool/main/o/openjdk-25/openjdk-25_25.0.3_aarch64.deb

Package: openjdk-21-x
Version: 21.0.11
Architecture: aarch64
Filename: pool/main/o/openjdk-21-x/x.deb

Package: libandroid-shmem
Version: 0.7
Architecture: aarch64
Depends: libc++
Filename: pool/main/liba/libandroid-shmem/a.deb

Package: libandroid-spawn
Version: 0.3
Architecture: aarch64
Filename: pool/main/liba/libandroid-spawn/b.deb

Package: libc++
Version: 27c
Architecture: aarch64
Filename: pool/main/libc/libc++/c.deb

Package: zlib
Version: 1.3.1
Architecture: aarch64
Depends: libc++
Filename: pool/main/z/zlib/z.deb

Package: ca-certificates-java
Version: 20240118
Architecture: all
Depends: openjdk-17 | openjdk-21
Filename: pool/main/c/ca-certificates-java/ca.deb

Package: i-am-arm32
Version: 1
Architecture: arm
Filename: pool/main/i/i/i.deb

Package: aapt2
Version: 13.0.0.8
Architecture: aarch64
Depends: libc++, libexpat, libprotobuf, libpng, libfmt
Filename: pool/main/a/aapt2/aapt2.deb
Description: Android resource packager
 with a continuation line
"""

    @Test fun parsesIndexAndSkipsOtherArchitectures() {
        val m = TermuxRepo.parse(index)
        assertTrue("openjdk-21" in m && "zlib" in m && "ca-certificates-java" in m)
        assertFalse("i-am-arm32" in m)
        val j = m.getValue("openjdk-21")
        assertEquals("21.0.11", j.version); assertEquals(105000000L, j.size); assertEquals("aa11", j.sha256)
        assertEquals("pool/main/o/openjdk-21/openjdk-21_21.0.11_aarch64.deb", j.filename)
        assertEquals(TermuxRepo.BASE + "pool/main/o/openjdk-21/openjdk-21_21.0.11_aarch64.deb", TermuxRepo.url(j))
    }

    @Test fun dependsHandlesVersionsAlternativesAndArchSuffix() {
        assertEquals(listOf("a", "b", "d"), TermuxRepo.parseDepends("a (>= 1.0), b | c, d:any"))
        assertEquals(emptyList<String>(), TermuxRepo.parseDepends(null))
    }

    @Test fun listsEveryJdkMajorNewestFirst() {
        assertEquals(listOf(25, 21, 17), TermuxRepo.jdkMajors(TermuxRepo.parse(index)))
    }

    @Test fun resolvePutsDependenciesFirstAndSkipsForeignJdksAndX11() {
        val plan = TermuxRepo.resolve(TermuxRepo.parse(index), "openjdk-21")
        val names = plan.packages.map { it.name }
        assertEquals("openjdk-21", names.last())
        assertTrue(names.indexOf("libc++") < names.indexOf("libandroid-shmem"))
        assertTrue(names.indexOf("libc++") < names.indexOf("zlib"))
        assertTrue("ca-certificates-java" in names)
        assertFalse("openjdk-17" in names); assertFalse("openjdk-25" in names); assertFalse("openjdk-21-x" in names)
        assertEquals(names.size, names.distinct().size)
    }

    @Test fun resolveReportsMissingDependenciesWithoutFailing() {
        val plan = TermuxRepo.resolve(TermuxRepo.parse(index), "aapt2")
        assertEquals(listOf("libexpat", "libprotobuf", "libpng", "libfmt"), plan.missing)
        assertEquals(listOf("libc++", "aapt2"), plan.packages.map { it.name })
        assertThrows(IllegalStateException::class.java) { TermuxRepo.resolve(TermuxRepo.parse(index), "nope") }
    }

    // ---- gradle / platform lists ----

    @Test fun gradleListIsCompleteFromEightPointZeroAndUncapped() {
        val items = StringBuilder("[")
        val all = ArrayList<String>()
        for (minor in 0..14) { all += if (minor == 0) "8.0" else "8.$minor"; for (patch in 1..3) all += "8.$minor.$patch" }
        for (v in listOf("9.0", "9.0.1", "9.1.0", "9.2.0")) all += v
        for (v in listOf("7.6.4", "6.9", "5.6.4")) all += v
        items.append(all.joinToString(",") { """{"version":"$it","snapshot":false,"nightly":false,"broken":false,"rcFor":"","milestoneFor":""}""" })
        items.append(""",{"version":"9.3-rc-1","rcFor":"9.3"},{"version":"9.4.0","nightly":true}]""")
        val got = SdkRepo.parseGradleVersions(items.toString())
        assertEquals("9.2.0", got.first())
        assertEquals("8.0", got.last())
        assertEquals(all.count { it.substringBefore('.').toInt() >= 8 }, got.size)
        assertTrue(got.size > 30)
        assertFalse("7.6.4" in got); assertFalse("9.3-rc-1" in got)
        assertEquals(listOf("7.6.4", "6.9", "5.6.4").size + got.size, SdkRepo.parseGradleVersions(items.toString(), minMajor = 5).size)
    }

    @Test fun repositoryKeepsMinorPlatformsAndStableBuildTools() {
        for (ok in listOf("platforms;android-36", "platforms;android-36.1", "build-tools;36.0.0")) assertTrue(ok, SdkRepo.wanted.matches(ok))
        for (no in listOf("platforms;android-36-ext14", "build-tools;36.0.0-rc1", "ndk;27.0.0", "platforms;android-VanillaIceCream")) assertFalse(no, SdkRepo.wanted.matches(no))
        assertEquals(listOf("36.1", "36", "35", "9"), listOf("9", "35", "36", "36.1").sortedWith(SdkRepo.versionDesc))
        SdkRepo.checkVersionId("36.1")
    }

    // ---- .deb extraction ----

    private fun tarEntry(name: String, type: Char, body: ByteArray = ByteArray(0), link: String = "", mode: Int = 420): ByteArray {
        val h = ByteArray(512)
        fun put(off: Int, s: String) { s.toByteArray().copyInto(h, off) }
        put(0, name); put(100, "%07o".format(mode)); put(124, "%011o".format(body.size)); h[156] = type.code.toByte(); put(157, link)
        put(257, "ustar")
        val out = ByteArrayOutputStream(); out.write(h); out.write(body)
        out.write(ByteArray((512 - body.size % 512) % 512))
        return out.toByteArray()
    }

    private fun tgz(entries: List<ByteArray>): ByteArray {
        val raw = ByteArrayOutputStream(); entries.forEach { raw.write(it) }; raw.write(ByteArray(1024))
        val gz = ByteArrayOutputStream(); GZIPOutputStream(gz).use { it.write(raw.toByteArray()) }
        return gz.toByteArray()
    }

    private fun ar(members: List<Pair<String, ByteArray>>): ByteArray {
        val o = ByteArrayOutputStream(); o.write("!<arch>\n".toByteArray())
        for ((n, d) in members) {
            o.write(("%-16s%-12d%-6d%-6d%-8s%-10d`\n".format("$n/", 0, 0, 0, "100644", d.size)).toByteArray())
            o.write(d); if (d.size % 2 == 1) o.write('\n'.code)
        }
        return o.toByteArray()
    }

    private fun tmpDir(): File = Files.createTempDirectory("deb").toFile()

    @Test fun debExtractionStripsPrefixRelocatesLinksAndIgnoresOtherPaths() {
        val usr = "./data/data/com.termux/files/usr"
        val data = tgz(listOf(
            tarEntry("./data/", '5'), tarEntry("$usr/", '5'), tarEntry("$usr/lib/", '5'), tarEntry("$usr/lib/jvm/", '5'),
            tarEntry("$usr/lib/jvm/java-21-openjdk/", '5'), tarEntry("$usr/lib/jvm/java-21-openjdk/bin/", '5'),
            tarEntry("$usr/lib/jvm/java-21-openjdk/bin/java", '0', "ELF".toByteArray(), mode = 493),
            tarEntry("$usr/lib/libz.so.1", '0', "zlib".toByteArray()),
            tarEntry("$usr/bin/java", '2', link = "../lib/jvm/java-21-openjdk/bin/java"),
            tarEntry("$usr/lib/jvm/java-21-openjdk/lib/cacerts", '2', link = "$usr/etc/ssl/certs/java/cacerts".removePrefix(".")),
            tarEntry("./etc/outside.txt", '0', "no".toByteArray()),
            tarEntry("$usr/../../escape.txt", '0', "no".toByteArray()),
        ))
        val deb = File(tmpDir(), "x.deb"); deb.writeBytes(ar(listOf("debian-binary" to "2.0\n".toByteArray(), "control.tar.gz" to ByteArray(3), "data.tar.gz" to data)))
        val out = tmpDir()
        Archives.extractDeb(deb, out, relocate = TermuxRepo.PREFIX to out.path)
        assertEquals("ELF", File(out, "lib/jvm/java-21-openjdk/bin/java").readText())
        assertEquals("zlib", File(out, "lib/libz.so.1").readText())
        assertTrue(File(out, "lib/jvm/java-21-openjdk/bin/java").canExecute())
        assertFalse(File(out, "lib/libz.so.1").canExecute())
        assertEquals("ELF", File(out, "bin/java").readText())                       // relative symlink resolves
        val link = Files.readSymbolicLink(File(out, "lib/jvm/java-21-openjdk/lib/cacerts").toPath()).toString()
        assertEquals(out.path + "/etc/ssl/certs/java/cacerts", link)               // absolute Termux path rewritten
        assertFalse(File(out, "etc/outside.txt").exists()); assertFalse(File(out.parentFile, "escape.txt").exists())
        assertNull(out.listFiles()!!.firstOrNull { it.name == "data" })
    }

    @Test fun arListsMembersAndRejectsOtherFiles() {
        val f = File(tmpDir(), "a.deb"); f.writeBytes(ar(listOf("debian-binary" to "2.0\n".toByteArray(), "data.tar.gz" to ByteArray(5))))
        assertEquals(listOf("debian-binary", "data.tar.gz"), Archives.arEntries(f).map { it.name })
        val bad = File(tmpDir(), "b.deb"); bad.writeText("hello")
        assertThrows(java.io.IOException::class.java) { Archives.arEntries(bad) }
        val noData = File(tmpDir(), "c.deb"); noData.writeBytes(ar(listOf("debian-binary" to "2.0\n".toByteArray())))
        assertThrows(java.io.IOException::class.java) { Archives.extractDeb(noData, tmpDir()) }
    }

    @Test fun deleteTreeDoesNotFollowLinks() {
        val keep = tmpDir(); File(keep, "precious.txt").writeText("x")
        val victim = tmpDir(); File(victim, "f.txt").writeText("y")
        Files.createSymbolicLink(File(victim, "link").toPath(), keep.toPath())
        Archives.deleteTree(victim)
        assertFalse(victim.exists())
        assertTrue(File(keep, "precious.txt").exists())
    }
}
