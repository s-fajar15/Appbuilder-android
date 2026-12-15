package dev.appbuilder

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup of the toolchain to one ZIP and back, so a reinstall of App Builder does not need new downloads.
 * Paths in the ZIP are relative to the environment folder (jdk/..., gradle/..., android-sdk/platforms/...).
 */
object Backup {
    class Part(val id: String, val label: String, val paths: List<String>)

    val parts = listOf(
        Part("jdk", "JDK", listOf("jdk", "lib-compat", "prefix")),
        Part("gradle", "Gradle", listOf("gradle")),
        Part("platforms", "Android platforms", listOf("android-sdk/platforms", "android-sdk/licenses")),
        Part("buildtools", "Build-tools", listOf("android-sdk/build-tools", "android-sdk/platform-tools")),
        Part("libs", "Downloaded libraries", listOf("gradle-home", "flutter-gradle")),
        // The Linux filesystem (rootfs) is not backed up: it holds symlinks and root-owned files a ZIP cannot keep. Setting it up again is a short download.
        Part("flutter", "Flutter SDK", listOf("flutter")),
        Part("dart", "Dart SDK", listOf("dart")),
        Part("pub", "Pub packages", listOf("pub-cache")),
    )

    private const val EXEC_LIST = "appbuilder-executables.txt"
    /** Running state inside gradle-home, not downloads. */
    private val skipInHome = setOf("daemon", "native", "notifications", ".tmp", "tmp")

    private fun skipped(rel: String): Boolean {
        if (rel.endsWith(".lock") || rel.endsWith("/gc.properties")) return true
        // Converted libraries are rebuilt from the downloads, and a restored copy can be refused by Gradle as modified.
        if (Regex("^(gradle-home|flutter-gradle)/caches/transforms-\\d+(/.*)?$").matches(rel)) return true
        for (home in listOf("gradle-home/", "flutter-gradle/")) if (rel.startsWith(home)) return rel.removePrefix(home).substringBefore('/') in skipInHome
        return false
    }

    private fun allowed(rel: String): Boolean = parts.any { p -> p.paths.any { rel == it || rel.startsWith("$it/") } }

    private fun files(root: File, ids: Set<String>): Sequence<Pair<String, File>> = parts.filter { it.id in ids }.asSequence().flatMap { p ->
        p.paths.asSequence().flatMap { rel ->
            val base = File(root, rel)
            if (!base.isDirectory) emptySequence()
            else base.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) }.filter { it.isFile }
                .map { f -> f.relativeTo(root).invariantSeparatorsPath to f }
                .filter { !skipped(it.first) }
        }
    }

    /** Size in bytes of one part, for the checkbox list. */
    fun size(root: File, id: String): Long = files(root, setOf(id)).sumOf { it.second.length() }

    /** Writes the chosen parts. Returns the number of files; [onFile] is called with a running count. */
    fun export(root: File, ids: Set<String>, out: OutputStream, onFile: (Int) -> Unit = {}): Int {
        var n = 0
        val exec = ArrayList<String>()
        ZipOutputStream(out.buffered(1 shl 16)).use { zip ->
            zip.setLevel(1) // jars are already compressed; speed matters more than size
            for ((rel, f) in files(root, ids)) {
                zip.putNextEntry(ZipEntry(rel))
                f.inputStream().use { it.copyTo(zip, 1 shl 16) }
                zip.closeEntry()
                if (f.canExecute()) exec += rel
                n++; if (n % 50 == 0) onFile(n)
            }
            // ZIP has no file modes, so executables (java, aapt2, ...) are listed and restored on import.
            zip.putNextEntry(ZipEntry(EXEC_LIST)); zip.write(exec.joinToString("\n").toByteArray()); zip.closeEntry()
        }
        onFile(n)
        return n
    }

    /** Restores a backup into [root]. Entries outside the known folders, or escaping [root], are ignored. */
    fun import(root: File, input: InputStream, onFile: (Int) -> Unit = {}): Int {
        root.mkdirs()
        val base = root.canonicalPath + File.separator
        var n = 0
        var execList = emptyList<String>()
        ZipInputStream(input.buffered(1 shl 16)).use { zip ->
            while (true) {
                val e = zip.nextEntry ?: break
                if (e.name == EXEC_LIST) { execList = zip.readBytes().toString(Charsets.UTF_8).lines().filter { it.isNotBlank() }; continue }
                if (e.isDirectory || !allowed(e.name) || skipped(e.name)) continue
                val target = File(root, e.name)
                if (!target.canonicalPath.startsWith(base)) continue
                target.parentFile?.mkdirs()
                target.outputStream().use { zip.copyTo(it, 1 shl 16) }
                n++; if (n % 50 == 0) onFile(n)
            }
        }
        for (rel in execList) if (allowed(rel)) File(root, rel).takeIf { it.isFile && it.canonicalPath.startsWith(base) }?.setExecutable(true, false)
        onFile(n)
        return n
    }
}
