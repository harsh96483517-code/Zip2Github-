package com.githubhub.pro.domain

data class DiffLine(val kind: Char, val text: String) // '+', '-', ' '

object Diff {
    /** Line-based LCS diff. Files above maxLines are compared by a simple prefix/suffix trim. */
    fun lines(before: String, after: String, maxLines: Int = 3000): List<DiffLine> {
        val a = before.split("\n"); val b = after.split("\n")
        var s = 0
        while (s < a.size && s < b.size && a[s] == b[s]) s++
        var ea = a.size; var eb = b.size
        while (ea > s && eb > s && a[ea - 1] == b[eb - 1]) { ea--; eb-- }
        val ma = a.subList(s, ea); val mb = b.subList(s, eb)
        val out = ArrayList<DiffLine>()
        for (i in maxOf(0, s - 3) until s) out.add(DiffLine(' ', a[i]))
        if (ma.size > maxLines || mb.size > maxLines) {
            ma.forEach { out.add(DiffLine('-', it)) }; mb.forEach { out.add(DiffLine('+', it)) }
        } else {
            val dp = Array(ma.size + 1) { IntArray(mb.size + 1) }
            for (i in ma.indices.reversed()) for (j in mb.indices.reversed())
                dp[i][j] = if (ma[i] == mb[j]) dp[i + 1][j + 1] + 1 else maxOf(dp[i + 1][j], dp[i][j + 1])
            var i = 0; var j = 0
            while (i < ma.size && j < mb.size) {
                when {
                    ma[i] == mb[j] -> { out.add(DiffLine(' ', ma[i])); i++; j++ }
                    dp[i + 1][j] >= dp[i][j + 1] -> { out.add(DiffLine('-', ma[i])); i++ }
                    else -> { out.add(DiffLine('+', mb[j])); j++ }
                }
            }
            while (i < ma.size) out.add(DiffLine('-', ma[i++]))
            while (j < mb.size) out.add(DiffLine('+', mb[j++]))
        }
        for (i in ea until minOf(a.size, ea + 3)) out.add(DiffLine(' ', a[i]))
        return out
    }
}
