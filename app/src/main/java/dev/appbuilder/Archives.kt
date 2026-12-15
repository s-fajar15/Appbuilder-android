package dev.appbuilder

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile

/** Archive handling with no Android dependency, shared by the app and the terminal command line (`ab`). */
object Archives {
    fun unzip(archive: File, dest: File) {
        val base = dest.canonicalPath + File.separator
        ZipFile(archive).use { zip ->
            for (e in zip.entries()) {
                val out = File(dest, e.name)
                if (!out.canonicalPath.startsWith(base)) continue
                if (e.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    zip.getInputStream(e).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                }
            }
        }
    }
    /** Deletes a folder without following symbolic links (File.deleteRecursively would delete what a link points to). */
    fun deleteTree(f: File) {
        val p = f.toPath()
        if (!Files.exists(p, LinkOption.NOFOLLOW_LINKS)) return
        Files.walkFileTree(p, object : SimpleFileVisitor<Path>() {
            override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult { Files.delete(file); return FileVisitResult.CONTINUE }
            override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult { Files.delete(dir); return FileVisitResult.CONTINUE }
        })
    }
    fun markExecutables(dest: File) {
        dest.walkTopDown().filter { it.isFile }.forEach { f ->
            val parent = f.parentFile?.name ?: ""
            if (parent == "bin" || f.name == "jspawnhelper" || f.name == "jexec" || (f.extension.isEmpty() && f.path.contains("build-tools"))) f.setExecutable(true, false)
        }
    }
    private fun cstr(b: ByteArray, off: Int, len: Int): String {
        var end = off; while (end < off + len && b[end].toInt() != 0) end++
        return String(b, off, end - off, Charsets.UTF_8)
    }
    private fun readFully(i: InputStream, b: ByteArray, len: Int = b.size): Boolean {
        var n = 0
        while (n < len) { val r = i.read(b, n, len - n); if (r < 0) return false; n += r }
        return true
    }
    private fun skipFully(i: InputStream, count: Long) {
        var left = count
        val sink = ByteArray(8192)
        while (left > 0) { val r = i.read(sink, 0, minOf(left, sink.size.toLong()).toInt()); if (r < 0) return; left -= r }
    }

    /**
     * Minimal tar reader: ustar, GNU long names, pax paths, symlinks, hardlinks, exec bits.
     * [strip]: when set, only entries below that folder are extracted and the folder is removed from their names
     * (a Termux .deb keeps everything under data/data/com.termux/files/usr).
     * [relocate]: absolute symlink targets that start with `first` are rewritten to start with `second`.
     */
    fun untar(input: InputStream, dest: File, strip: String? = null, relocate: Pair<String, String>? = null) {
        dest.mkdirs()
        val base = dest.canonicalPath + File.separator
        val cut = strip?.trim('/')?.let { "$it/" }
        fun mapName(n0: String): String? {
            var n = n0
            while (n.startsWith("./")) n = n.substring(2)
            n = n.trimStart('/')
            if (cut == null) return n
            if (n == cut.trimEnd('/')) return ""
            return if (n.startsWith(cut)) n.substring(cut.length) else null
        }
        val h = ByteArray(512)
        var longName: String? = null
        while (readFully(input, h)) {
            if (h.all { it.toInt() == 0 }) break
            var name = cstr(h, 0, 100)
            val prefix = cstr(h, 345, 155)
            if (prefix.isNotEmpty()) name = "$prefix/$name"
            val size = cstr(h, 124, 12).trim().ifEmpty { "0" }.toLong(8)
            val type = h[156].toInt().toChar()
            val mode = cstr(h, 100, 8).trim().ifEmpty { "0" }.toInt(8)
            val link = cstr(h, 157, 100)
            val pad = (512 - size % 512) % 512
            if (type == 'L' || type == 'x' || type == 'g') {
                val data = ByteArray(size.toInt()); readFully(input, data); skipFully(input, pad)
                val text = String(data, Charsets.UTF_8)
                if (type == 'L') longName = text.trimEnd('\u0000')
                else if (type == 'x') text.lines().forEach { l -> l.substringAfter(' ', "").takeIf { it.startsWith("path=") }?.let { longName = it.removePrefix("path=") } }
                continue
            }
            name = longName ?: name; longName = null
            val mapped = mapName(name)
            if (mapped == null || mapped.isEmpty()) { skipFully(input, size + pad); continue }
            name = mapped
            val out = File(dest, name)
            val ok = (out.canonicalPath + File.separator).startsWith(base) && out.canonicalPath + File.separator != base
            if (!ok) { skipFully(input, size + pad); continue }
            when (type) {
                '5' -> { out.mkdirs(); skipFully(input, size + pad) }
                '2' -> {
                    out.parentFile?.mkdirs()
                    val target = if (relocate != null && link.startsWith(relocate.first)) relocate.second + link.removePrefix(relocate.first) else link
                    try { Files.deleteIfExists(out.toPath()); Files.createSymbolicLink(out.toPath(), Paths.get(target)) } catch (_: Exception) {}
                    skipFully(input, size + pad)
                }
                '1' -> {
                    out.parentFile?.mkdirs()
                    val src = mapName(link)?.let { File(dest, it) }
                    if (src != null && src.exists()) { src.copyTo(out, true); if (src.canExecute()) out.setExecutable(true, false) }
                    skipFully(input, size + pad)
                }
                '0', '\u0000' -> {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { o ->
                        var left = size; val buf = ByteArray(65536)
                        while (left > 0) { val r = input.read(buf, 0, minOf(left, buf.size.toLong()).toInt()); if (r < 0) break; o.write(buf, 0, r); left -= r }
                    }
                    skipFully(input, pad)
                    if (mode and 0b001001001 != 0) out.setExecutable(true, false)
                }
                else -> skipFully(input, size + pad)
            }
        }
    }


    // ---- .deb (ar) support, used for packages from the Termux repository ----

    class ArEntry(val name: String, val offset: Long, val size: Long)

    /** Lists the members of an `ar` archive (a .deb is one: debian-binary, control.tar.*, data.tar.*). */
    fun arEntries(f: File): List<ArEntry> {
        val out = ArrayList<ArEntry>()
        RandomAccessFile(f, "r").use { r ->
            val magic = ByteArray(8)
            if (r.read(magic) != 8 || String(magic, Charsets.ISO_8859_1) != "!<arch>\n") throw IOException("Not a .deb file")
            var pos = 8L
            val h = ByteArray(60)
            while (pos + 60 <= r.length()) {
                r.seek(pos); r.readFully(h)
                val name = String(h, 0, 16, Charsets.ISO_8859_1).trim().removeSuffix("/")
                val size = String(h, 48, 10, Charsets.ISO_8859_1).trim().toLongOrNull() ?: throw IOException("Broken .deb header")
                out += ArEntry(name, pos + 60, size)
                pos += 60 + size + (size and 1L)
            }
        }
        return out
    }

    private class Window(private val f: RandomAccessFile, start: Long, private var left: Long) : InputStream() {
        init { f.seek(start) }
        override fun read(): Int { if (left <= 0) return -1; val b = f.read(); if (b >= 0) left--; return b }
        override fun read(b: ByteArray, off: Int, len: Int): Int {
            if (left <= 0) return -1
            val n = f.read(b, off, minOf(len.toLong(), left).toInt()); if (n > 0) left -= n; return n
        }
        override fun close() { f.close() }
    }

    /** xz is not part of the JDK; the org.tukaani:xz library is bundled in the app and found by name. */
    fun openXz(input: InputStream): InputStream = try {
        Class.forName("org.tukaani.xz.XZInputStream").getConstructor(InputStream::class.java).newInstance(input) as InputStream
    } catch (e: ClassNotFoundException) { throw IOException("The xz library is not available in this build") }

    /** Unpacks the files of a Termux package below [strip] into [dest]; absolute links into [relocate].first are redirected. */
    fun extractDeb(deb: File, dest: File, strip: String = "data/data/com.termux/files/usr", relocate: Pair<String, String>? = null) {
        val data = arEntries(deb).firstOrNull { it.name.startsWith("data.tar") } ?: throw IOException("No data.tar in this .deb")
        val raf = RandomAccessFile(deb, "r")
        val win = Window(raf, data.offset, data.size).buffered(1 shl 16)
        val stream = when {
            data.name.endsWith(".xz") -> openXz(win)
            data.name.endsWith(".gz") -> GZIPInputStream(win)
            data.name.endsWith(".zst") -> throw IOException("zstd packages are not supported")
            else -> win
        }
        stream.use { untar(it, dest, strip, relocate) }
    }

    /** Extracts a .zip or .tar.gz (detected from the first bytes) into [dest] and marks tool binaries executable. */
    fun extract(archive: File, dest: File) {
        dest.mkdirs()
        val head = archive.inputStream().use { val b = ByteArray(2); it.read(b); b }
        if (head[0] == 0x50.toByte() && head[1] == 0x4B.toByte()) unzip(archive, dest)
        else if (head[0] == 0x1f.toByte() && head[1] == 0x8b.toByte()) GZIPInputStream(archive.inputStream().buffered()).use { untar(it, dest) }
        else throw IllegalStateException("Unsupported archive (use .zip or .tar.gz)")
        markExecutables(dest)
    }
}
