package dev.appbuilder

/** One entry of the Termux package index (a Debian "Packages" file). */
class DebPackage(val name: String, val version: String, val depends: List<String>, val filename: String, val size: Long, val sha256: String?)

/**
 * Reads the Termux repository index without any Android or XML class. Termux builds Android (bionic) packages,
 * which is the only place with complete JDKs and an ARM64 aapt2 that run on a phone without root.
 */
object TermuxRepo {
    const val BASE = "https://packages.termux.dev/apt/termux-main/"
    const val INDEX_DIR = "dists/stable/main/binary-aarch64/"
    /** The index may be published plain, gzipped or xz-compressed; they are tried in this order. */
    val INDEX_FILES = listOf("Packages", "Packages.gz", "Packages.xz")
    const val PREFIX = "/data/data/com.termux/files/usr"

    /** "a (>= 1.0), b | c, d:any" -> [a, b, d]. For alternatives the first one wins. */
    fun parseDepends(field: String?): List<String> =
        field.orEmpty().split(',').mapNotNull { part ->
            part.substringBefore('|').trim().substringBefore('(').trim().substringBefore(':').trim().takeIf { it.isNotEmpty() }
        }

    fun parse(text: String): Map<String, DebPackage> {
        val out = HashMap<String, DebPackage>()
        for (block in text.split(Regex("\n\\s*\n"))) {
            val f = HashMap<String, String>()
            var last: String? = null
            for (line in block.lines()) {
                if (line.isEmpty()) continue
                if (line[0] == ' ' || line[0] == '\t') { last?.let { f[it] = f[it].orEmpty() + " " + line.trim() }; continue }
                val i = line.indexOf(':'); if (i <= 0) continue
                val k = line.substring(0, i).trim(); f[k] = line.substring(i + 1).trim(); last = k
            }
            val name = f["Package"] ?: continue
            val file = f["Filename"] ?: continue
            if (f["Architecture"].let { it != null && it != "aarch64" && it != "all" }) continue
            out[name] = DebPackage(name, f["Version"].orEmpty(), parseDepends(f["Depends"]), file.removePrefix("./"), f["Size"]?.toLongOrNull() ?: 0L, f["SHA256"])
        }
        return out
    }

    /** Names that make no sense inside our own folder: Termux's own shell tooling and the X11 part of a JDK. */
    private val SKIP = setOf("bash", "dash", "dpkg", "apt", "coreutils", "busybox")
    fun skipped(name: String, rootName: String): Boolean {
        if (name == rootName) return false
        if (name.startsWith("termux-") || name in SKIP || name.endsWith("-x")) return true
        // A JDK must not drag in a different JDK that some package lists as an alternative.
        return Regex("^openjdk-\\d+$").matches(name)
    }

    class Plan(val packages: List<DebPackage>, val missing: List<String>)

    /** The package and everything it needs, dependencies first. Unknown or skipped names are reported, never fatal. */
    fun resolve(index: Map<String, DebPackage>, rootName: String): Plan {
        val root = index[rootName] ?: throw IllegalStateException("$rootName is not in the Termux repository")
        val order = ArrayList<DebPackage>(); val seen = HashSet<String>(); val missing = ArrayList<String>()
        fun visit(p: DebPackage) {
            if (!seen.add(p.name)) return
            for (d in p.depends) {
                if (skipped(d, rootName)) continue
                val dp = index[d]
                if (dp == null) { if (d !in missing) missing += d } else visit(dp)
            }
            order += p
        }
        visit(root)
        return Plan(order, missing)
    }

    /** JDK major versions the repository offers (openjdk-17, openjdk-21, ...), newest first. */
    fun jdkMajors(index: Map<String, DebPackage>): List<Int> =
        index.keys.mapNotNull { Regex("^openjdk-(\\d+)$").find(it)?.groupValues?.get(1)?.toIntOrNull() }.sortedDescending()

    fun url(p: DebPackage) = BASE + p.filename
}
