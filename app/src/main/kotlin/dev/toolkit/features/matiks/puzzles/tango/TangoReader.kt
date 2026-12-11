package dev.toolkit.features.matiks.puzzles.tango

import dev.toolkit.features.matiks.puzzle.PixelImage
import kotlin.math.abs

/** A read board: cell positions on screen, cell colours and markers. */
class TangoBoard(
    val rows: Int,
    val cols: Int,
    /** [TangoSolver.EMPTY], [TangoSolver.A] (pink) or [TangoSolver.B] (green), row by row. */
    val cells: IntArray,
    val links: List<TangoSolver.Link>,
    /** Pixel spans of each row and column of tiles, in the image's coordinates. */
    val rowSpans: List<IntRange>,
    val colSpans: List<IntRange>,
)

/**
 * Finds the Tango grid in a screenshot and reads it.
 *
 * Tiles are rounded squares on a near-black background. Rows and columns are found from
 * the gaps between tiles, so any grid size works. Markers are white circles in the gaps:
 * an `×` has dark strokes along both diagonals, an `=` only crosses them briefly.
 */
object TangoReader {
    fun read(image: PixelImage, top: Int = 0, bottom: Int = image.height): TangoBoard? {
        val rowSpans = tileRuns(top until bottom) { y -> (0 until image.width step 2).count { x -> !isBackground(image.pixel(x, y)) } }
            ?: return null
        val boardY = rowSpans.first().first..rowSpans.last().last
        val colSpans = tileRuns(0 until image.width) { x -> boardY.step(2).count { y -> !isBackground(image.pixel(x, y)) } }
            ?: return null
        val rows = rowSpans.size
        val cols = colSpans.size

        val cells = IntArray(rows * cols) { i ->
            classify(image, colSpans[i % cols].center(), rowSpans[i / cols].center())
        }

        val links = mutableListOf<TangoSolver.Link>()
        for (r in 0 until rows) for (c in 0 until cols) {
            val i = r * cols + c
            if (c + 1 < cols) {
                val gx = (colSpans[c].last + colSpans[c + 1].first) / 2
                marker(image, gx, rowSpans[r].center())?.let { links += TangoSolver.Link(i, i + 1, it) }
            }
            if (r + 1 < rows) {
                val gy = (rowSpans[r].last + rowSpans[r + 1].first) / 2
                marker(image, colSpans[c].center(), gy)?.let { links += TangoSolver.Link(i, i + cols, it) }
            }
        }
        return TangoBoard(rows, cols, cells, links, rowSpans, colSpans)
    }

    private fun IntRange.center() = (first + last) / 2

    private fun isBackground(argb: Int) = maxOf(r(argb), g(argb), b(argb)) < 40

    /**
     * Runs of tiles along one axis. [fill] counts tile pixels across the board at a given
     * position; gaps and thin things like markers or button outlines count low. The board
     * is the longest sequence of evenly sized, evenly spaced runs.
     */
    private fun tileRuns(range: IntRange, fill: (Int) -> Int): List<IntRange>? {
        val counts = range.map(fill)
        val threshold = (counts.maxOrNull() ?: return null) / 2
        if (threshold == 0) return null
        val runs = mutableListOf<IntRange>()
        var start = -1
        counts.forEachIndexed { k, v ->
            if (v > threshold && start < 0) start = k
            if (v <= threshold && start >= 0) { runs += (range.first + start) until (range.first + k); start = -1 }
        }
        if (start >= 0) runs += (range.first + start)..range.last

        var best: List<IntRange> = emptyList()
        for (from in runs.indices) {
            val size = runs[from].count()
            val group = mutableListOf(runs[from])
            var gap = -1
            for (k in from + 1 until runs.size) {
                val run = runs[k]
                val thisGap = run.first - group.last().last
                val sameSize = abs(run.count() - size) <= size * 0.15
                val sameGap = gap < 0 || abs(thisGap - gap) <= maxOf(4, gap / 2)
                if (!sameSize || !sameGap || thisGap > size / 2) break
                if (gap < 0) gap = thisGap
                group += run
            }
            if (group.size > best.size) best = group
        }
        return best.takeIf { it.size >= 4 }
    }

    private fun classify(image: PixelImage, cx: Int, cy: Int): Int {
        var red = 0; var green = 0; var n = 0
        for (dy in -3..3) for (dx in -3..3) {
            val p = image.pixel(cx + dx, cy + dy)
            red += r(p); green += g(p); n++
        }
        red /= n; green /= n
        return when {
            red > 150 && green < 130 -> TangoSolver.A
            green > 130 && red < 120 -> TangoSolver.B
            else -> TangoSolver.EMPTY
        }
    }

    /** True for `=`, false for `×`, null if the gap has no marker. */
    private fun marker(image: PixelImage, gx: Int, gy: Int): Boolean? {
        var whites = 0; var sx = 0; var sy = 0
        for (dy in -28..28) for (dx in -28..28) {
            val p = image.pixel(gx + dx, gy + dy)
            if (minOf(r(p), g(p), b(p)) > 235) { whites++; sx += gx + dx; sy += gy + dy }
        }
        if (whites < 150) return null
        val mx = sx / whites
        val my = sy / whites
        var dark = 0
        for (t in -11..11) {
            if (maxOf(r(image.pixel(mx + t, my + t)), g(image.pixel(mx + t, my + t)), b(image.pixel(mx + t, my + t))) < 130) dark++
            if (maxOf(r(image.pixel(mx + t, my - t)), g(image.pixel(mx + t, my - t)), b(image.pixel(mx + t, my - t))) < 130) dark++
        }
        return dark < 28
    }

    private fun r(p: Int) = (p shr 16) and 0xFF
    private fun g(p: Int) = (p shr 8) and 0xFF
    private fun b(p: Int) = p and 0xFF
}
