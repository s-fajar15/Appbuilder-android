package dev.appbuilder

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File
import java.io.FileNotFoundException

/** The folder a project was imported from, and a two-way sync with it. Android part; the decisions are in [FolderSync]. */
object FolderLink {
    private const val LINK = ".appbuilder-link"
    private const val BASE = ".appbuilder-sync"

    class Link(val uri: String, val sub: String)

    fun get(dir: File): Link? {
        val f = File(dir, LINK).takeIf { it.isFile } ?: return null
        val l = f.readLines()
        val uri = l.getOrNull(0)?.trim().orEmpty()
        if (uri.isEmpty()) return null
        return Link(uri, l.getOrNull(1)?.trim().orEmpty().trim('/'))
    }

    fun set(dir: File, uri: String, sub: String = "") {
        File(dir, LINK).writeText(uri + "\n" + sub.trim('/') + "\n")
        File(dir, BASE).delete() // a new folder starts with a clean record
    }

    fun clear(dir: File) { File(dir, LINK).delete(); File(dir, BASE).delete() }

    /** One file in the folder: where it is, and how it looks. */
    private class Remote(val docId: String, val sig: Sig)

    private class Side(val files: Map<String, Remote>, val dirs: Map<String, String>, val rootId: String)

    private val cols = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED, DocumentsContract.Document.COLUMN_FLAGS,
    )

    class Result(val plan: SyncPlan, val readOnly: Boolean)

    /** Reads both sides and says what a sync would do. Nothing is changed. */
    fun check(ctx: Context, dir: File): Result {
        val link = get(dir) ?: throw IllegalStateException(SyncMsg.NOT_LINKED)
        val (tree, side) = scanRemote(ctx, link)
        val local = scanLocal(dir)
        val plan = FolderSync.plan(local, side.files.mapValues { it.value.sig }, FolderSync.parseBase(File(dir, BASE).takeIf { it.isFile }?.readText().orEmpty()))
        return Result(plan, readOnly = !canWrite(ctx, tree, side.rootId))
    }

    /** Copies what the plan says; [preferFolder] decides the files that changed on both sides. Returns (pulled, pushed, failed names). */
    fun apply(ctx: Context, dir: File, preferFolder: Boolean, onProgress: (Int, Int) -> Unit = { _, _ -> }): Triple<Int, Int, List<String>> {
        val link = get(dir) ?: throw IllegalStateException(SyncMsg.NOT_LINKED)
        val resolver = ctx.contentResolver
        val (tree, side) = scanRemote(ctx, link)
        val local = scanLocal(dir)
        val baseText = File(dir, BASE).takeIf { it.isFile }?.readText().orEmpty()
        val plan = FolderSync.plan(local, side.files.mapValues { it.value.sig }, FolderSync.parseBase(baseText))
        val items = plan.resolved(preferFolder)
        val dirs = HashMap(side.dirs)
        var pulled = 0; var pushed = 0
        val failed = ArrayList<String>()
        items.forEachIndexed { i, it ->
            onProgress(i, items.size)
            try {
                if (!FolderSync.safeRel(it.path)) throw IllegalStateException("bad path")
                if (it.op == SyncOp.PULL) {
                    val r = side.files[it.path] ?: throw FileNotFoundException(it.path)
                    val out = File(dir, it.path)
                    out.parentFile?.mkdirs()
                    val tmp = File(out.path + ".ab-part")
                    resolver.openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree, r.docId))?.use { i2 -> tmp.outputStream().use { o -> i2.copyTo(o) } }
                        ?: throw FileNotFoundException(it.path)
                    if (out.exists()) out.delete()
                    if (!tmp.renameTo(out)) { tmp.copyTo(out, overwrite = true); tmp.delete() }
                    pulled++
                } else {
                    val src = File(dir, it.path)
                    val existing = side.files[it.path]
                    val uri = if (existing != null) DocumentsContract.buildDocumentUriUsingTree(tree, existing.docId)
                    else {
                        val parent = ensureDirs(resolver, tree, side.rootId, dirs, it.path.substringBeforeLast('/', ""))
                        DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, parent), mimeOf(src.name), src.name)
                            ?: throw FileNotFoundException(it.path)
                    }
                    (resolver.openOutputStream(uri, "wt") ?: throw FileNotFoundException(it.path)).use { o -> src.inputStream().use { i2 -> i2.copyTo(o) } }
                    pushed++
                }
            } catch (e: Exception) { failed += it.path }
        }
        onProgress(items.size, items.size)
        // Record how both sides look now. A file that failed is left out, so the next sync tries it again.
        val (_, after) = scanRemote(ctx, link)
        val base = FolderSync.newBase(scanLocal(dir), after.files.mapValues { it.value.sig }).filterKeys { it !in failed }
        File(dir, BASE).writeText(FolderSync.formatBase(base))
        return Triple(pulled, pushed, failed)
    }

    private fun mimeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "xml" -> "text/xml"; "json" -> "application/json"
        "txt", "md", "kt", "java", "gradle", "kts", "properties", "dart", "py", "yaml", "yml" -> "text/plain"
        else -> "application/octet-stream"
    }

    fun scanLocal(dir: File): Map<String, Sig> {
        val out = LinkedHashMap<String, Sig>()
        val base = dir.path.length + 1
        dir.walkTopDown().onEnter { it == dir || !FolderSync.skipped(it.path.substring(base) + "/x") }
            .filter { it.isFile }.forEach {
                val rel = it.path.substring(base).replace(File.separatorChar, '/')
                if (!FolderSync.skipped(rel) && !rel.endsWith(".ab-part")) out[rel] = Sig(it.length(), it.lastModified())
            }
        return out
    }

    private fun scanRemote(ctx: Context, link: Link): Pair<Uri, Side> {
        val tree = Uri.parse(link.uri)
        val resolver = ctx.contentResolver
        val files = LinkedHashMap<String, Remote>()
        val dirs = HashMap<String, String>()
        try {
            var rootId = DocumentsContract.getTreeDocumentId(tree)
            // The project may be a folder inside the one that was picked.
            for (part in link.sub.split('/').filter { it.isNotEmpty() }) rootId = child(resolver, tree, rootId, part) ?: throw FileNotFoundException(part)
            fun walk(docId: String, rel: String) {
                val items = ArrayList<Array<String?>>()
                resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId), cols, null, null, null)?.use { c ->
                    while (c.moveToNext()) items += arrayOf(c.getString(0), c.getString(1), c.getString(2), c.getLong(3).toString(), c.getLong(4).toString())
                } ?: throw FileNotFoundException(link.uri)
                for (it in items) {
                    val name = it[1].orEmpty()
                    if (name.isEmpty() || name.contains('/')) continue
                    val path = rel + name
                    if (it[2] == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (FolderSync.skipped("$path/x")) continue
                        dirs[path] = it[0]!!
                        walk(it[0]!!, "$path/")
                    } else if (!FolderSync.skipped(path)) files.putIfAbsent(path, Remote(it[0]!!, Sig(it[3]!!.toLong(), it[4]!!.toLong())))
                }
            }
            walk(rootId, "")
            return tree to Side(files, dirs, rootId)
        } catch (e: SecurityException) { throw IllegalStateException(SyncMsg.LOST_ACCESS) }
        catch (e: FileNotFoundException) { throw IllegalStateException(SyncMsg.LOST_ACCESS) }
        catch (e: IllegalArgumentException) { throw IllegalStateException(SyncMsg.LOST_ACCESS) }
    }

    private fun child(resolver: android.content.ContentResolver, tree: Uri, parent: String, name: String): String? {
        resolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent), cols, null, null, null)?.use { c ->
            while (c.moveToNext()) if (c.getString(1) == name) return c.getString(0)
        }
        return null
    }

    private fun canWrite(ctx: Context, tree: Uri, rootId: String): Boolean = runCatching {
        ctx.contentResolver.query(DocumentsContract.buildDocumentUriUsingTree(tree, rootId), arrayOf(DocumentsContract.Document.COLUMN_FLAGS), null, null, null)?.use { c ->
            c.moveToFirst() && (c.getInt(0) and DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE) != 0
        } ?: false
    }.getOrDefault(false)

    /** Document id of the folder [rel] (made when missing). */
    private fun ensureDirs(resolver: android.content.ContentResolver, tree: Uri, rootId: String, known: MutableMap<String, String>, rel: String): String {
        if (rel.isEmpty()) return rootId
        known[rel]?.let { return it }
        val parentRel = rel.substringBeforeLast('/', "")
        val parent = ensureDirs(resolver, tree, rootId, known, parentRel)
        val name = rel.substringAfterLast('/')
        val made = DocumentsContract.createDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, parent), DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: throw FileNotFoundException(rel)
        val id = DocumentsContract.getDocumentId(made)
        known[rel] = id
        return id
    }
}
