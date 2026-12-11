package dev.toolkit.features.matiks.puzzles.zip

/**
 * Finds the one path that visits every cell once, moving up/down/left/right without
 * crossing walls, starting on 1 and passing the numbers in order to the last one.
 *
 * Depth-first from 1, with checks that cut dead branches early:
 * - a numbered cell can only be entered when it's the next number;
 * - every unvisited cell must still be reachable from the path's head;
 * - an unvisited cell with fewer than two ways in or out is a dead end, and only the last
 *   number may be one (it's where the path stops);
 * - moves with the fewest onward options are tried first.
 */
object ZipSolver {
    class Result(val path: IntArray, val steps: Int)

    fun solve(n: Int, numbers: IntArray, right: BooleanArray, down: BooleanArray, maxSteps: Int = 2_000_000): Result? {
        val size = n * n
        val last = numbers.maxOrNull() ?: return null
        val start = numbers.indexOf(1)
        val end = numbers.indexOf(last)
        if (start < 0 || end < 0) return null
        val nbrs = Array(size) { i ->
            val r = i / n; val c = i % n
            buildList {
                if (r > 0 && !down[i - n]) add(i - n)
                if (c < n - 1 && !right[i]) add(i + 1)
                if (r < n - 1 && !down[i]) add(i + n)
                if (c > 0 && !right[i - 1]) add(i - 1)
            }.toIntArray()
        }
        val visited = BooleanArray(size)
        val path = IntArray(size)
        var steps = 0
        val seen = BooleanArray(size)
        val stack = IntArray(size)

        fun free(i: Int) = nbrs[i].count { !visited[it] }

        /** Unvisited cells all reachable from [head], and no dead end but the last number. */
        fun healthy(head: Int, left: Int): Boolean {
            java.util.Arrays.fill(seen, false)
            var top = 0; var count = 0
            stack[top++] = head; seen[head] = true
            while (top > 0) {
                val i = stack[--top]
                for (j in nbrs[i]) if (!visited[j] && !seen[j]) { seen[j] = true; count++; stack[top++] = j }
            }
            if (count != left) return false
            for (i in 0 until size) {
                if (visited[i] || i == end) continue
                // Ways in or out: unvisited neighbours, plus the head itself.
                val ways = nbrs[i].count { !visited[it] || it == head }
                if (ways < 2) return false
            }
            return true
        }

        fun extend(head: Int, depth: Int, next: Int): Boolean {
            if (depth == size) return head == end
            if (++steps > maxSteps) return false
            val options = nbrs[head].filter { j ->
                !visited[j] && (numbers[j] == 0 || numbers[j] == next) && (j != end || depth == size - 1)
            }.sortedBy { free(it) }
            for (j in options) {
                visited[j] = true
                path[depth] = j
                if (healthy(j, size - depth - 1) && extend(j, depth + 1, if (numbers[j] == next) next + 1 else next)) return true
                visited[j] = false
            }
            return false
        }

        visited[start] = true
        path[0] = start
        return if (extend(start, 1, 2)) Result(path, steps) else null
    }
}
