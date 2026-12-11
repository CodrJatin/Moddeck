package dev.toolkit.features.matiks.puzzles.patches

/**
 * Splits the board into rectangles, one per clue, covering every cell once. Each
 * rectangle holds its own clue and no other, has the clue's area (if given) and shape
 * (taller than wide, wider than tall, square, or any).
 *
 * Every rectangle each clue could have is listed first; then they're picked so cells are
 * covered exactly once, always settling the cell with the fewest rectangles left that can
 * cover it (a cell only one rectangle can reach settles that clue straight away).
 */
object PatchesSolver {
    class Patch(val clue: Int, val top: Int, val left: Int, val height: Int, val width: Int)

    fun solve(n: Int, clues: List<PatchClue>): List<Patch>? {
        val clueAt = IntArray(n * n) { -1 }.also { a -> clues.forEachIndexed { k, c -> a[c.cell] = k } }
        val options = clues.mapIndexed { k, clue -> candidates(n, k, clue, clueAt) }
        if (options.any { it.isEmpty() }) return null
        // For each cell, the (clue, option) pairs covering it.
        val covering = Array(n * n) { mutableListOf<Pair<Int, Int>>() }
        options.forEachIndexed { k, list ->
            list.forEachIndexed { o, p -> for (r in p.top until p.top + p.height) for (c in p.left until p.left + p.width) covering[r * n + c] += k to o }
        }
        val covered = BooleanArray(n * n)
        val done = BooleanArray(clues.size)
        val chosen = arrayOfNulls<Patch>(clues.size)

        fun fits(p: Patch): Boolean {
            for (r in p.top until p.top + p.height) for (c in p.left until p.left + p.width) if (covered[r * n + c]) return false
            return true
        }

        fun mark(p: Patch, value: Boolean) {
            for (r in p.top until p.top + p.height) for (c in p.left until p.left + p.width) covered[r * n + c] = value
        }

        fun search(): Boolean {
            var best = -1
            var bestCount = Int.MAX_VALUE
            for (cell in 0 until n * n) {
                if (covered[cell]) continue
                val count = covering[cell].count { (k, o) -> !done[k] && fits(options[k][o]) }
                if (count == 0) return false
                if (count < bestCount) { best = cell; bestCount = count }
            }
            if (best < 0) return done.all { it }
            for ((k, o) in covering[best]) {
                val p = options[k][o]
                if (done[k] || !fits(p)) continue
                done[k] = true; chosen[k] = p; mark(p, true)
                if (search()) return true
                done[k] = false; chosen[k] = null; mark(p, false)
            }
            return false
        }
        return if (search()) chosen.map { it!! } else null
    }

    /** Rectangles holding clue [k] and no other clue, of the right size and shape. */
    private fun candidates(n: Int, k: Int, clue: PatchClue, clueAt: IntArray): List<Patch> {
        val out = mutableListOf<Patch>()
        val r0 = clue.cell / n; val c0 = clue.cell % n
        for (h in 1..n) for (w in 1..n) {
            if (clue.size != null && h * w != clue.size) continue
            val shapeOk = when (clue.shape) {
                PatchShape.TALL -> h > w
                PatchShape.WIDE -> w > h
                PatchShape.SQUARE -> w == h
                PatchShape.ANY -> true
            }
            if (!shapeOk) continue
            for (top in maxOf(0, r0 - h + 1)..minOf(r0, n - h)) for (left in maxOf(0, c0 - w + 1)..minOf(c0, n - w)) {
                var ok = true
                loop@ for (r in top until top + h) for (c in left until left + w) {
                    val other = clueAt[r * n + c]
                    if (other >= 0 && other != k) { ok = false; break@loop }
                }
                if (ok) out += Patch(k, top, left, h, w)
            }
        }
        return out
    }
}
