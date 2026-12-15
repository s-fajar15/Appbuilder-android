package dev.appbuilder

/**
 * Which pieces of work must survive the app going to the background (a download, an install, a running terminal).
 * Pure bookkeeping with no Android class, so it is unit-tested. [KeepAlive] turns it into a foreground service.
 */
class KeepAliveJobs {
    private val jobs = LinkedHashMap<String, String>()

    /** Adds or updates a job. Returns true when anything visible changed. */
    @Synchronized fun set(id: String, text: String): Boolean {
        val old = jobs.put(id, text)
        return old != text
    }

    @Synchronized fun remove(id: String): Boolean = jobs.remove(id) != null

    @Synchronized fun isEmpty(): Boolean = jobs.isEmpty()
    @Synchronized fun count(): Int = jobs.size

    /** Notification title and text: the single job as it is, or a count with the latest job. */
    @Synchronized fun summary(): Pair<String, String> {
        if (jobs.isEmpty()) return "" to ""
        val last = jobs.entries.last()
        return if (jobs.size == 1) last.value to "" else "${jobs.size} tasks running" to last.value
    }

    /** A status line such as "Downloading Gradle 8.14.3 42%" carries its own progress. Null means unknown. */
    companion object {
        fun percent(text: String): Int? = Regex("(\\d{1,3})%").find(text)?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 100)

        /** A status that ends the job: cleared, failed or finished. */
        fun finished(text: String?): Boolean = text == null || text.startsWith("Failed")
    }
}
