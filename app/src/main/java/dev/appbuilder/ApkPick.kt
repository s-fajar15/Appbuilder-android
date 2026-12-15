package dev.appbuilder

import java.io.File

/**
 * A project can split its APK by CPU (`splits { abi { ... } }`): the build then writes `app-arm64-v8a-debug.apk` and
 * `app-armeabi-v7a-debug.apk` instead of `app-debug.apk`. This picks the file that fits the phone. Pure logic.
 */
object ApkPick {
    private val abiTokens = listOf("arm64-v8a", "armeabi-v7a", "armeabi", "x86_64", "x86", "mips64", "mips")

    /** The CPU a file name is for (`app-arm64-v8a-debug.apk` is "arm64-v8a"), or null for a universal APK. */
    fun abiOf(name: String): String? {
        val parts = name.removeSuffix(".apk").split('-')
        // Longest tokens first, so "x86_64" is not read as "x86".
        for (t in abiTokens) {
            val tp = t.split('-')
            for (i in 0..parts.size - tp.size) if (parts.subList(i, i + tp.size) == tp) return t
        }
        return null
    }

    /** All APK names the build wrote, best first for a phone that supports [deviceAbis] (most preferred first). */
    fun rank(names: List<String>, deviceAbis: List<String>): List<String> {
        val apks = names.filter { it.endsWith(".apk", true) && !it.contains("unsigned", true) && !it.contains("unaligned", true) }.sorted()
        fun score(n: String): Int {
            val abi = abiOf(n) ?: return -1                       // universal: runs everywhere
            val i = deviceAbis.indexOf(abi)
            return if (i >= 0) i else deviceAbis.size + 1          // not for this phone: last
        }
        return apks.sortedBy { score(it) }
    }

    fun choose(names: List<String>, deviceAbis: List<String>): String? = rank(names, deviceAbis).firstOrNull()

    /** [expected] when it exists; otherwise the best APK next to it; otherwise [expected] (which does not exist). */
    fun find(expected: File, deviceAbis: List<String>): File {
        if (expected.isFile) return expected
        val dir = expected.parentFile ?: return expected
        val names = dir.list()?.toList() ?: return expected
        return choose(names, deviceAbis)?.let { File(dir, it) } ?: expected
    }

    /** Every APK in the folder of [expected], for showing all of them. */
    fun all(expected: File, deviceAbis: List<String>): List<File> {
        val dir = expected.parentFile ?: return emptyList()
        return rank(dir.list()?.toList().orEmpty(), deviceAbis).map { File(dir, it) }
    }
}

/** Finding what a build produced, for the terminal command `ab apk`. */
object BuildOutputs {
    private val skip = setOf("node_modules", ".git", ".gradle", "intermediates", "tmp", ".dart_tool")

    /** APK and AAB files in the build output folders of a project, APKs first (best for a 64-bit phone first), then AABs. */
    fun find(project: File): List<File> {
        val all = project.walkTopDown().onEnter { it == project || it.name !in skip }.filter { f ->
            val rel = f.relativeTo(project).path.replace('\\', '/')
            f.isFile && (f.name.endsWith(".apk") || f.name.endsWith(".aab")) && (rel.contains("build/outputs/") || rel.contains("build/app/outputs/"))
        }.toList()
        val apks = all.filter { it.name.endsWith(".apk") }
        val ranked = ApkPick.rank(apks.map { it.name }, listOf("arm64-v8a", "armeabi-v7a", "armeabi"))
        return ranked.flatMap { n -> apks.filter { it.name == n } }.distinct() + all.filter { it.name.endsWith(".aab") }.sortedBy { it.path }
    }

    /** Where `ab apk <project> save` puts a file: the phone's Download folder, named after the project. */
    fun target(downloads: File, project: String, file: File): File =
        File(downloads, if (file.name.startsWith(project)) file.name else "$project-${file.name}")
}
