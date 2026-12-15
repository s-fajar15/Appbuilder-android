package dev.appbuilder

import java.io.File
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Updates a project from a ZIP: files in the ZIP overwrite the project's files.
 * No Android dependency, so it can be unit tested on the JVM.
 *
 * Flow: [plan] (read only, for the preview) -> [apply] (writes a backup first) -> [undo] (restores the backup).
 */
object ZipUpdate {
    /** Entry inside a backup zip that lists the files the update created, so [undo] can remove them. */
    const val ADDED_LIST = ".zipupdate-added"

    class Plan(
        /** Folder removed from every ZIP path (e.g. "repo-main/"), or "" when the ZIP has no wrapper folder. */
        val prefix: String,
        val added: List<String>,
        val changed: List<String>,
        val unchanged: List<String>,
        /** Files that exist in the project but not in the ZIP (kept unless deleteMissing is set). */
        val onlyInProject: List<String>,
        /** ZIP entries ignored on purpose (build output, .git, unsafe paths ...). */
        val ignored: Int,
    ) {
        val writes: Int get() = added.size + changed.size
        val isEmpty: Boolean get() = writes == 0
    }

    class Result(val added: Int, val changed: Int, val deleted: Int, val backup: File?)

    /** Cleans a ZIP entry name. Returns null for names that must never be written (absolute escape, "..", empty). */
    fun clean(name: String): String? {
        var n = name.replace('\\', '/')
        while (n.startsWith("./")) n = n.substring(2)
        n = n.trimStart('/')
        if (n.isEmpty()) return null
        val parts = n.split('/')
        if (parts.any { it == ".." }) return null
        if (parts.any { it.contains('\u0000') }) return null
        return n
    }

    private fun ignoredPath(rel: String): Boolean =
        rel.startsWith("__MACOSX/") || rel.endsWith(".DS_Store") || FolderSync.skipped(rel)

    /** The single top-level folder shared by all files, or "" if there is none. */
    fun wrapper(files: List<String>): String {
        if (files.isEmpty()) return ""
        val tops = files.map { it.substringBefore('/', "") }
        if (tops.any { it.isEmpty() }) return ""   // a file at the root: no wrapper
        val first = tops.first()
        return if (tops.all { it == first }) "$first/" else ""
    }

    private fun crcOf(f: File): Long {
        val c = CRC32()
        val buf = ByteArray(16384)
        f.inputStream().use { i -> while (true) { val r = i.read(buf); if (r < 0) break; c.update(buf, 0, r) } }
        return c.value
    }

    private class Item(val entry: ZipEntry, val rel: String)

    private fun items(zip: ZipFile, dir: File): Pair<String, List<Item>> {
        val all = zip.entries().asSequence().filter { !it.isDirectory }.toList()
        val cleaned = all.mapNotNull { e -> clean(e.name)?.let { e to it } }
        val w = wrapper(cleaned.map { it.second })
        // A wrapper folder is only stripped when it is not a real folder of the project (e.g. a ZIP holding just "app/").
        val strip = if (w.isNotEmpty() && !File(dir, w.trimEnd('/')).isDirectory) w else ""
        return strip to cleaned.map { (e, n) -> Item(e, n.removePrefix(strip)) }
    }

    private fun projectFiles(dir: File): Map<String, File> {
        val out = HashMap<String, File>()
        val base = dir.toPath()
        dir.walkTopDown()
            .onEnter { !ignoredPath(base.relativize(it.toPath()).toString().replace(File.separatorChar, '/') + "/x") || it == dir }
            .filter { it.isFile }
            .forEach { f ->
                val rel = base.relativize(f.toPath()).toString().replace(File.separatorChar, '/')
                if (!ignoredPath(rel)) out[rel] = f
            }
        return out
    }

    fun plan(zipFile: File, dir: File): Plan = ZipFile(zipFile).use { zip ->
        val (prefix, list) = items(zip, dir)
        val mine = projectFiles(dir)
        val added = ArrayList<String>(); val changed = ArrayList<String>(); val same = ArrayList<String>()
        var ignored = 0
        val seen = HashSet<String>()
        for (it in list) {
            if (it.rel.isEmpty() || ignoredPath(it.rel)) { ignored++; continue }
            seen += it.rel
            val f = mine[it.rel]
            when {
                f == null -> added += it.rel
                f.length() == it.entry.size && it.entry.crc != -1L && crcOf(f) == it.entry.crc -> same += it.rel
                else -> changed += it.rel
            }
        }
        val only = mine.keys.filter { it !in seen }.sorted()
        Plan(prefix, added.sorted(), changed.sorted(), same.sorted(), only, ignored)
    }

    /**
     * Writes the ZIP's files into [dir]. Everything that is overwritten or deleted is first saved in [backup]
     * (a zip), together with the list of files that were created. With [deleteMissing], project files that are
     * not in the ZIP are deleted too (also backed up).
     */
    fun apply(zipFile: File, dir: File, backup: File, deleteMissing: Boolean = false): Result {
        val plan = plan(zipFile, dir)
        val base = dir.canonicalFile.path + File.separator
        backup.parentFile?.mkdirs()
        var deleted = 0
        ZipOutputStream(backup.outputStream().buffered()).use { bk ->
            fun save(rel: String) {
                val f = File(dir, rel)
                bk.putNextEntry(ZipEntry(rel))
                f.inputStream().use { it.copyTo(bk) }
                bk.closeEntry()
            }
            for (rel in plan.changed) save(rel)
            val gone = if (deleteMissing) plan.onlyInProject else emptyList()
            for (rel in gone) save(rel)
            bk.putNextEntry(ZipEntry(ADDED_LIST))
            bk.write(plan.added.joinToString("\n").toByteArray())
            bk.closeEntry()

            ZipFile(zipFile).use { zip ->
                val (_, list) = items(zip, dir)
                val want = (plan.added + plan.changed).toHashSet()
                for (it in list) {
                    if (it.rel !in want) continue
                    val out = File(dir, it.rel)
                    if (!out.canonicalPath.startsWith(base)) continue   // zip-slip, also through symbolic links
                    out.parentFile?.mkdirs()
                    zip.getInputStream(it.entry).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                }
            }
            for (rel in gone) { if (File(dir, rel).delete()) deleted++ }
        }
        if (deleteMissing) pruneEmptyDirs(dir)
        return Result(plan.added.size, plan.changed.size, deleted, backup)
    }

    /** Restores a backup written by [apply]: old files come back, created files are removed. */
    fun undo(backup: File, dir: File) {
        val base = dir.canonicalFile.path + File.separator
        var added = emptyList<String>()
        ZipFile(backup).use { zip ->
            for (e in zip.entries()) {
                if (e.isDirectory) continue
                if (e.name == ADDED_LIST) { added = zip.getInputStream(e).bufferedReader().readText().lines().filter { it.isNotBlank() }; continue }
                val out = File(dir, e.name)
                if (!out.canonicalPath.startsWith(base)) continue
                out.parentFile?.mkdirs()
                zip.getInputStream(e).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
            }
        }
        for (rel in added) {
            val f = File(dir, rel)
            if (f.canonicalPath.startsWith(base)) f.delete()
        }
        pruneEmptyDirs(dir)
    }

    private fun pruneEmptyDirs(dir: File) {
        dir.walkBottomUp().filter { it.isDirectory && it != dir && it.list().isNullOrEmpty() }.forEach { it.delete() }
    }
}
