package dev.appbuilder

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ProvisionerTest {
    private val xml = """
        <sdk:sdk-repository xmlns:sdk="x">
        <remotePackage path="platforms;android-35"><type-details/><revision><major>2</major></revision>
          <archives>
            <archive><complete><size>63000000</size><checksum type="sha1">aaa111</checksum><url>platform-35_r02.zip</url></complete></archive>
          </archives></remotePackage>
        <remotePackage path="build-tools;36.0.0"><archives>
            <archive><complete><size>60000000</size><checksum type="sha1">bbb222</checksum><url>build-tools_r36-macosx.zip</url></complete><host-os>macosx</host-os></archive>
            <archive><patches><patch><size>1</size><checksum type="sha1">zzz</checksum><url>patch.zip</url></patch></patches>
              <complete><size>61000000</size><checksum type="sha1">ccc333</checksum><url>build-tools_r36-linux.zip</url></complete><host-os>linux</host-os></archive>
          </archives></remotePackage>
        <remotePackage path="build-tools;36.0.0-rc1"><archives><archive><complete><size>1</size><checksum type="sha1">d</checksum><url>rc.zip</url></complete></archive></archives></remotePackage>
        <remotePackage path="extras;google;gcm"><archives><archive><complete><size>1</size><checksum type="sha1">e</checksum><url>x.zip</url></complete></archive></archives></remotePackage>
        </sdk:sdk-repository>
    """.trimIndent()

    @Test fun repoParsingPicksLinuxArchiveAndIgnoresPatches() {
        val m = SdkRepo.parse(xml)
        assertEquals(setOf("platforms;android-35", "build-tools;36.0.0"), m.keys)
        assertEquals("platform-35_r02.zip", m["platforms;android-35"]!!.url)
        assertEquals(63000000L, m["platforms;android-35"]!!.size)
        val bt = m["build-tools;36.0.0"]!!
        assertEquals("build-tools_r36-linux.zip", bt.url); assertEquals("ccc333", bt.sha1)
    }

    @Test fun gradleVersionsSkipUnstableAndSortNewestFirst() {
        val json = """[
          {"version":"9.0.0","snapshot":false,"nightly":false,"broken":false,"rcFor":"","milestoneFor":""},
          {"version":"9.1-rc-1","rcFor":"9.1"},
          {"version":"8.11.1","snapshot":false,"rcFor":"","milestoneFor":""},
          {"version":"8.9","snapshot":false},
          {"version":"9.2.0","snapshot":true},
          {"version":"8.10.2","broken":true},
          {"version":"8.11.1"}
        ]"""
        assertEquals(listOf("9.0.0", "8.11.1", "8.9"), SdkRepo.parseGradleVersions(json))
    }

    @Test fun versionOrderingIsNumeric() {
        assertEquals(listOf("36.0.0", "35.0.1", "35.0.0", "9.0.0"), listOf("9.0.0", "35.0.0", "36.0.0", "35.0.1").sortedWith(SdkRepo.versionDesc))
    }

    @Test fun jdkAssetPrefersArm64() {
        val pick = SdkRepo.pickJdkAsset(listOf("notes.txt" to "u0", "jdk21-x64.tar.gz" to "u1", "OpenJDK-21-aarch64.tar.gz" to "u2"))
        assertEquals("u2", pick)
        assertEquals("u1", SdkRepo.pickJdkAsset(listOf("jdk21-x64.tar.gz" to "u1")))
        assertThrows(IllegalStateException::class.java) { SdkRepo.pickJdkAsset(listOf("a.txt" to "u")) }
    }

    @Test fun elfChecks() {
        val arm = ByteArray(64).also { it[0] = 0x7f; it[1] = 'E'.code.toByte(); it[18] = 183.toByte() }
        assertEquals("ARM64", ElfCheck.arch(arm))
        val x86 = arm.copyOf().also { it[18] = 62 }
        assertEquals("x86-64", ElfCheck.arch(x86))
        assertEquals("not an ELF file", ElfCheck.arch(ByteArray(64)))
        assertTrue(ElfCheck.isGlibc("....ld-linux-aarch64.so.1....".toByteArray()))
        assertFalse(ElfCheck.isGlibc("/system/bin/linker64".toByteArray()))
    }

    @Test fun versionIdIsValidated() {
        SdkRepo.checkVersionId("8.11.1"); SdkRepo.checkVersionId("36")
        assertThrows(IllegalArgumentException::class.java) { SdkRepo.checkVersionId("../x") }
        assertThrows(IllegalArgumentException::class.java) { SdkRepo.checkVersionId("8.x") }
    }

    private fun tmp() = Files.createTempDirectory("prov").toFile()

    @Test fun zipExtractionBlocksPathTraversalAndMarksBinExecutable() {
        val d = tmp(); val z = File(d, "a.zip")
        ZipOutputStream(z.outputStream()).use { zo ->
            zo.putNextEntry(ZipEntry("gradle-8.0/bin/gradle")); zo.write("x".toByteArray()); zo.closeEntry()
            zo.putNextEntry(ZipEntry("../evil.txt")); zo.write("bad".toByteArray()); zo.closeEntry()
        }
        val out = File(d, "out")
        Archives.extract(z, out)
        assertTrue(File(out, "gradle-8.0/bin/gradle").exists())
        assertTrue(File(out, "gradle-8.0/bin/gradle").canExecute())
        assertFalse(File(d, "evil.txt").exists())
    }

    private fun tarEntry(name: String, body: ByteArray, type: Char = '0', mode: Int = 420): ByteArray {
        val h = ByteArray(512)
        fun put(s: String, off: Int) { s.toByteArray().copyInto(h, off) }
        put(name, 0); put("%07o".format(mode), 100); put("%011o".format(body.size), 124); h[156] = type.code.toByte()
        val pad = (512 - body.size % 512) % 512
        return h + body + ByteArray(pad)
    }

    @Test fun tarGzExtraction() {
        val d = tmp(); val t = File(d, "a.tar.gz")
        GZIPOutputStream(t.outputStream()).use { g ->
            g.write(tarEntry("jdk/bin/", ByteArray(0), '5', 493))
            g.write(tarEntry("jdk/bin/java", "ELF".toByteArray(), '0', 493))
            g.write(tarEntry("../escape", "x".toByteArray()))
            g.write(ByteArray(1024))
        }
        val out = File(d, "o")
        Archives.extract(t, out)
        assertEquals("ELF", File(out, "jdk/bin/java").readText())
        assertTrue(File(out, "jdk/bin/java").canExecute())
        assertFalse(File(d, "escape").exists())
    }

    @Test fun installedListingReadsTheFolders() {
        val r = tmp()
        File(r, "gradle/gradle-8.11.1/lib").mkdirs(); File(r, "gradle/gradle-9.0.0/lib").mkdirs(); File(r, "gradle/gradle-7.0").mkdirs()
        File(r, "android-sdk/platforms/android-35").mkdirs(); File(r, "android-sdk/platforms/android-35/android.jar").writeText("j")
        File(r, "android-sdk/build-tools/35.0.0").mkdirs()
        val p = Provisioner(r)
        assertEquals(listOf("9.0.0", "8.11.1"), p.installedGradle())
        assertEquals(listOf("35"), p.installedPlatforms())
        assertEquals(listOf("35.0.0"), p.installedBuildTools())
        assertFalse(p.jdkInstalled()); assertFalse(p.licensesAccepted())
        p.acceptLicenses(); assertTrue(p.licensesAccepted())
        p.remove("gradle", "9.0.0"); assertEquals(listOf("8.11.1"), p.installedGradle())
    }

    @Test fun installingSdkNeedsLicenseFirst() {
        val p = Provisioner(tmp())
        val e = assertThrows(IllegalStateException::class.java) { p.installPlatform("35") }
        assertTrue(e.message!!.contains("license", true))
    }

    @Test fun cliStatusAndHelp() {
        val r = tmp()
        val out = ByteArrayOutputStream(); val old = System.out
        System.setOut(java.io.PrintStream(out))
        try {
            assertEquals(0, AbCli.run(listOf("status"), Provisioner(r)))
            assertEquals(2, AbCli.run(listOf("install"), Provisioner(r)))
            assertEquals(2, AbCli.run(listOf("nope"), Provisioner(r)))
        } finally { System.setOut(old) }
        val s = out.toString()
        assertTrue(s.contains("JDK")); assertTrue(s.contains("ab install gradle"))
    }
}
