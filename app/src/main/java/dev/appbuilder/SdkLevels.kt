package dev.appbuilder

/**
 * Google publishes newer Android versions with a minor part (android-37.0, android-37.1), so an API level is
 * matched by its whole number: "37.1" counts as API 37.
 */
object SdkLevels {
    fun major(id: String): Int? = id.substringBefore('.').toIntOrNull()

    /** The repository id to install for [api]: the plain "37" if Google has it, otherwise the newest "37.x". */
    fun pick(api: Int, ids: List<String>): String? {
        val same = ids.filter { major(it) == api }
        return same.firstOrNull { it == api.toString() } ?: same.sortedWith(compareByDescending<String> { it.substringAfter('.', "0").toIntOrNull() ?: 0 }).firstOrNull()
    }
}
