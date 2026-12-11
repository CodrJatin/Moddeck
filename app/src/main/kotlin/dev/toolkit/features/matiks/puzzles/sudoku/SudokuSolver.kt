package dev.toolkit.features.matiks.puzzles.sudoku

/**
 * Solves an n×n Sudoku with boxRows×boxCols boxes (9×9 with 3×3, 6×6 with 2×3, ...).
 *
 * Each cell keeps a bitmask of digits still possible. Two rules run until nothing changes:
 * - a cell with one possible digit gets it, and it's removed from the cell's row, column and box;
 * - a digit with only one possible cell in a row, column or box goes there.
 * If that gets stuck, it guesses on the cell with the fewest options and carries on.
 */
object SudokuSolver {
    class Result(val digits: IntArray, val guesses: Int)

    fun solve(n: Int, boxRows: Int, boxCols: Int, givens: IntArray): Result? {
        if (givens.size != n * n || n != boxRows * boxCols) return null
        val units = buildList {
            for (r in 0 until n) add(IntArray(n) { c -> r * n + c })
            for (c in 0 until n) add(IntArray(n) { r -> r * n + c })
            for (br in 0 until n / boxRows) for (bc in 0 until n / boxCols)
                add(IntArray(n) { k -> (br * boxRows + k / boxCols) * n + bc * boxCols + k % boxCols })
        }
        val peers = Array(n * n) { i -> units.filter { i in it }.flatMap { it.toList() }.filter { it != i }.distinct().toIntArray() }
        val all = (1 shl n) - 1
        val cand = IntArray(n * n) { all }
        var guesses = 0

        fun assign(c: IntArray, i: Int, d: Int): Boolean {
            val bit = 1 shl (d - 1)
            if (c[i] and bit == 0) return false
            c[i] = bit
            for (p in peers[i]) {
                if (c[p] and bit == 0) continue
                c[p] = c[p] and bit.inv()
                if (c[p] == 0) return false
                if (Integer.bitCount(c[p]) == 1 && !assign(c, p, Integer.numberOfTrailingZeros(c[p]) + 1)) return false
            }
            return true
        }

        fun hiddenSingles(c: IntArray): Boolean? {
            var changed = false
            for (unit in units) for (d in 1..n) {
                val bit = 1 shl (d - 1)
                var spot = -1; var count = 0
                for (i in unit) if (c[i] and bit != 0) { count++; spot = i }
                if (count == 0) return null
                if (count == 1 && c[spot] != bit) { if (!assign(c, spot, d)) return null; changed = true }
            }
            return changed
        }

        fun search(c: IntArray): IntArray? {
            while (true) { val ch = hiddenSingles(c) ?: return null; if (!ch) break }
            var pick = -1; var fewest = Int.MAX_VALUE
            for (i in 0 until n * n) { val k = Integer.bitCount(c[i]); if (k in 2 until fewest) { pick = i; fewest = k } }
            if (pick < 0) return c
            var m = c[pick]
            while (m != 0) {
                val d = Integer.numberOfTrailingZeros(m) + 1
                m = m and (m - 1)
                guesses++
                val copy = c.copyOf()
                if (assign(copy, pick, d)) search(copy)?.let { return it }
            }
            return null
        }

        for (i in givens.indices) if (givens[i] != 0 && !assign(cand, i, givens[i])) return null
        val done = search(cand) ?: return null
        return Result(IntArray(n * n) { Integer.numberOfTrailingZeros(done[it]) + 1 }, guesses)
    }
}
