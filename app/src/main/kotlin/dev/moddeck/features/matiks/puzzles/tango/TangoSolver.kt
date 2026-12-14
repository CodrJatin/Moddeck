package dev.moddeck.features.matiks.puzzles.tango

/**
 * Solves Tango by deduction, not by guessing.
 *
 * Rules: every cell is one of two colours; no three of a colour in a row or column; each
 * row and column holds equal numbers of both; `=` joins cells that match and `×` cells
 * that differ.
 *
 * Core step, per line: list every legal way the line can still be filled (no triples,
 * balanced, matching its `=`/`×` markers and the cells already known), then fill each cell
 * that is the same in all of them. That one step covers pairs, gaps, full counts and
 * "this colour here would force three in a row further along". Filling a cell re-checks
 * the line crossing it, so deductions chain. If that stalls, it tests each colour of a
 * cell and keeps the one that doesn't lead to a contradiction. Guessing is the last resort.
 */
object TangoSolver {
    const val EMPTY = 0
    const val A = 1 // pink
    const val B = 2 // green

    /** A `=` (same) or `×` (different) marker between two neighbouring cells. */
    data class Link(val a: Int, val b: Int, val same: Boolean)

    /** One row or column: its cells, and its markers as pairs of positions in the line. */
    private class Line(val cells: IntArray, val links: List<Triple<Int, Int, Boolean>>)

    /** Legal fillings of a line of [length]: bit set = [A]. Balanced and without triples. */
    private val patternCache = HashMap<Int, IntArray>()

    private fun patterns(length: Int): IntArray = patternCache.getOrPut(length) {
        (0 until (1 shl length)).filter { p ->
            Integer.bitCount(p) == length / 2 &&
                (0 until length - 2).none { i ->
                    val bits = (p ushr i) and 0b111
                    bits == 0b111 || bits == 0
                }
        }.toIntArray()
    }

    class Result(val cells: IntArray, val guesses: Int)

    fun solve(rows: Int, cols: Int, given: IntArray, links: List<Link>): Result? {
        if (rows % 2 != 0 || cols % 2 != 0 || given.size != rows * cols) return null
        val lines = buildLines(rows, cols, links) ?: return null
        // For each cell, the two lines (row, column) it belongs to.
        val linesOf = Array(rows * cols) { i -> intArrayOf(i / cols, rows + i % cols) }
        val solver = Search(lines, linesOf)
        val grid = given.copyOf()
        val solved = solver.solve(grid) ?: return null
        return Result(solved, solver.guesses)
    }

    private fun buildLines(rows: Int, cols: Int, links: List<Link>): List<Line>? {
        val rowLinks = List(rows) { mutableListOf<Triple<Int, Int, Boolean>>() }
        val colLinks = List(cols) { mutableListOf<Triple<Int, Int, Boolean>>() }
        for (link in links) {
            val (ra, ca) = link.a / cols to link.a % cols
            val (rb, cb) = link.b / cols to link.b % cols
            when {
                ra == rb -> rowLinks[ra] += Triple(ca, cb, link.same)
                ca == cb -> colLinks[ca] += Triple(ra, rb, link.same)
                else -> return null // markers only sit between neighbours
            }
        }
        return List(rows) { r -> Line(IntArray(cols) { r * cols + it }, rowLinks[r]) } +
            List(cols) { c -> Line(IntArray(rows) { it * cols + c }, colLinks[c]) }
    }

    private class Search(val lines: List<Line>, val linesOf: Array<IntArray>) {
        var guesses = 0

        fun solve(grid: IntArray): IntArray? {
            if (!propagate(grid, lines.indices)) return null
            if (grid.none { it == EMPTY }) return grid
            if (!lookahead(grid)) return null
            if (grid.none { it == EMPTY }) return grid
            // Last resort (well-formed puzzles don't get here): pick a cell, try both colours.
            val i = grid.indexOfFirst { it == EMPTY }
            for (v in intArrayOf(A, B)) {
                guesses++
                val copy = grid.copyOf().also { it[i] = v }
                solve(copy)?.let { return it }
            }
            return null
        }

        /** Applies the per-line rule until nothing changes. False on contradiction. */
        fun propagate(grid: IntArray, start: Iterable<Int>): Boolean {
            val queue = ArrayDeque<Int>()
            val queued = BooleanArray(lines.size)
            for (l in start) { queue.addLast(l); queued[l] = true }
            while (queue.isNotEmpty()) {
                val l = queue.removeFirst()
                queued[l] = false
                val line = lines[l]
                var known = 0
                var value = 0
                line.cells.forEachIndexed { pos, cell ->
                    if (grid[cell] != EMPTY) {
                        known = known or (1 shl pos)
                        if (grid[cell] == A) value = value or (1 shl pos)
                    }
                }
                var all = -1   // bits that are A in every legal filling
                var any = 0    // bits that are A in at least one
                var count = 0
                for (p in patterns(line.cells.size)) {
                    if (p and known != value) continue
                    if (line.links.any { (x, y, same) -> (((p ushr x) xor (p ushr y)) and 1 == 0) != same }) continue
                    all = all and p
                    any = any or p
                    count++
                }
                if (count == 0) return false
                line.cells.forEachIndexed { pos, cell ->
                    if (grid[cell] != EMPTY) return@forEachIndexed
                    val bit = 1 shl pos
                    val v = when {
                        all and bit != 0 -> A
                        any and bit == 0 -> B
                        else -> return@forEachIndexed
                    }
                    grid[cell] = v
                    for (other in linesOf[cell]) if (!queued[other]) { queue.addLast(other); queued[other] = true }
                }
            }
            return true
        }

        /** For each open cell, a colour that leads to a contradiction means it's the other. */
        fun lookahead(grid: IntArray): Boolean {
            var progress = true
            while (progress) {
                progress = false
                for (i in grid.indices) {
                    if (grid[i] != EMPTY) continue
                    for (v in intArrayOf(A, B)) {
                        val trial = grid.copyOf().also { it[i] = v }
                        if (!propagate(trial, linesOf[i].asIterable())) {
                            grid[i] = if (v == A) B else A
                            if (!propagate(grid, linesOf[i].asIterable())) return false
                            progress = true
                            break
                        }
                    }
                }
            }
            return true
        }
    }
}
