package dev.moddeck.features.matiks.puzzles.queens

/**
 * Places n queens on an n×n board: one per row, column and region, and no two touching,
 * not even diagonally.
 *
 * Deductions, repeated until nothing changes:
 * - a row, column or region with one free cell left gets its queen there;
 * - a queen rules out its row, column, region and the 8 cells around it;
 * - if k regions only have free cells within k rows, those rows are theirs, so every
 *   other region's cells in those rows are ruled out (same for columns, and with rows
 *   and regions swapped);
 * - a cell is ruled out if a queen there would leave some row, column or region with
 *   no free cell.
 * Only when all of that gets stuck does it guess, on the unit with the fewest options.
 */
object QueensSolver {
    class Result(val queens: IntArray, val guesses: Int)

    fun solve(n: Int, regions: IntArray): Result? {
        if (regions.size != n * n || regions.any { it !in 0 until n }) return null
        val s = Solver(n, regions)
        val free = BooleanArray(n * n) { true }
        val queens = BooleanArray(n * n)
        val done = s.search(free, queens) ?: return null
        return Result(IntArray(n) { r -> (0 until n).first { c -> done[r * n + c] } }, s.guesses)
    }

    private class Solver(val n: Int, val regions: IntArray) {
        var guesses = 0

        /** Cells of each row, column and region: units[0 until n] rows, then columns, then regions. */
        val units: List<IntArray> =
            List(n) { r -> IntArray(n) { c -> r * n + c } } +
                List(n) { c -> IntArray(n) { r -> r * n + c } } +
                List(n) { g -> regions.indices.filter { regions[it] == g }.toIntArray() }

        fun place(cell: Int, free: BooleanArray, queens: BooleanArray) {
            queens[cell] = true
            val r = cell / n; val c = cell % n
            for (i in 0 until n * n) {
                val ri = i / n; val ci = i % n
                if (ri == r || ci == c || regions[i] == regions[cell] || (kotlin.math.abs(ri - r) <= 1 && kotlin.math.abs(ci - c) <= 1)) free[i] = false
            }
        }

        /** Returns false on contradiction. */
        fun deduce(free: BooleanArray, queens: BooleanArray): Boolean {
            var changed = true
            while (changed) {
                changed = false
                // Singles, and units left empty.
                for (unit in units) {
                    if (unit.any { queens[it] }) continue
                    val options = unit.filter { free[it] }
                    if (options.isEmpty()) return false
                    if (options.size == 1) { place(options[0], free, queens); changed = true }
                }
                if (changed) continue
                if (pigeonhole(free, queens)) { changed = true; continue }
                // One-step lookahead.
                for (cell in 0 until n * n) {
                    if (!free[cell]) continue
                    val f = free.copyOf(); val q = queens.copyOf()
                    place(cell, f, q)
                    if (units.any { u -> u.none { q[it] } && u.none { f[it] } }) { free[cell] = false; changed = true }
                }
            }
            return true
        }

        /**
         * For each kind pair (regions vs rows, regions vs columns, rows vs regions, columns vs regions):
         * if a set of k open units of one kind fits inside k units of the other, those belong to it.
         */
        fun pigeonhole(free: BooleanArray, queens: BooleanArray): Boolean {
            var changed = false
            val kinds = listOf(2 to 0, 2 to 1, 0 to 2, 1 to 2)
            for ((a, b) in kinds) {
                // Unit index of kind b holding cell i.
                fun bOf(i: Int) = when (b) { 0 -> i / n; 1 -> i % n; else -> regions[i] }
                val open = (0 until n).filter { k -> units[a * n + k].none { queens[it] } }
                // Bitmask of kind-b units each open kind-a unit can still use.
                val spans = open.map { k -> units[a * n + k].filter { free[it] }.fold(0) { m, i -> m or (1 shl bOf(i)) } }
                if (open.size > 14) continue
                for (subset in 1 until (1 shl open.size)) {
                    val k = Integer.bitCount(subset)
                    if (k == open.size) continue
                    var span = 0
                    for (j in open.indices) if (subset and (1 shl j) != 0) span = span or spans[j]
                    if (Integer.bitCount(span) != k) continue
                    // Those kind-b units are taken by this subset: clear them for everyone else.
                    for (j in open.indices) {
                        if (subset and (1 shl j) != 0) continue
                        for (i in units[a * n + open[j]]) if (free[i] && span and (1 shl bOf(i)) != 0) { free[i] = false; changed = true }
                    }
                }
            }
            return changed
        }

        fun search(free: BooleanArray, queens: BooleanArray): BooleanArray? {
            if (!deduce(free, queens)) return null
            if (queens.count { it } == n) return queens
            // The open unit with the fewest free cells.
            val unit = units.filter { u -> u.none { queens[it] } }.minByOrNull { u -> u.count { free[it] } } ?: return null
            for (cell in unit) {
                if (!free[cell]) continue
                guesses++
                val f = free.copyOf(); val q = queens.copyOf()
                place(cell, f, q)
                search(f, q)?.let { return it }
            }
            return null
        }
    }
}
