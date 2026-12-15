package dev.appbuilder

import java.io.File

/** One installed JDK, Gradle, platform or build-tools version, as the Toolchain screen lists it. */
class Installed(val kind: String, val id: String, val label: String, val sizeBytes: Long, val active: Boolean)

/** Scans the environment folders on disk (no network). Pure java.io, so it runs in JVM tests. */
object InstalledVersions {
    private fun key(v: String): List<Int> = v.split('.', '-', '_').map { it.toIntOrNull() ?: 0 }

    /** Newest first, comparing dotted numbers part by part. */
    val newestFirst = Comparator<String> { a, b ->
        val x = key(a); val y = key(b)
        var r = 0
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) { r = -c; break }
        }
        r
    }

    /** Reads JAVA_VERSION from a JDK's release file; null when absent. */
    fun jdkVersion(javaHome: File): String? = runCatching {
        File(javaHome, "release").readLines()
            .firstOrNull { it.startsWith("JAVA_VERSION=") }
            ?.substringAfter('=')?.trim('"', ' ')
    }.getOrNull()

    fun jdk(javaHome: File, installed: Boolean, size: (File) -> Long): List<Installed> =
        if (!installed) emptyList()
        else listOf(Installed("jdk", "jdk", jdkVersion(javaHome) ?: javaHome.name, size(javaHome), true))

    fun gradle(root: File, activeName: String, size: (File) -> Long): List<Installed> {
        val dirs = File(root, "gradle").listFiles { f -> f.isDirectory && f.name.startsWith("gradle-") && File(f, "lib").isDirectory }.orEmpty()
        return dirs.map { it.name.removePrefix("gradle-") }.sortedWith(newestFirst).map { v ->
            Installed("gradle", v, v, size(File(root, "gradle/gradle-$v")), "gradle-$v" == activeName)
        }
    }

    fun platforms(sdkRoot: File, size: (File) -> Long): List<Installed> {
        val ids = File(sdkRoot, "platforms").listFiles { f -> File(f, "android.jar").exists() }.orEmpty()
            .mapNotNull { Regex("^android-(\\d+(\\.\\d+)?)$").find(it.name)?.groupValues?.get(1) }
            .sortedWith(newestFirst)
        return ids.mapIndexed { i, id -> Installed("platform", id, "Platform $id", size(File(sdkRoot, "platforms/android-$id")), i == 0) }
    }

    fun buildTools(sdkRoot: File, size: (File) -> Long): List<Installed> {
        val ids = File(sdkRoot, "build-tools").listFiles { f -> f.isDirectory && f.list()?.isNotEmpty() == true }.orEmpty()
            .map { it.name }.sortedWith(newestFirst)
        return ids.mapIndexed { i, id -> Installed("buildtools", id, "Build-tools $id", size(File(sdkRoot, "build-tools/$id")), i == 0) }
    }
}
