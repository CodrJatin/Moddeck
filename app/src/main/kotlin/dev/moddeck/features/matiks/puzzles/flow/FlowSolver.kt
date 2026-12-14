package dev.moddeck.features.matiks.puzzles.flow

/**
 * Connects every pair of dots with a path of its colour, paths never crossing, and
 * (when [fillBoard]) every cell used.
 *
 * Each cell keeps two sets: the connection shapes still possible (a dot connects once,
 * other cells twice, or not at all if the board needn't be filled) and the colours still
 * possible. Propagation, as in the Pipes solver:
 * - a side every remaining shape opens must be open from the neighbour too, and vice versa;
 * - cells joined by a surely open side share their colour sets;
 * - cells whose colour sets can't overlap can't be joined.
 * - a cell can only be a colour that colour's dot can reach through cells that could
 *   be that colour too (so a pair cut off from each other kills the branch);
 * - surely open links can never close a loop.
 * Guesses happen only when nothing more follows.
 */
object FlowSolver {
    class Result(
        /** Colour index per cell (-1 = unused, only when the board needn't be filled). */
        val colour: IntArray,
        /** Connection mask per cell, bits N=1 E=2 S=4 W=8. */
        val links: IntArray,
        val guesses: Int,
    )

    private val DX = intArrayOf(0, 1, 0, -1)
    private val DY = intArrayOf(-1, 0, 1, 0)

    /** Returns null if the board has no answer, or none was found within [maxGuesses]. */
    fun solve(rows: Int, cols: Int, dots: IntArray, fillBoard: Boolean = true, maxGuesses: Int = 100_000): Result? {
        val size = rows * cols
        val colourCount = (dots.maxOrNull() ?: -1) + 1
        if (colourCount == 0) return null
        val all = (1 shl colourCount) - 1
        val s = State(rows, cols, dots, colourCount, maxGuesses)

        val masks = IntArray(size)
        val colours = IntArray(size)
        for (i in 0 until size) {
            var set = 0
            for (m in 0 until 16) {
                val degree = Integer.bitCount(m)
                val allowed = if (dots[i] >= 0) degree == 1 else degree == 2 || (!fillBoard && m == 0)
                if (allowed && (0 until 4).none { side -> m and (1 shl side) != 0 && s.neighbour(i, side) < 0 }) {
                    set = set or (1 shl m)
                }
            }
            masks[i] = set
            colours[i] = if (dots[i] >= 0) 1 shl dots[i] else all
        }
        if (!s.prune(masks, colours, (0 until size).toList())) return null
        val done = s.search(masks, colours) ?: return null
        val links = IntArray(size) { Integer.numberOfTrailingZeros(done.first[it]) }
        val colour = IntArray(size) { if (links[it] == 0) -1 else Integer.numberOfTrailingZeros(done.second[it]) }
        return Result(colour, links, s.guesses)
    }

    private class State(val rows: Int, val cols: Int, val dots: IntArray, val colourCount: Int, val maxGuesses: Int) {
        val size = rows * cols
        var guesses = 0

        fun neighbour(i: Int, side: Int): Int {
            val r = i / cols + DY[side]
            val c = i % cols + DX[side]
            return if (r in 0 until rows && c in 0 until cols) r * cols + c else -1
        }

        inline fun forEachBit(set: Int, action: (Int) -> Unit) {
            var d = set
            while (d != 0) {
                action(Integer.numberOfTrailingZeros(d))
                d = d and (d - 1)
            }
        }

        fun must(set: Int): Int { var a = 0xF; forEachBit(set) { a = a and it }; return a }
        fun can(set: Int): Int { var o = 0; forEachBit(set) { o = o or it }; return o }

        fun propagate(masks: IntArray, colours: IntArray, start: List<Int>): Boolean {
            val queue = ArrayDeque(start)
            val queued = BooleanArray(size).also { q -> start.forEach { q[it] = true } }
            fun touch(j: Int) { if (!queued[j]) { queue.addLast(j); queued[j] = true } }
            while (queue.isNotEmpty()) {
                val i = queue.removeFirst()
                queued[i] = false
                for (side in 0 until 4) {
                    val j = neighbour(i, side)
                    if (j < 0) continue
                    val bit = 1 shl side
                    val back = 1 shl ((side + 2) % 4)
                    // Colours that can't meet: the side must be closed.
                    if (colours[i] and colours[j] == 0) {
                        val mi = filter(masks[i]) { it and bit == 0 }
                        if (mi != masks[i]) { if (mi == 0) return false; masks[i] = mi; touch(i) }
                    }
                    val mustI = must(masks[i])
                    val canI = can(masks[i])
                    val mj = filter(masks[j]) { m ->
                        val open = m and back != 0
                        when {
                            mustI and bit != 0 -> open
                            canI and bit == 0 -> !open
                            else -> true
                        }
                    }
                    if (mj != masks[j]) { if (mj == 0) return false; masks[j] = mj; touch(j) }
                    // A surely open side joins the two cells' colours.
                    if (mustI and bit != 0) {
                        val shared = colours[i] and colours[j]
                        if (shared == 0) return false
                        if (shared != colours[i]) { colours[i] = shared; touch(i) }
                        if (shared != colours[j]) { colours[j] = shared; touch(j) }
                    }
                }
            }
            return true
        }

        /** Propagates, then prunes colours by reachability, until nothing changes. */
        fun prune(masks: IntArray, colours: IntArray, start: List<Int>): Boolean {
            var todo = start
            while (true) {
                if (!propagate(masks, colours, todo)) return false
                todo = reachPrune(masks, colours) ?: return false
                if (todo.isEmpty()) return !hasLoop(masks)
            }
        }

        /** Removes colours a cell can't get from its dots. Returns changed cells, or null on contradiction. */
        fun reachPrune(masks: IntArray, colours: IntArray): List<Int>? {
            val changed = mutableListOf<Int>()
            val seen = BooleanArray(size)
            val stack = IntArray(size)
            for (c in 0 until colourCount) {
                val bit = 1 shl c
                java.util.Arrays.fill(seen, false)
                val from = dotOf[c * 2]
                var top = 0
                stack[top++] = from
                seen[from] = true
                while (top > 0) {
                    val i = stack[--top]
                    val open = can(masks[i])
                    for (side in 0 until 4) {
                        if (open and (1 shl side) == 0) continue
                        val j = neighbour(i, side)
                        if (j < 0 || seen[j] || colours[j] and bit == 0) continue
                        if (can(masks[j]) and (1 shl ((side + 2) % 4)) == 0) continue
                        // A path never runs through the other colours' dots.
                        if (dots[j] >= 0 && dots[j] != c) continue
                        seen[j] = true
                        if (dots[j] < 0) stack[top++] = j
                    }
                }
                if (!seen[dotOf[c * 2 + 1]]) return null
                for (i in 0 until size) {
                    if (!seen[i] && colours[i] and bit != 0) {
                        colours[i] = colours[i] and bit.inv()
                        if (colours[i] == 0) {
                            // Unreachable by everything: only fine if the cell may stay empty.
                            if (masks[i] and 1 == 0) return null
                            masks[i] = 1
                        }
                        changed += i
                    }
                }
            }
            return changed
        }

        /** True if links that are surely open form a closed loop. */
        fun hasLoop(masks: IntArray): Boolean {
            val parent = IntArray(size) { it }
            fun root(i: Int): Int { var r = i; while (parent[r] != r) r = parent[r]; var k = i; while (parent[k] != r) { val n = parent[k]; parent[k] = r; k = n }; return r }
            for (i in 0 until size) {
                val sure = must(masks[i])
                for (side in 1..2) {           // east and south, so each link is seen once
                    if (sure and (1 shl side) == 0) continue
                    val a = root(i)
                    val b = root(neighbour(i, side))
                    if (a == b) return true
                    parent[a] = b
                }
            }
            return false
        }

        /** The two dots of each colour: colour c's at [2c] and [2c + 1]. */
        val dotOf = IntArray(colourCount * 2).also { out ->
            val count = IntArray(colourCount)
            for (i in dots.indices) if (dots[i] >= 0) out[dots[i] * 2 + count[dots[i]]++] = i
        }

        inline fun filter(set: Int, keep: (Int) -> Boolean): Int {
            var out = 0
            forEachBit(set) { m -> if (keep(m)) out = out or (1 shl m) }
            return out
        }

        /** Each pair's dots must still be able to reach each other through cells that may be their colour. */
        fun pairsReachable(masks: IntArray, colours: IntArray): Boolean {
            for (c in 0 until colourCount) {
                val ends = dots.indices.filter { dots[it] == c }
                val seen = BooleanArray(size)
                val stack = ArrayDeque(listOf(ends[0]))
                seen[ends[0]] = true
                while (stack.isNotEmpty()) {
                    val i = stack.removeLast()
                    val open = can(masks[i])
                    for (side in 0 until 4) {
                        if (open and (1 shl side) == 0) continue
                        val j = neighbour(i, side)
                        if (j < 0 || seen[j] || colours[j] and (1 shl c) == 0) continue
                        if (can(masks[j]) and (1 shl ((side + 2) % 4)) == 0) continue
                        seen[j] = true
                        stack.addLast(j)
                    }
                }
                if (!seen[ends[1]]) return false
            }
            return true
        }

        fun search(masks: IntArray, colours: IntArray): Pair<IntArray, IntArray>? {
            if (!pairsReachable(masks, colours)) return null
            // Prefer extending a path: undecided cells that some link already reaches,
            // with the fewest shapes left, then the fewest colours.
            var pick = -1
            var best = Int.MAX_VALUE
            for (i in 0 until size) {
                val n = Integer.bitCount(masks[i])
                if (n < 2) continue
                val attached = must(masks[i]) != 0
                val score = (if (attached) 0 else 1_000) + n * 20 + Integer.bitCount(colours[i])
                if (score < best) { pick = i; best = score }
            }
            if (pick < 0) return if (valid(masks, colours)) masks to colours else null
            forEachBit(masks[pick]) { m ->
                if (++guesses > maxGuesses) return null
                val tm = masks.copyOf().also { it[pick] = 1 shl m }
                val tc = colours.copyOf()
                if (prune(tm, tc, listOf(pick))) search(tm, tc)?.let { return it }
            }
            return null
        }

        /** Every path runs from a dot to the other dot of its colour, with no stray loops. */
        fun valid(masks: IntArray, colours: IntArray): Boolean {
            val links = IntArray(size) { Integer.numberOfTrailingZeros(masks[it]) }
            val visited = BooleanArray(size)
            for (c in 0 until colourCount) {
                val ends = dots.indices.filter { dots[it] == c }
                var prev = -1
                var cur = ends[0]
                visited[cur] = true
                while (true) {
                    val next = (0 until 4).map { side -> if (links[cur] and (1 shl side) != 0) neighbour(cur, side) else -1 }
                        .firstOrNull { it >= 0 && it != prev } ?: break
                    if (visited[next]) return false
                    visited[next] = true
                    if (colours[next] != 1 shl c) return false
                    prev = cur
                    cur = next
                    if (dots[cur] >= 0) break
                }
                if (cur != ends[1]) return false
            }
            return (0 until size).all { visited[it] || links[it] == 0 }
        }
    }
}
