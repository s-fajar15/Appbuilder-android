package dev.appbuilder

/** Every user-facing English message of folders opened in place. Translations live in [StorageTexts]. */
object StorageMsg {
    const val OPEN_FOLDER = "Open folder"
    const val ALLOW = "Allow access to all files"
    const val NEEDS_ACCESS = "To edit files where they are, App Builder needs access to all files. Turn it on in the next screen, then come back."
    const val NO_PATH = "This folder cannot be opened in place. It will be imported as a copy instead."
    const val OPENED_IN_PLACE = "Opened where it is"
    const val NEW_FOLDER = "New folder"
    const val NEW_FOLDER_HERE = "New folder here"
    const val FOLDER_NAME = "Folder name"
    const val REMOVE_TITLE = "Remove from the list?"
    const val REMOVE_BODY = "The folder and its files stay in your storage. Only the shortcut in App Builder is removed."
    const val REMOVE = "Remove"
    const val REMOVE_BUTTON = "Remove from list"
    const val COPY_FOR_BUILD = "Android and Flutter projects are imported as a copy and kept in sync with the folder."
    const val BROWSE = "Browse storage"
    const val BROWSE_TITLE = "Browse files"
    const val OPEN_THIS_FOLDER = "Open this folder"
    const val EMPTY_FOLDER = "This folder is empty."
    const val USE_IMPORT = "This is an Android or Flutter project. Use Import folder so it stays in sync."
    const val FILE_EXISTS = "A file or folder with this name already exists."
    const val SAVE_IN = "Save in"
    const val IN_STORAGE = "Phone storage"
    const val IN_APP = "App Builder"
    const val CHANGE_FOLDER = "Change folder"
    const val CANT_CREATE = "Could not create the folder here."
    const val DEFAULT_PARENT_NAME = "Projek"
    const val START = "Start"
    const val OPEN_FROM_STORAGE = "Open from storage"
    const val GLASS = "Glass effect"
    const val GLASS_HINT = "Soft translucent bars and sheets. Turn off for a solid look."
    const val IN_PLACE = "In place"
    const val SECTION_EDITOR = "Editor"
    const val SECTION_TOOLS = "Accounts and build"
    const val OPENED_COPY = "Opened as a copy in App Builder. The original file is not changed."
    const val MISSING = "This folder is no longer in your storage."
}

/** Folders that are edited where they are in storage, without a copy. Pure logic, tested on the JVM. */
object ExternalFolders {
    const val PRIMARY = "/storage/emulated/0"

    /**
     * The real path of a folder picked with the system folder picker, from its document id ("primary:Download/app").
     * Null for providers that are not plain storage (cloud drives, Downloads provider) so the caller can fall back to a copy.
     */
    fun treeToPath(docId: String, primary: String = PRIMARY): String? {
        val i = docId.indexOf(':')
        if (i <= 0) return null
        val volume = docId.substring(0, i)
        val rel = docId.substring(i + 1).trim('/')
        if (rel.split('/').any { it == ".." || it == "." }) return null
        val base = when {
            volume == "primary" -> primary
            Regex("^[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}$").matches(volume) -> "/storage/$volume"
            else -> return null
        }
        return if (rel.isEmpty()) base else "$base/$rel"
    }

    /**
     * Android (Gradle) and Flutter projects are built, so they are imported as a copy and kept in sync with the folder.
     * Everything else (Python, JavaScript, web, C, notes, ...) is edited where it is.
     * [names] are the paths below the folder, one level deep ("settings.gradle.kts", "myapp/pubspec.yaml"); [pubspec] is the text of its pubspec.yaml, if any.
     */
    fun needsCopy(names: Collection<String>, pubspec: String?): Boolean {
        val shallow = names.filter { it.trim('/').count { c -> c == '/' } <= 1 }
        if (shallow.any { it.substringAfterLast('/') in setOf("settings.gradle", "settings.gradle.kts") }) return true
        return shallow.any { it.substringAfterLast('/') == "pubspec.yaml" } && pubspec != null && Regex("(?m)^\\s*flutter\\s*:").containsMatchIn(pubspec)
    }

    /**
     * The path in shared storage behind a path that a file descriptor or another app reports
     * (/sdcard/x, /mnt/user/0/primary/x, /data/media/0/x, /mnt/pass_through/0/emulated/0/x). Null when it is not shared storage.
     */
    fun normalizeStoragePath(p: String): String? {
        val rules = listOf(
            Regex("^/storage/emulated/0(/.*)?$") to "",
            Regex("^/sdcard(/.*)?$") to "",
            Regex("^/storage/self/primary(/.*)?$") to "",
            Regex("^/mnt/user/0/primary(/.*)?$") to "",
            Regex("^/data/media/0(/.*)?$") to "",
            Regex("^/mnt/pass_through/0/emulated/0(/.*)?$") to "",
            Regex("^/mnt/runtime/(?:default|read|write)/emulated/0(/.*)?$") to "",
        )
        if (p.split('/').any { it == ".." }) return null
        for ((re, _) in rules) re.matchEntire(p)?.let { return PRIMARY + (it.groupValues[1]) }
        Regex("^/storage/([0-9A-Fa-f]{4}-[0-9A-Fa-f]{4})(/.*)?$").matchEntire(p)?.let { return p }
        return null
    }

    /** Templates that are edited and run in place; Android and the Linux-based Dart and Flutter stay inside App Builder. */
    fun canLiveInStorage(templateId: String): Boolean = templateId !in setOf("android", "flutter", "dart")

    /** Where new projects go by default: a "Projek" folder in the phone's storage. */
    fun defaultParent(primary: String = PRIMARY): String = "$primary/${StorageMsg.DEFAULT_PARENT_NAME}"

    /** A folder name for a new folder: no slashes, not "." or "..", not hidden-only. */
    fun validFolderName(name: String): Boolean {
        val n = name.trim()
        return n.isNotEmpty() && n != "." && n != ".." && n.none { it == '/' || it == '\\' || it == '\u0000' } && n.length <= 120
    }

    /** The list of opened folders, one absolute path per line. Blank and duplicate lines are dropped. */
    fun parse(text: String): List<String> =
        text.lineSequence().map { it.trim() }.filter { it.startsWith("/") }.distinct().toList()

    fun format(paths: List<String>): String = paths.distinct().joinToString("\n") + "\n"

    fun add(paths: List<String>, path: String): List<String> = if (path in paths) paths else paths + path

    fun remove(paths: List<String>, path: String): List<String> = paths.filter { it != path }

    /** True when [path] is inside [root] (or is it): used to tell a project App Builder owns from one opened in place. */
    fun inside(path: String, root: String): Boolean {
        val r = root.trimEnd('/')
        return path == r || path.startsWith("$r/")
    }
}
