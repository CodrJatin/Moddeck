package dev.moddeck.features.matiks.puzzles.pipes

/** The first Pipes solver (row-by-row backtracking), kept to benchmark and cross-check the current one. */
object BacktrackingPipesSolver {
    /** Target masks row by row, or null if there's no solution within [maxSteps]. */
    fun solve(rows: Int, cols: Int, tiles: IntArray, maxSteps: Int = 5_000_000): IntArray? {
        require(tiles.size == rows * cols)
        val options = Array(rows * cols) { i ->
            val row = i / cols
            val col = i % cols
            Pipes.rotations(tiles[i]).filter { m ->
                !(row == 0 && m and Pipes.N != 0) &&
                    !(row == rows - 1 && m and Pipes.S != 0) &&
                    !(col == 0 && m and Pipes.W != 0) &&
                    !(col == cols - 1 && m and Pipes.E != 0)
            }
        }
        if (options.any { it.isEmpty() }) return null

        val out = IntArray(rows * cols)
        var steps = 0

        fun fits(i: Int, m: Int): Boolean {
            if (i >= cols) {
                val up = out[i - cols]
                if ((m and Pipes.N != 0) != (up and Pipes.S != 0)) return false
            }
            if (i % cols > 0) {
                val left = out[i - 1]
                if ((m and Pipes.W != 0) != (left and Pipes.E != 0)) return false
            }
            return true
        }

        fun place(i: Int): Boolean {
            if (++steps > maxSteps) return false
            if (i == rows * cols) return isConnected(rows, cols, out)
            for (m in options[i]) {
                if (fits(i, m)) {
                    out[i] = m
                    if (place(i + 1)) return true
                }
            }
            return false
        }

        return if (place(0)) out else null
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
