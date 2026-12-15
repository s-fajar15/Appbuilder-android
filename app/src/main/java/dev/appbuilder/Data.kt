package dev.appbuilder

import android.content.Context
import android.net.Uri
import android.os.Build as DeviceBuild
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import java.io.File
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

const val META = ".appbuilder"
const val RUNNING = ".appbuilder-running"
const val OPENED = "Opened files"
const val HISTORY = ".appbuilder-history"

const val APK_MIME = "application/vnd.android.package-archive"

enum class BuildVariant(val label: String, val task: String, val path: String, val mime: String, val suffix: String, val button: String) {
    DEBUG("Debug", "assembleDebug", "app/build/outputs/apk/debug/app-debug.apk", APK_MIME, "debug.apk", "Build debug APK"),
    RELEASE_APK("Release APK", "assembleRelease", "app/build/outputs/apk/release/app-release.apk", APK_MIME, "release.apk", "Build release APK"),
    RELEASE_AAB("Release AAB", "bundleRelease", "app/build/outputs/bundle/release/app-release.aab", "application/octet-stream", "release.aab", "Build release AAB");

    val release: Boolean get() = this != DEBUG

    companion object {
        fun fromLabel(l: String): BuildVariant = values().firstOrNull { it.label == l } ?: DEBUG
    }
}

data class Project(
    val dir: File,
    val name: String,
    val pkg: String,
    val language: String,
    val ui: String,
    val modified: Long,
    val buildFailed: Boolean,
    /** False for a plain project (Python, web, C, ...): files to edit, no Gradle build. */
    val android: Boolean = true,
    /** Command typed into the terminal by the Run button of a plain project. Empty for web pages and notes. */
    val run: String = "",
) {
    /** A Flutter project: plain files plus `flutter build apk` in the Linux chroot (root needed). */
    val flutter: Boolean get() = !android && language == "Flutter"
    val dart: Boolean get() = !android && language == "Dart"
    val apk: File get() = output(BuildVariant.DEBUG)
    val log: File get() = File(dir, "$META-build.log")
    fun output(v: BuildVariant): File =
        if (flutter) File(dir, FlutterBuild.outputPath(v.release, v == BuildVariant.RELEASE_AAB))
        // A build that splits the APK by CPU has no app-debug.apk: use the file that fits this phone.
        else if (v == BuildVariant.RELEASE_AAB) File(dir, v.path)
        else ApkPick.find(File(dir, v.path), DeviceBuild.SUPPORTED_ABIS.toList())
    /** True when the folder is opened where it is in storage, not a copy inside App Builder. */
    val external: Boolean get() = !dir.path.contains("/files/Projects/")
    val displayPath: String get() = if (external) dir.path else "/Projects/${dir.name}"
}

sealed interface Analysis {
    val fileName: String
    val size: Long
}

data class Valid(
    override val fileName: String, override val size: Long, val cache: File, val prefix: String,
    val language: String, val ui: String, val compileSdk: String, val pkg: String, val suggestedName: String,
    /** The folder this was read from (a tree address from the system folder picker); null for a ZIP. */
    val source: String? = null,
) : Analysis

/** A ZIP or folder that is not an Android Gradle project but has files: imported as a plain project. */
data class Plain(
    override val fileName: String, override val size: Long, val cache: File, val prefix: String,
    val language: String, val run: String, val main: String, val suggestedName: String,
    val source: String? = null,
) : Analysis

data class Invalid(override val fileName: String, override val size: Long, val missing: List<String>, val reason: String? = null) : Analysis

class ProjectRepo(context: Context) {
    private val cache = context.cacheDir
    private val resolver = context.contentResolver
    val root = File(context.filesDir, "Projects").apply { mkdirs() }

    private val openedFile = File(context.filesDir, "opened-folders.txt")

    /** Folders edited where they are in storage. Missing ones are skipped but kept in the list. */
    fun opened(): List<String> = runCatching { if (openedFile.isFile) ExternalFolders.parse(openedFile.readText()) else emptyList() }.getOrDefault(emptyList())
    private fun saveOpened(l: List<String>) { openedFile.writeText(ExternalFolders.format(l)) }

    fun list(): List<Project> =
        (root.listFiles { f -> f.isDirectory }.orEmpty().toList() + opened().map(::File).filter { it.isDirectory }).map(::load).sortedByDescending { it.modified }

    /** The same check for a folder on the real file system (opened from the file browser or from "Open with"). */
    fun needsCopyDir(dir: File): Boolean = runCatching {
        val names = ArrayList<String>()
        var pubspec: String? = null
        for (c in dir.listFiles().orEmpty()) {
            names += c.name
            if (c.name == "pubspec.yaml") pubspec = c.readText().take(100_000)
            if (c.isDirectory && !c.name.startsWith(".") && c.name !in setOf("node_modules", "build", "venv", "__pycache__")) {
                for (d in c.listFiles().orEmpty()) { names += c.name + "/" + d.name; if (d.name == "pubspec.yaml" && pubspec == null) pubspec = d.readText().take(100_000) }
            }
        }
        ExternalFolders.needsCopy(names, pubspec)
    }.getOrDefault(false)

    /** Looks at a picked folder (two levels) and says whether it is an Android or Flutter project, which are imported as a copy. */
    fun needsCopy(tree: Uri): Boolean = runCatching {
        val rootId = DocumentsContract.getTreeDocumentId(tree)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
        fun children(id: String): List<Triple<String, String, Boolean>> {
            val out = ArrayList<Triple<String, String, Boolean>>()
            resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, id), cols, null, null, null)?.use { c ->
                while (c.moveToNext()) out += Triple(c.getString(0), c.getString(1) ?: "", c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR)
            }
            return out
        }
        val names = ArrayList<String>()
        var pubspec: String? = null
        fun readPub(id: String) {
            if (pubspec == null) pubspec = resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))?.use { it.readBytes().take(100_000).toByteArray().toString(Charsets.UTF_8) }
        }
        for ((id, name, dir) in children(rootId)) {
            names += name
            if (name == "pubspec.yaml") readPub(id)
            if (dir && !name.startsWith(".") && name !in setOf("node_modules", "build", "venv", ".venv", "__pycache__")) {
                for ((cid, cname, _) in children(id)) { names += "$name/$cname"; if (cname == "pubspec.yaml") readPub(cid) }
            }
        }
        ExternalFolders.needsCopy(names, pubspec)
    }.getOrDefault(false)

    /**
     * Opens a folder of the phone's storage as a project, without a copy: the project's files are the folder's files.
     * App Builder's own notes about it stay in one hidden file inside the folder.
     */
    fun openInPlace(dir: File): Project {
        if (!dir.isDirectory) throw java.io.FileNotFoundException(dir.path)
        if (!File(dir, META).exists()) adopt(dir)
        saveOpened(ExternalFolders.add(opened(), dir.path))
        return load(dir)
    }

    /** A new folder inside an opened one (or inside storage), created right away. */
    fun newFolder(parent: File, name: String): File? {
        if (!ExternalFolders.validFolderName(name)) return null
        val f = File(parent, name.trim())
        return if (f.exists() || !f.mkdirs()) null else f
    }

    fun load(dir: File): Project {
        val meta = Properties()
        val mf = File(dir, META)
        if (mf.exists()) mf.inputStream().use { meta.load(it) }
        return Project(
            dir = dir,
            name = meta.getProperty("name") ?: dir.name,
            pkg = meta.getProperty("package") ?: "",
            language = meta.getProperty("language") ?: "Kotlin",
            ui = meta.getProperty("ui") ?: "XML",
            modified = if (mf.exists()) mf.lastModified() else dir.lastModified(),
            buildFailed = meta.getProperty("lastBuild") == "failed",
            android = meta.getProperty("kind") != "plain",
            run = meta.getProperty("run") ?: "",
        )
    }

    private fun writeMeta(dir: File, name: String, pkg: String, lang: String, ui: String, plain: Boolean = false, run: String = "") {
        val p = Properties()
        p["name"] = name; p["package"] = pkg; p["language"] = lang; p["ui"] = ui
        if (plain) { p["kind"] = "plain"; p["run"] = run }
        File(dir, META).outputStream().use { p.store(it, null) }
    }

    fun touch(p: Project) { File(p.dir, META).setLastModified(System.currentTimeMillis()) }

    /** A copy inside App Builder is deleted; a folder opened in place is only taken off the list, its files stay. */
    fun delete(p: Project) {
        if (p.external) saveOpened(ExternalFolders.remove(opened(), p.dir.path)) else p.dir.deleteRecursively()
    }

    // ---- validation ----
    fun validateName(name: String, parent: File? = null): String? = when {
        !Regex("^[A-Za-z][A-Za-z0-9 _-]{0,39}$").matches(name) -> "Use letters, numbers, space, - or _"
        File(parent ?: root, name.trim()).exists() -> "A project with this name already exists"
        else -> null
    }

    fun validatePackage(pkg: String): String? =
        if (!Regex("^[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+$").matches(pkg)) "Example: com.example.myapp" else null

    // ---- create ----
    fun create(name: String, pkg: String, lang: String, ui: String): Project {
        val dir = File(root, name.trim())
        for ((path, text) in Templates.files(name.trim(), pkg, lang, ui)) {
            val f = File(dir, path)
            f.parentFile?.mkdirs()
            f.writeText(text)
        }
        writeMeta(dir, name.trim(), pkg, lang, ui)
        return load(dir)
    }

    /** A new project that is not Android: the template's files and nothing else. */
    fun createPlain(name: String, t: PlainTemplate, parent: File? = null): Project {
        val dir = File(parent ?: root, name.trim())
        for ((path, text) in PlainTemplates.files(t, name)) {
            val f = File(dir, path)
            f.parentFile?.mkdirs()
            f.writeText(text)
        }
        writeMeta(dir, name.trim(), "", t.language, "", plain = true, run = t.run)
        // A project made in the phone's storage is opened where it is: it is listed, not copied.
        if (parent != null) saveOpened(ExternalFolders.add(opened(), dir.path))
        return load(dir)
    }

    // ---- import ----
    fun analyze(uri: Uri): Analysis {
        var fileName = "project.zip"
        var size = 0L
        resolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { fileName = c.getString(it) }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 }?.let { size = c.getLong(it) }
            }
        }
        val tmp = File(cache, "import.zip")
        try {
            resolver.openInputStream(uri)?.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        } catch (e: Exception) {
            return Invalid(fileName, size, emptyList(), reason(e))
        }
        if (size == 0L) size = tmp.length()
        return try {
            ZipFile(tmp).use { zip -> inspect(zip, tmp, fileName, size) }
        } catch (e: Exception) {
            Invalid(fileName, size, emptyList(), "This file is not a readable ZIP (${reason(e)})")
        }
    }

    private fun reason(e: Exception) = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName

    /** Imports a folder picked with the system folder picker: packs it into the same temporary ZIP a ZIP import uses, then inspects that. */
    fun analyzeTree(tree: Uri): Analysis {
        var folderName = "project"
        val treeId: String
        try {
            treeId = DocumentsContract.getTreeDocumentId(tree)
            val rootUri = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
            resolver.query(rootUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) folderName = c.getString(0) ?: folderName
            }
        } catch (e: Exception) {
            return Invalid(folderName, 0, emptyList(), reason(e))
        }
        val skip = setOf("build", ".gradle", ".idea", ".cxx", "node_modules", "__pycache__", ".venv", "venv", ".dart_tool", ".pub-cache")
        val seen = HashSet<String>()
        val tmp = File(cache, "import.zip")
        var total = 0L
        try {
            ZipOutputStream(tmp.outputStream().buffered()).use { zos ->
                fun walk(docId: String, rel: String) {
                    val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
                    val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE)
                    val items = ArrayList<Triple<String, String, String>>()
                    resolver.query(children, cols, null, null, null)?.use { c -> while (c.moveToNext()) items += Triple(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "") }
                    for ((id, name, mime) in items) {
                        if (name.isEmpty() || name.contains('/')) continue
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (name !in skip) walk(id, "$rel$name/")
                        } else {
                            if (!seen.add("$rel$name")) continue // a provider that lists a name twice would make the ZIP fail
                            zos.putNextEntry(ZipEntry("$rel$name"))
                            try {
                                resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, id))?.use { total += it.copyTo(zos) }
                            } catch (_: java.io.FileNotFoundException) { /* an unreadable file is skipped, not fatal */ }
                            zos.closeEntry()
                        }
                    }
                }
                walk(treeId, "${folderName.replace('/', '_')}/")
            }
        } catch (e: Exception) {
            return Invalid(folderName, total, emptyList(), "Could not read the folder (${reason(e)})")
        }
        return try {
            ZipFile(tmp).use { zip -> inspect(zip, tmp, folderName, total, tree.toString()) }
        } catch (e: Exception) {
            Invalid(folderName, total, emptyList(), reason(e))
        }
    }

    private fun inspect(zip: ZipFile, tmp: File, fileName: String, size: Long, source: String? = null): Analysis {
        val names = zip.entries().asSequence().filter { !it.isDirectory }.map { it.name }.toList()
        // A Flutter project has android/settings.gradle too, so pubspec.yaml is checked first or only android/ would be imported.
        val pub = names.filter { it.substringAfterLast('/') == "pubspec.yaml" }.minByOrNull { it.count { c -> c == '/' } }
        if (pub != null && pub.count { it == '/' } <= 1) {
            val pp = pub.substringBeforeLast('/', "").let { if (it.isEmpty()) "" else "$it/" }
            val rel = names.filter { it.startsWith(pp) }.map { it.removePrefix(pp) }
            val d = PlainTemplates.detect(rel) { n -> zip.getEntry(pp + n)?.let { e -> zip.getInputStream(e).bufferedReader().use { it.readText() } } }
            if (d != null && (d.language == "Flutter" || d.language == "Dart")) {
                val suggested = fileName.removeSuffix(".zip").replace(Regex("[^A-Za-z0-9 _-]"), "").trimStart('-', '_', ' ', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9')
                return Plain(fileName, size, tmp, pp, d.language, d.run, d.main, suggested.ifEmpty { "project" }.take(40), source)
            }
        }
        val settings = names
            .filter { it.substringAfterLast('/') in setOf("settings.gradle", "settings.gradle.kts") }
            .minByOrNull { it.count { c -> c == '/' } }
        val prefix = settings?.substringBeforeLast('/', "")?.let { if (it.isEmpty()) "" else "$it/" } ?: ""
        val appBuild = listOf("app/build.gradle.kts", "app/build.gradle").map { prefix + it }.firstOrNull { it in names }
        val missing = buildList {
            if (settings == null) add("settings.gradle.kts")
            if (appBuild == null) add("app/build.gradle.kts")
        }
        if (missing.isNotEmpty()) {
            // Not an Android Gradle project: any folder with files still opens as a plain project.
            val plainPrefix = PlainTemplates.commonPrefix(names)
            val d = PlainTemplates.detect(names.map { it.removePrefix(plainPrefix) })
                ?: return Invalid(fileName, size, emptyList(), "The folder has no files")
            val suggested = fileName.removeSuffix(".zip").replace(Regex("[^A-Za-z0-9 _-]"), "").trimStart('-', '_', ' ', '0', '1', '2', '3', '4', '5', '6', '7', '8', '9')
            return Plain(fileName, size, tmp, plainPrefix, d.language, d.run, d.main, suggested.ifEmpty { "project" }.take(40), source)
        }
        val text = zip.getInputStream(zip.getEntry(appBuild!!)).bufferedReader().use { it.readText() }
        val lang = if (names.any { it.endsWith(".kt") }) "Kotlin" else "Java"
        val ui = if (text.contains("compose", ignoreCase = true)) "Jetpack Compose" else "XML"
        val sdk = Regex("compileSdk[^\\d\\n]*(\\d+)").find(text)?.groupValues?.get(1) ?: "unknown"
        val pkg = Regex("namespace\\s*=\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1)
            ?: Regex("applicationId\\s*=?\\s*\"([^\"]+)\"").find(text)?.groupValues?.get(1) ?: ""
        return Valid(fileName, size, tmp, prefix, lang, ui, sdk, pkg, fileName.removeSuffix(".zip").replace(Regex("[^A-Za-z0-9 _-]"), ""), source)
    }

    private fun unzipInto(cache: File, prefix: String, dir: File) {
        dir.mkdirs()
        val base = dir.canonicalPath + File.separator
        ZipFile(cache).use { zip ->
            for (e in zip.entries()) {
                if (!e.name.startsWith(prefix) || e.name == prefix) continue
                val out = File(dir, e.name.removePrefix(prefix))
                if (!out.canonicalPath.startsWith(base)) continue // zip-slip guard
                if (e.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    zip.getInputStream(e).use { i -> out.outputStream().use { o -> i.copyTo(o) } }
                }
            }
        }
    }

    fun importZip(a: Valid, name: String): Project {
        val dir = File(root, name.trim())
        unzipInto(a.cache, a.prefix, dir)
        writeMeta(dir, name.trim(), a.pkg, a.language, if (a.ui == "XML") "XML" else "Compose")
        a.source?.let { FolderLink.set(dir, it, a.prefix.substringAfter('/', "")) }
        a.cache.delete()
        return load(dir)
    }

    /**
     * A file opened from another app (file manager, share sheet). It is copied into the "Opened files" project so the
     * editor can work on it; the original is not changed. Returns the project and the file's name inside it.
     */
    fun importFile(uri: Uri): Pair<Project, String> {
        val dir = File(root, OPENED).apply { mkdirs() }
        if (!File(dir, META).exists()) writeMeta(dir, OPENED, "", "Files", "", plain = true)
        val displayName = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
        val raw = (displayName ?: uri.lastPathSegment ?: "file").substringAfterLast('/')
        val safe = raw.replace(Regex("[^A-Za-z0-9._ +-]"), "_").trim().trimStart('.').ifBlank { "file.txt" }.take(80)
        resolver.openInputStream(uri)?.use { i -> File(dir, safe).outputStream().use { o -> i.copyTo(o) } }
            ?: throw java.io.FileNotFoundException(uri.toString())
        File(dir, META).setLastModified(System.currentTimeMillis())
        return load(dir) to safe
    }

    fun importPlain(a: Plain, name: String): Project {
        val dir = File(root, name.trim())
        unzipInto(a.cache, a.prefix, dir)
        writeMeta(dir, name.trim(), "", a.language, "", plain = true, run = a.run)
        a.source?.let { FolderLink.set(dir, it, a.prefix.substringAfter('/', "")) }
        a.cache.delete()
        return load(dir)
    }

    /** Registers a folder that was cloned (not imported from a ZIP) as a project, reading what it can from the build files. */
    fun adopt(dir: File): Project {
        val reader = { n: String -> File(dir, n).takeIf { it.isFile && it.length() < 200_000 }?.readText() }
        if (File(dir, "pubspec.yaml").isFile) {
            val names = dir.walkTopDown().onEnter { it.name != ".git" && it.name != ".dart_tool" && it.name != "build" && it.name != "node_modules" }
                .filter { it.isFile }.take(4000).map { it.relativeTo(dir).path.replace('\\', '/') }.toList()
            PlainTemplates.detect(names, reader)?.takeIf { it.language == "Flutter" || it.language == "Dart" }?.let { d ->
                writeMeta(dir, dir.name, "", d.language, "", plain = true, run = d.run)
                return load(dir)
            }
        }
        val build = listOf("app/build.gradle.kts", "app/build.gradle").map { File(dir, it) }.firstOrNull { it.exists() }
        if (build == null) {
            val names = dir.walkTopDown().onEnter { it.name != ".git" && it.name != "node_modules" && it.name != "build" }
                .filter { it.isFile }.take(4000).map { it.relativeTo(dir).path.replace('\\', '/') }.toList()
            val d = PlainTemplates.detect(names, reader)
            writeMeta(dir, dir.name, "", d?.language ?: "Text", "", plain = true, run = d?.run ?: "")
            return load(dir)
        }
        val text = build.readText()
        val pkg = Regex("namespace\\s*=?\\s*[\"']([^\"']+)[\"']").find(text)?.groupValues?.get(1) ?: ""
        val kotlin = dir.walkTopDown().onEnter { it.name != ".git" && it.name != "build" }.take(4000).any { it.name.endsWith(".kt") }
        val compose = text.contains("compose", ignoreCase = true)
        writeMeta(dir, dir.name, pkg, if (kotlin) "Kotlin" else "Java", if (compose) "Compose" else "XML")
        return load(dir)
    }

    // ---- export ----
    fun export(p: Project): File {
        val out = File(File(cache, "exports").apply { mkdirs() }, "${p.dir.name}.zip")
        ZipOutputStream(out.outputStream().buffered()).use { zos ->
            p.dir.walkTopDown()
                .onEnter { it.name != "build" && it.name != ".gradle" && it.name != ".dart_tool" && !it.name.startsWith(META) }
                .filter { it.isFile && !it.name.startsWith(META) }
                .forEach { f ->
                    zos.putNextEntry(ZipEntry("${p.dir.name}/${f.relativeTo(p.dir).path}"))
                    f.inputStream().use { it.copyTo(zos) }
                    zos.closeEntry()
                }
        }
        return out
    }
}

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var theme: String get() = sp.getString("theme", "System")!!; set(v) = sp.edit().putString("theme", v).apply()
    var fontSize: Int get() = sp.getInt("fontSize", 13); set(v) = sp.edit().putInt("fontSize", v.coerceIn(9, 28)).apply()
    var autosave: Boolean get() = sp.getBoolean("autosave", true); set(v) = sp.edit().putBoolean("autosave", v).apply()
    var projectFolder: String get() = sp.getString("projectFolder", "") ?: ""; set(v) = sp.edit().putString("projectFolder", v).apply()
    var glass: Boolean get() = sp.getBoolean("glass", true); set(v) = sp.edit().putBoolean("glass", v).apply()
    var extensions: String get() = sp.getString("extensions", "")!!; set(v) = sp.edit().putString("extensions", v).apply()
    var wordWrap: Boolean get() = sp.getBoolean("wordWrap", true); set(v) = sp.edit().putBoolean("wordWrap", v).apply()
    var language: String get() = sp.getString("language", "System")!!; set(v) = sp.edit().putString("language", v).apply()
    var catalogUrl: String get() = sp.getString("catalogUrl", "")!!; set(v) = sp.edit().putString("catalogUrl", v).apply()
    var keyFile: String get() = sp.getString("keyFile", "")!!; set(v) = sp.edit().putString("keyFile", v).apply()
    var keyAlias: String get() = sp.getString("keyAlias", "")!!; set(v) = sp.edit().putString("keyAlias", v).apply()
    var keyPass: String get() = sp.getString("keyPass", "")!!; set(v) = sp.edit().putString("keyPass", v).apply()

    var term: TermSettings get() = TermSettings.decode(sp.getString("term", "")!!); set(v) = sp.edit().putString("term", v.encode()).apply()

    fun signing(): Signing? = keyFile.takeIf { it.isNotEmpty() && File(it).exists() && keyAlias.isNotEmpty() }?.let { Signing(File(it), keyAlias, keyPass) }
}

fun timeAgo(ms: Long): String {
    val d = System.currentTimeMillis() - ms
    val m = d / 60_000
    return when {
        m < 1 -> "Just now"
        m < 60 -> "$m min ago"
        m < 60 * 24 -> "${m / 60} h ago"
        m < 60 * 48 -> "Yesterday"
        m < 60 * 24 * 7 -> "${m / (60 * 24)} days ago"
        else -> "Last week"
    }
}

fun formatSize(b: Long): String = when {
    b >= 1_000_000 -> "%.1f MB".format(b / 1_000_000.0)
    b >= 1_000 -> "%.0f KB".format(b / 1_000.0)
    else -> "$b B"
}
