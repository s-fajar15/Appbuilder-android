package dev.appbuilder

/** Every user-facing English message of the folder link. Translations live in [SyncTexts]. */
object SyncMsg {
    const val NOT_LINKED = "This project is not linked to a folder."
    const val LOST_ACCESS = "App Builder can no longer open the linked folder. Link it again."
    const val NOTHING = "Everything is in sync."
    const val DONE = "Synced with the folder"
    const val LINKED = "Linked to the folder"
    const val UNLINKED = "Link removed. The files stay where they are."
    const val CHECKING = "Checking the folder"
    const val READ_ONLY = "The folder cannot be written to. Only changes from the folder can be taken."
    fun parts(pull: Int, push: Int, conflicts: Int) = buildList {
        if (pull > 0) add("$pull from the folder")
        if (push > 0) add("$push to the folder")
        if (conflicts > 0) add("$conflicts in both")
    }
    fun summary(pull: Int, push: Int, conflicts: Int) = parts(pull, push, conflicts).joinToString(" · ")
    fun failed(name: String) = "Could not copy $name"
}

/** Size and time of a file on one side. Compared with what was seen at the last sync, never between the two sides. */
data class Sig(val size: Long, val mtime: Long)

enum class SyncOp { PULL, PUSH, CONFLICT }

data class SyncItem(val path: String, val op: SyncOp, val isNew: Boolean)

class SyncPlan(val items: List<SyncItem>, /** Files that are the same on both sides and not yet in the sync record. */ val adopt: List<String> = emptyList()) {
    val pulls get() = items.filter { it.op == SyncOp.PULL }
    val pushes get() = items.filter { it.op == SyncOp.PUSH }
    val conflicts get() = items.filter { it.op == SyncOp.CONFLICT }
    val isEmpty get() = items.isEmpty()

    /** What to do with both-changed files: take the folder's version, or keep the project's. */
    fun resolved(preferFolder: Boolean): List<SyncItem> = items.map {
        if (it.op != SyncOp.CONFLICT) it else it.copy(op = if (preferFolder) SyncOp.PULL else SyncOp.PUSH)
    }
}

/**
 * Two-way sync between a project and the folder it came from. Pure logic, tested on the JVM.
 * A file is compared with what each side looked like at the last sync: changed on one side only, it is copied to the other;
 * changed on both, it is a conflict. Files are never deleted by a sync.
 */
object FolderSync {
    private val skipDirs = setOf(
        "build", ".gradle", ".idea", ".cxx", ".externalNativeBuild", "node_modules", "__pycache__", ".venv", "venv",
        ".dart_tool", ".pub-cache", ".git", "captures",
    )

    /** Build output, caches and App Builder's own files stay out of the sync, in both directions. */
    fun skipped(rel: String): Boolean {
        val parts = rel.trim('/').split('/')
        if (parts.dropLast(1).any { it in skipDirs }) return true
        val last = parts.last()
        return last in skipDirs || last.startsWith(".appbuilder") || last == "local.properties" || last == ".DS_Store"
    }

    fun plan(local: Map<String, Sig>, remote: Map<String, Sig>, base: Map<String, Pair<Sig, Sig>>): SyncPlan {
        val out = ArrayList<SyncItem>()
        val adopt = ArrayList<String>()
        for (path in (local.keys + remote.keys).sorted()) {
            if (skipped(path)) continue
            val l = local[path]; val r = remote[path]; val b = base[path]
            when {
                l != null && r != null -> when {
                    b == null -> if (l.size == r.size) adopt += path else out += SyncItem(path, SyncOp.CONFLICT, false)
                    else -> {
                        val lc = l != b.first; val rc = r != b.second
                        when {
                            lc && rc -> out += SyncItem(path, SyncOp.CONFLICT, false)
                            rc -> out += SyncItem(path, SyncOp.PULL, false)
                            lc -> out += SyncItem(path, SyncOp.PUSH, false)
                        }
                    }
                }
                l != null -> if (b == null) out += SyncItem(path, SyncOp.PUSH, true) else if (l != b.first) out += SyncItem(path, SyncOp.PUSH, true)
                r != null -> if (b == null) out += SyncItem(path, SyncOp.PULL, true) else if (r != b.second) out += SyncItem(path, SyncOp.PULL, true)
            }
        }
        return SyncPlan(out, adopt)
    }

    // ---- the record of the last sync: one line per file, "path<TAB>lsize<TAB>lmtime<TAB>rsize<TAB>rmtime"

    fun parseBase(text: String): Map<String, Pair<Sig, Sig>> {
        val m = LinkedHashMap<String, Pair<Sig, Sig>>()
        for (line in text.lineSequence()) {
            val f = line.split('\t')
            if (f.size != 5) continue
            val n = f.drop(1).map { it.toLongOrNull() ?: return@map null }
            if (n.any { it == null }) continue
            m[f[0]] = Sig(n[0]!!, n[1]!!) to Sig(n[2]!!, n[3]!!)
        }
        return m
    }

    fun formatBase(m: Map<String, Pair<Sig, Sig>>): String =
        m.entries.sortedBy { it.key }.joinToString("\n") { (p, s) -> "$p\t${s.first.size}\t${s.first.mtime}\t${s.second.size}\t${s.second.mtime}" } + "\n"

    /** The record after a sync: every file now on both sides, with how each side looks. */
    fun newBase(local: Map<String, Sig>, remote: Map<String, Sig>): Map<String, Pair<Sig, Sig>> =
        local.filterKeys { !skipped(it) && it in remote }.mapValues { (p, l) -> l to remote.getValue(p) }

    /** Path of a file below the linked folder: only simple names, no "..", so a provider cannot write outside the project. */
    fun safeRel(rel: String): Boolean = rel.isNotBlank() && !rel.startsWith("/") && rel.split('/').none { it.isEmpty() || it == "." || it == ".." }
}
