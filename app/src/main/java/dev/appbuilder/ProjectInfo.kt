package dev.appbuilder

import java.io.File

/** Small facts shown on a project card, read from the files themselves. */
object ProjectInfo {
    /** Current Git branch from .git/HEAD, or null when the folder is not a repository. */
    fun branch(dir: File): String? {
        val head = File(dir, ".git/HEAD").takeIf { it.isFile }?.readText()?.trim() ?: return null
        return if (head.startsWith("ref: refs/heads/")) head.removePrefix("ref: refs/heads/") else head.take(7).ifEmpty { null }
    }

    private val kotlinErr = Regex("""^e: (?:file://)?\S*?([^/\s]+\.kt):(\d+)(?::\d+)?:?\s+(.*)$""")
    private val javaErr = Regex("""^\S*?([^/\s]+\.java):(\d+):\s+error:\s+(.*)$""")

    private val dartErr = Regex("""^(?:\[[^\]]*]\s?)?(\S+\.dart):(\d+):\d+: (?:Error|error): (.*)$""")

    /** "File.kt:227" and the message, for the red card. Null when the log has no recognisable error. */
    fun errorSummary(log: String): Pair<String, String>? {
        val lines = log.lineSequence().map { it.trimEnd() }.toList()
        for (l in lines) {
            kotlinErr.find(l)?.let { return "${it.groupValues[1]}:${it.groupValues[2]}" to it.groupValues[3].trim() }
            javaErr.find(l)?.let { return "${it.groupValues[1]}:${it.groupValues[2]}" to it.groupValues[3].trim() }
            dartErr.find(l)?.let { return "${it.groupValues[1].substringAfterLast('/')}:${it.groupValues[2]}" to it.groupValues[3].trim() }
        }
        val i = lines.indexOfFirst { it.startsWith("* What went wrong:") }
        if (i >= 0) lines.drop(i + 1).firstOrNull { it.isNotBlank() }?.let { return "Gradle" to it.trim() }
        return null
    }

    fun errorOf(log: File): Pair<String, String>? =
        if (!log.isFile) null else runCatching { errorSummary(log.readText().takeLast(60_000)) }.getOrNull()
}
