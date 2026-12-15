package dev.appbuilder

/** The five steps shown while a build runs, worked out from the Gradle log. */
object BuildSteps {
    val labels = listOf("Configure", "Resolve dependencies", "Compile Kotlin", "Dex", "Package and sign")

    private val compile = Regex("""^> Task :\S*(compile\w*(Kotlin|Java\w*)|kapt\w*|ksp\w*|javac)""", RegexOption.IGNORE_CASE)
    private val dex = Regex("""^> Task :\S*(dex|desugar|mergeExtDex|mergeProjectDex|mergeLibDex)""", RegexOption.IGNORE_CASE)
    private val pack = Regex("""^> Task :\S*(package|assemble|sign|zipalign|createApk|bundle)""", RegexOption.IGNORE_CASE)

    /** Index (0..4) of the furthest step the log shows. Never goes back, so a late task line cannot rewind the list. */
    fun current(log: String): Int {
        var cur = 0
        for (raw in log.lineSequence()) {
            val l = raw.trim()
            val at = when {
                pack.containsMatchIn(l) -> 4
                dex.containsMatchIn(l) -> 3
                compile.containsMatchIn(l) -> 2
                l.startsWith("Download ") || l.contains("Resolving dependencies") || l.startsWith("> Task :") -> 1
                else -> 0
            }
            if (at > cur) cur = at
        }
        return cur
    }

    /** "Gradle memory: 768 MB" line written at the start of every build. */
    fun heapMb(log: String): Int? = Regex("""Gradle memory: (\d+) MB""").find(log)?.groupValues?.get(1)?.toIntOrNull()

    /** The last few lines worth showing in the small live log: blank lines and the JVM option echo are skipped. */
    fun tail(log: String, n: Int = 6): List<String> =
        log.lineSequence().map { it.trimEnd() }.filter { it.isNotBlank() && !it.startsWith("Picked up ") && !it.startsWith("-D") }.toList().takeLast(n)

    /** Gradle tasks that have started (lines such as "> Task :app:compileDebugKotlin"). */
    fun taskCount(log: String): Int = log.lineSequence().count { it.trim().startsWith("> Task :") }

    /** Libraries fetched so far ("Download https://..." lines). */
    fun downloadCount(log: String): Int = log.lineSequence().count { it.startsWith("Download ") }

    /** Rough time left in ms from how far the build got, or null while there is too little to go on. */
    fun etaMs(progress: Float, elapsedMs: Long): Long? {
        if (progress < 0.08f || progress >= 1f || elapsedMs < 3_000) return null
        return (elapsedMs / progress * (1f - progress)).toLong()
    }

    /** Live-log filter: 0 = everything, 1 = warnings, 2 = errors. */
    fun filterLog(lines: List<String>, mode: Int): List<String> = when (mode) {
        1 -> lines.filter { it.contains("warning", true) || it.startsWith("w: ") }
        2 -> lines.filter { it.contains("error", true) || it.startsWith("e: ") || it.contains("FAILED") }
        else -> lines
    }
}
