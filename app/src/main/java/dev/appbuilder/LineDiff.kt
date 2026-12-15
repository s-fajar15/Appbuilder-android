package dev.appbuilder

/**
 * Line-level comparison of a working file against its last committed text, for the editor's change bar.
 * Result: 1-based line number in the NEW text -> 'A' (added), 'M' (modified) or 'D' (lines were deleted just above).
 */
object LineDiff {
    fun markers(old: String?, new: String): Map<Int, Char> {
        if (old == null) return emptyMap()
        val a = old.split('\n'); val b = new.split('\n')
        if (a == b) return emptyMap()
        var pre = 0
        while (pre < a.size && pre < b.size && a[pre] == b[pre]) pre++
        var suf = 0
        while (suf < a.size - pre && suf < b.size - pre && a[a.size - 1 - suf] == b[b.size - 1 - suf]) suf++
        val ma = a.subList(pre, a.size - suf); val mb = b.subList(pre, b.size - suf)
        val out = HashMap<Int, Char>()
        // Very large rewritten middles: no LCS, call the whole block modified.
        if (ma.size.toLong() * mb.size > 4_000_000L) {
            for (i in mb.indices) out[pre + i + 1] = if (ma.isEmpty()) 'A' else 'M'
            return out
        }
        // LCS table over the changed middle only.
        val n = ma.size; val m = mb.size
        val t = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0)
            t[i][j] = if (ma[i] == mb[j]) t[i + 1][j + 1] + 1 else maxOf(t[i + 1][j], t[i][j + 1])
        var i = 0; var j = 0
        var gapOld = 0; val gapNew = ArrayList<Int>()
        fun flush(nextNewLine: Int) {
            if (gapNew.isNotEmpty()) gapNew.forEach { out[it] = if (gapOld > 0) 'M' else 'A' }
            else if (gapOld > 0) out.putIfAbsent(nextNewLine, 'D')
            gapOld = 0; gapNew.clear()
        }
        while (i < n || j < m) {
            if (i < n && j < m && ma[i] == mb[j]) { flush(pre + j + 1); i++; j++ }
            else if (j < m && (i == n || t[i][j + 1] >= t[i + 1][j])) { gapNew += pre + j + 1; j++ }
            else { gapOld++; i++ }
        }
        flush(pre + m + 1)
        return out.filterKeys { it <= b.size }
    }
}
