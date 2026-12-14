package dev.moddeck.features.matiks.puzzles.queens

import dev.moddeck.features.matiks.puzzle.PixelImage
import kotlin.math.abs
import kotlin.math.roundToInt

/** A read Queens board: n×n cells, each in one of n coloured regions. */
class QueensBoard(
    val n: Int,
    /** Region index per cell, row by row. */
    val regions: IntArray,
    val left: Float,
    val top: Float,
    val cell: Float,
)

/**
 * Finds a Queens board: a square of coloured cells inside a black frame, with thin grey
 * lines between cells and thick black lines between regions.
 */
object QueensReader {
    fun read(image: PixelImage, top: Int = 0, bottom: Int = image.height): QueensBoard? {
        // The board: the longest run of rows, then columns, that are mostly not background.
        val ys = longestRun(top until bottom) { y -> (0 until image.width step 4).count { x -> !isBackground(image.pixel(x, y)) } * 4 > image.width / 2 }
            ?: return null
        val xs = longestRun(0 until image.width) { x -> ys.step(4).count { y -> !isBackground(image.pixel(x, y)) } * 4 > ys.count() / 2 }
            ?: return null

        // Cell pitch from the grid lines (grey or black), whichever way they run.
        val inner = (xs.first + 12)..(xs.last - 12)
        val lineXs = runs(inner) { x -> ys.step(3).count { y -> isLine(image.pixel(x, y)) } * 3 > ys.count() / 2 }
        val gaps = lineXs.zipWithNext { a, b -> b - a }.filter { it > 15 }.sorted()
        if (gaps.isEmpty()) return null
        val pitch = gaps[gaps.size / 2].toFloat()
        val n = (xs.count() / pitch).roundToInt()
        if (n < 4 || n > 20) return null
        val cell = xs.count().toFloat() / n
        val boardTop = ys.first.toFloat()
        val boardLeft = xs.first.toFloat()

        // Each cell's colour, sampled near a corner so queens or marks in the middle don't matter.
        val colours = IntArray(n * n) { i ->
            val x = (boardLeft + (i % n + 0.22f) * cell).toInt()
            val y = (boardTop + (i / n + 0.22f) * cell).toInt()
            image.pixel(x, y)
        }
        val palette = mutableListOf<Int>()
        val colourOf = IntArray(n * n) { i ->
            val k = palette.indexOfFirst { distance(it, colours[i]) < 45 }
            if (k >= 0) k else { palette += colours[i]; palette.size - 1 }
        }
        // Regions are connected cells of one colour.
        val regions = IntArray(n * n) { -1 }
        var count = 0
        for (start in 0 until n * n) {
            if (regions[start] >= 0) continue
            val stack = ArrayDeque(listOf(start))
            regions[start] = count
            while (stack.isNotEmpty()) {
                val i = stack.removeLast()
                for ((dr, dc) in listOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)) {
                    val r = i / n + dr; val c = i % n + dc
                    if (r !in 0 until n || c !in 0 until n) continue
                    val j = r * n + c
                    if (regions[j] < 0 && colourOf[j] == colourOf[i]) { regions[j] = count; stack.addLast(j) }
                }
            }
            count++
        }
        if (count != n) return null
        return QueensBoard(n, regions, boardLeft, boardTop, cell)
    }

    private fun longestRun(range: IntRange, inside: (Int) -> Boolean): IntRange? {
        var best: IntRange? = null
        var start = -1
        for (v in range.first..range.last + 1) {
            val hit = v <= range.last && inside(v)
            if (hit && start < 0) start = v
            if (!hit && start >= 0) {
                if (best == null || v - start > best.count()) best = start until v
                start = -1
            }
        }
        return best?.takeIf { it.count() > 100 }
    }

    private fun runs(range: IntRange, hit: (Int) -> Boolean): List<Int> {
        val out = mutableListOf<Int>()
        var start = -1
        for (v in range.first..range.last + 1) {
            val h = v <= range.last && hit(v)
            if (h && start < 0) start = v
            if (!h && start >= 0) { out += (start + v - 1) / 2; start = -1 }
        }
        return out
    }

    private fun r(p: Int) = (p shr 16) and 0xFF
    private fun g(p: Int) = (p shr 8) and 0xFF
    private fun b(p: Int) = p and 0xFF
    private fun spread(p: Int) = maxOf(r(p), g(p), b(p)) - minOf(r(p), g(p), b(p))

    /** The screen's dark grey; the board's black frame is darker and counts as board. */
    private fun isBackground(p: Int) = spread(p) < 8 && maxOf(r(p), g(p), b(p)) in 15..30
    private fun isLine(p: Int) = spread(p) < 16 && maxOf(r(p), g(p), b(p)) <= 135 && !isBackground(p)
    private fun distance(a: Int, b: Int) = abs(r(a) - r(b)) + abs(g(a) - g(b)) + abs(b(a) - b(b))
}
