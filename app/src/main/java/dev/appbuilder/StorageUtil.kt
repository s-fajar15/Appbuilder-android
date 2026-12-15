package dev.appbuilder

import java.io.File
import java.nio.file.Files

/** Disk usage helpers for the Toolchain screen. Pure JVM, so they are tested. */
object StorageUtil {
    /** Size of everything under [f]; symbolic links are counted as links, never followed. Stops after [limit] files. */
    fun dirSize(f: File, limit: Int = 300_000): Long {
        var n = 0
        fun walk(x: File): Long {
            if (n++ > limit || Files.isSymbolicLink(x.toPath())) return 0L
            if (x.isFile) return x.length()
            return x.listFiles()?.sumOf { walk(it) } ?: 0L
        }
        return if (f.exists()) walk(f) else 0L
    }

    /** 1.2 GB, 186 MB, 12 KB, 0 B. One decimal only for GB. */
    fun format(bytes: Long): String = when {
        bytes >= 1_000_000_000L -> String.format(java.util.Locale.US, "%.1f GB", bytes / 1e9)
        bytes >= 1_000_000L -> "${(bytes / 1_000_000L)} MB"
        bytes >= 1_000L -> "${bytes / 1_000L} KB"
        else -> "$bytes B"
    }

    /** Bar weights: each non-zero part keeps a visible minimum share so small parts do not vanish. */
    fun weights(sizes: List<Long>, minShare: Float = 0.04f): List<Float> {
        val total = sizes.sum().toFloat()
        if (total <= 0f) return sizes.map { 0f }
        return sizes.map { if (it <= 0L) 0f else maxOf(it / total, minShare) }
    }
}
