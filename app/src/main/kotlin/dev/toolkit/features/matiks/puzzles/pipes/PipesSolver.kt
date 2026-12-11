package dev.toolkit.features.matiks.puzzles.pipes

/**
 * Finds an orientation for every tile so that all pipes join up, nothing points off the
 * board, and every pipe tile is connected. Empty tiles (mask 0) stay empty.
 *
 * Works by constraint propagation. Each tile keeps the set of orientations still possible.
 * When every remaining orientation agrees that a side is open (or closed), the neighbour
 * across that side must agree too, which narrows its set, and so on. Starting from the
 * board edges this settles most tiles outright: a straight on an edge, a bend in a corner,
 * a T on an edge each have one legal state, and anything next to a cross must point into it.
 *
 * A board also fails early if the pipes that could still connect no longer reach every
 * tile. Only when nothing more follows does it guess, on the tile with the fewest options,
 * and propagate again.
 */
object PipesSolver {
    class Stats(var guesses: Int = 0)

    /** Target masks row by row, or null if there is no solution. */
    fun solve(rows: Int, cols: Int, tiles: IntArray, stats: Stats = Stats()): IntArray? {
        require(tiles.size == rows * cols)
        val board = Board(rows, cols)
        // Domain of a tile: a 16-bit set of the masks it may take.
        val domains = IntArray(rows * cols) { i ->
            var set = 0
            for (m in Pipes.rotations(tiles[i])) if (board.fitsEdges(i, m)) set = set or (1 shl m)
            set
        }
        if (domains.any { it == 0 }) return null
        if (!board.propagate(domains, (0 until rows * cols).toList()) || !board.allReachable(domains)) return null
        val solved = board.search(domains, stats) ?: return null
        return IntArray(solved.size) { Integer.numberOfTrailingZeros(solved[it]) }
    }

    private class Board(val rows: Int, val cols: Int) {
        val size = rows * cols

        fun neighbour(i: Int, side: Int): Int {
            val r = i / cols + Pipes.DY[side]
            val c = i % cols + Pipes.DX[side]
            return if (r in 0 until rows && c in 0 until cols) r * cols + c else -1
        }

        fun fitsEdges(i: Int, m: Int): Boolean =
            (0 until 4).none { side -> m and (1 shl side) != 0 && neighbour(i, side) < 0 }

        /** Bits that are open in every mask of [domain] / in at least one. */
        fun mustOpen(domain: Int): Int {
            var all = 0xF
            forEachMask(domain) { all = all and it }
            return all
        }

        fun canOpen(domain: Int): Int {
            var any = 0
            forEachMask(domain) { any = any or it }
            return any
        }

        inline fun forEachMask(domain: Int, action: (Int) -> Unit) {
            var d = domain
            while (d != 0) {
                val m = Integer.numberOfTrailingZeros(d)
                action(m)
                d = d and (d - 1)
            }
        }

        /** Narrows neighbours until nothing changes. False if some tile runs out of options. */
        fun propagate(domains: IntArray, start: List<Int>): Boolean {
            val queue = ArrayDeque(start)
            val queued = BooleanArray(size).also { q -> start.forEach { q[it] = true } }
            while (queue.isNotEmpty()) {
                val i = queue.removeFirst()
                queued[i] = false
                val must = mustOpen(domains[i])
                val can = canOpen(domains[i])
                for (side in 0 until 4) {
                    val j = neighbour(i, side)
                    if (j < 0) continue
                    val bit = 1 shl side
                    val back = 1 shl Pipes.opposite(side)
                    var keep = 0
                    forEachMask(domains[j]) { m ->
                        val open = m and back != 0
                        val ok = when {
                            must and bit != 0 -> open      // i surely opens here: j must too
                            can and bit == 0 -> !open      // i surely doesn't: neither may j
                            else -> true
                        }
                        if (ok) keep = keep or (1 shl m)
                    }
                    if (keep != domains[j]) {
                        if (keep == 0) return false
                        domains[j] = keep
                        if (!queued[j]) { queue.addLast(j); queued[j] = true }
                    }
                }
            }
            return true
        }

        /** Every pipe tile must still be reachable through sides that could be open. */
        fun allReachable(domains: IntArray): Boolean {
            val pipes = (0 until size).filter { domains[it] != 1 } // 1 = only mask 0, an empty tile
            if (pipes.isEmpty()) return false
            val seen = BooleanArray(size)
            val stack = ArrayDeque(listOf(pipes.first()))
            seen[pipes.first()] = true
            var count = 1
            while (stack.isNotEmpty()) {
                val i = stack.removeLast()
                val can = canOpen(domains[i])
                for (side in 0 until 4) {
                    if (can and (1 shl side) == 0) continue
                    val j = neighbour(i, side)
                    if (j < 0 || seen[j] || canOpen(domains[j]) and (1 shl Pipes.opposite(side)) == 0) continue
                    seen[j] = true
                    count++
                    stack.addLast(j)
                }
            }
            return count == pipes.size
        }

        fun search(domains: IntArray, stats: Stats): IntArray? {
            // The undecided tile with the fewest options left.
            var pick = -1
            var fewest = Int.MAX_VALUE
            for (i in 0 until size) {
                val n = Integer.bitCount(domains[i])
                if (n in 2 until fewest) { pick = i; fewest = n }
            }
            if (pick < 0) {
                val masks = IntArray(size) { Integer.numberOfTrailingZeros(domains[it]) }
                return if (isConnected(rows, cols, masks)) domains else null
            }
            var result: IntArray? = null
            forEachMask(domains[pick]) { m ->
                if (result != null) return@forEachMask
                stats.guesses++
                val trial = domains.copyOf().also { it[pick] = 1 shl m }
                if (propagate(trial, listOf(pick)) && allReachable(trial)) result = search(trial, stats)
            }
            return result
        }
    }

    /** True if every non-empty tile is reachable from every other through matching pipes. */
    fun isConnected(rows: Int, cols: Int, masks: IntArray): Boolean {
        val start = masks.indexOfFirst { it != 0 }
        if (start < 0) return false
        val seen = BooleanArray(rows * cols)
        val stack = ArrayDeque(listOf(start))
        seen[start] = true
        var count = 1
        while (stack.isNotEmpty()) {
            val i = stack.removeLast()
            for (side in 0 until 4) {
                if (masks[i] and (1 shl side) == 0) continue
                val r = i / cols + Pipes.DY[side]
                val c = i % cols + Pipes.DX[side]
                if (r !in 0 until rows || c !in 0 until cols) continue
                val j = r * cols + c
                if (masks[j] and (1 shl Pipes.opposite(side)) == 0 || seen[j]) continue
                seen[j] = true
                count++
                stack.addLast(j)
            }
        }
        return count == masks.count { it != 0 }
    }
}
