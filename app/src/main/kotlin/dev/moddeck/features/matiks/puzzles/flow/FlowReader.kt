package dev.moddeck.features.matiks.puzzles.flow

import dev.moddeck.features.matiks.puzzle.PixelImage
import kotlin.math.abs

/** A read Flow board: grid geometry and the dots in it. */
class FlowBoard(
    val rows: Int,
    val cols: Int,
    /** Colour index of the dot in each cell, row by row, or -1 for no dot. */
    val dots: IntArray,
    /** ARGB of each colour index. */
    val colours: List<Int>,
    /** Pixel positions of the grid lines, borders included (rows + 1 and cols + 1 of them). */
    val rowLines: List<Int>,
    val colLines: List<Int>,
)

/**
 * Finds a Flow board in a screenshot: a slightly lighter square on the background,
 * divided by grey grid lines, with pairs of coloured dots in some cells.
 */
object FlowReader {
    fun read(image: PixelImage, top: Int = 0, bottom: Int = image.height): FlowBoard? {
        // The board's square: rows and columns that are mostly board, not background.
        val ys = longestRun(top until bottom) { y -> (0 until image.width step 4).count { x -> !isBackground(image.pixel(x, y)) } * 4 > image.width * 6 / 10 }
            ?: return null
        val xs = longestRun(0 until image.width) { x -> ys.step(4).count { y -> !isBackground(image.pixel(x, y)) } * 4 > ys.count() * 6 / 10 }
            ?: return null

        // Grid lines: neutral grey running most of the way across.
        val colLines = lines(xs) { x -> ys.step(3).count { y -> isLine(image.pixel(x, y)) } * 3 > ys.count() / 2 }
        val rowLines = lines(ys) { y -> xs.step(3).count { x -> isLine(image.pixel(x, y)) } * 3 > xs.count() / 2 }
        if (colLines.size < 3 || rowLines.size < 3) return null
        val rows = rowLines.size - 1
        val cols = colLines.size - 1

        val colours = mutableListOf<Int>()
        val dots = IntArray(rows * cols) { i ->
            val x0 = colLines[i % cols]; val x1 = colLines[i % cols + 1]
            val y0 = rowLines[i / cols]; val y1 = rowLines[i / cols + 1]
            val cx = (x0 + x1) / 2; val cy = (y0 + y1) / 2
            val d = ((x1 - x0) * 0.17f).toInt()
            // A dot is a filled circle: the centre and four points around it share one strong colour.
            val samples = listOf(cx to cy, cx - d to cy - d, cx + d to cy - d, cx - d to cy + d, cx + d to cy + d)
                .map { (x, y) -> image.pixel(x, y) }
            val centre = samples[0]
            if (!isColour(centre) || samples.any { distance(it, centre) > 60 }) return@IntArray -1
            // A dot is round, so its colour stops short of the cell's edges. A path drawn in
            // the game reaches two edges; a dot with a path drawn out of it reaches one.
            // (The loose end of an unfinished path also reaches one, and passes as a dot;
            // its colour then has three dots and the board is rejected below.)
            val e = ((x1 - x0) * 0.42f).toInt()
            val edges = listOf(cx to cy - e, cx + e to cy, cx to cy + e, cx - e to cy)
                .count { (x, y) -> distance(image.pixel(x, y), centre) <= 60 }
            if (edges > 1) return@IntArray -1
            val known = colours.indexOfFirst { distance(it, centre) < 60 }
            if (known >= 0) known else { colours += centre; colours.size - 1 }
        }
        // Every colour comes as exactly one pair of dots.
        if (colours.isEmpty() || colours.indices.any { c -> dots.count { it == c } != 2 }) return null
        return FlowBoard(rows, cols, dots, colours, rowLines, colLines)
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

    /** Centres of each group of neighbouring positions that pass [isLine]. */
    private fun lines(range: IntRange, isLine: (Int) -> Boolean): List<Int> {
        val out = mutableListOf<Int>()
        var start = -1
        for (v in range.first..range.last + 1) {
            val hit = v <= range.last && isLine(v)
            if (hit && start < 0) start = v
            if (!hit && start >= 0) { out += (start + v - 1) / 2; start = -1 }
        }
        return out
    }

    private fun r(p: Int) = (p shr 16) and 0xFF
    private fun g(p: Int) = (p shr 8) and 0xFF
    private fun b(p: Int) = p and 0xFF
    private fun isBackground(p: Int) = maxOf(r(p), g(p), b(p)) < 27
    private fun isLine(p: Int) = maxOf(r(p), g(p), b(p)) in 42..95 && maxOf(abs(r(p) - g(p)), abs(g(p) - b(p))) < 10
    private fun isColour(p: Int) = maxOf(r(p), g(p), b(p)) - minOf(r(p), g(p), b(p)) > 60
    private fun distance(a: Int, b: Int) = abs(r(a) - r(b)) + abs(g(a) - g(b)) + abs(b(a) - b(b))
}
