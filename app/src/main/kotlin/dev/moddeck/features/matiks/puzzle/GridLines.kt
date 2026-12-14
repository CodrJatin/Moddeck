package dev.moddeck.features.matiks.puzzle

import kotlin.math.abs
import kotlin.math.roundToInt

/** Helpers for finding a board's grid lines in a screenshot. */
object GridLines {
    /** Centres of each group of neighbouring positions in [range] that pass [hit]. */
    fun runs(range: IntRange, hit: (Int) -> Boolean): List<Int> {
        val out = mutableListOf<Int>()
        var start = -1
        for (v in range.first..range.last + 1) {
            val h = v <= range.last && hit(v)
            if (h && start < 0) start = v
            if (!h && start >= 0) { out += (start + v - 1) / 2; start = -1 }
        }
        return out
    }

    /**
     * The first run of evenly spaced lines whose cell count passes [cells]. Faint lines may
     * be missed, so a gap of about k cells (k ≤ 3) gets k - 1 lines filled in.
     */
    fun evenlySpaced(lines: List<Int>, minGap: Int = 30, cells: (Int) -> Boolean): List<Int>? {
        for (start in lines.indices) {
            for (second in start + 1 until lines.size) {
                val gap = (lines[second] - lines[start]).toFloat()
                if (gap < minGap) continue
                for (k in 1..3) {
                    val out = withGaps(lines.subList(start, lines.size), gap / k)
                    if (cells(out.size - 1)) return out
                }
            }
        }
        return null
    }

    /** Lines from the first one on, [gap] apart, filling in missing ones, until the spacing breaks. */
    fun withGaps(lines: List<Int>, gap: Float): List<Int> {
        if (lines.isEmpty()) return lines
        val out = mutableListOf(lines[0])
        for (line in lines.drop(1)) {
            val d = line - out.last()
            val k = (d / gap).roundToInt()
            if (k == 0) continue
            if (abs(d - k * gap) > gap * 0.15f || k > 3) break
            val from = out.last()
            for (j in 1 until k) out += from + d * j / k
            out += line
        }
        return out
    }
}
