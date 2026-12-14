package dev.moddeck.features.matiks.puzzles.sudoku

import dev.moddeck.features.matiks.puzzle.GridLines
import dev.moddeck.features.matiks.puzzle.Glyphs
import dev.moddeck.features.matiks.puzzle.PixelImage
import kotlin.math.abs

/** A read Sudoku board. */
class SudokuBoard(
    val n: Int,
    val boxRows: Int,
    val boxCols: Int,
    /** Digit per cell, row by row; 0 for empty. */
    val digits: IntArray,
    val rowLines: List<Int>,
    val colLines: List<Int>,
)

/**
 * Finds a Sudoku board (green grid lines, light digits) in a screenshot and recognises its
 * digits by shape: each digit's ink, scaled to its bounding box, is compared to templates
 * recorded from Matiks' own font.
 */
object SudokuReader {
    fun read(image: PixelImage, top: Int = 0, bottom: Int = image.height): SudokuBoard? {
        // Horizontal grid lines: rows green across much of the screen. The board is the first
        // run of evenly spaced ones (the keypad further down has green outlines too).
        // Matiks' "Feeling stuck?" bubble can cover half the top border, so a line only needs
        // to be green across 30% of the screen; only one line of the board may be that partial.
        // (Faint lines missed entirely are filled in from the spacing.)
        fun greenShare(y: Int) = (0 until image.width step 3).count { x -> isGreen(image.pixel(x, y)) } * 3f / image.width
        val rowCandidates = GridLines.runs(top until bottom) { y -> greenShare(y) > 0.3f }
        val rowLines = GridLines.evenlySpaced(rowCandidates) { it in listOf(4, 6, 9) } ?: return null
        val partial = rowLines.count { y ->
            val share = (y - 3..y + 3).filter { it in top until bottom }.maxOf { greenShare(it) }
            share > 0.3f && share <= 0.6f
        }
        if (partial > 1) return null
        val n = rowLines.size - 1
        val colLines = GridLines.runs(0 until image.width) { x ->
            (rowLines.first()..rowLines.last() step 3).count { y -> isGreen(image.pixel(x, y)) } * 3 > (rowLines.last() - rowLines.first()) * 6 / 10
        }
            .let { GridLines.withGaps(it, (rowLines.last() - rowLines.first()).toFloat() / n) }
        if (colLines.size != n + 1) return null
        val (boxRows, boxCols) = when (n) {
            9 -> 3 to 3
            6 -> 2 to 3
            4 -> 2 to 2
            else -> return null
        }
        val digits = IntArray(n * n) { i ->
            val sig = signature(image, colLines[i % n], rowLines[i / n], colLines[i % n + 1], rowLines[i / n + 1])
            if (sig == null) 0 else Glyphs.nearest(sig, Glyphs.DIGITS)!!.first
        }
        return SudokuBoard(n, boxRows, boxCols, digits, rowLines, colLines)
    }

    /**
     * Whether something lies over the top row's cells, hiding digits: Matiks' "Feeling stuck?"
     * bubble, which on boards reaching high up the screen (9×9) covers part of the first row.
     * A cell is covered where its top border isn't green and its side lines only turn green
     * further down than a sliver of the border.
     */
    fun topRowCovered(image: PixelImage, board: SudokuBoard): Boolean {
        val top = board.rowLines[0]
        val cell = board.rowLines[1] - top
        for (i in 0 until board.n) {
            val x0 = board.colLines[i]; val x1 = board.colLines[i + 1]
            val border = (x0 + 4 until x1 - 4).count { x -> (top - 3..top + 3).any { y -> isGreen(image.pixel(x, y)) } }
            if (border * 2 > x1 - x0 - 8) continue
            // How far down the cell's left line is hidden.
            val shown = (top until board.rowLines[1]).firstOrNull { y -> (x0 - 2..x0 + 2).any { x -> isGreen(image.pixel(x, y)) } } ?: board.rowLines[1]
            if (shown - top > cell * 0.12f) return true
        }
        return false
    }

    /** The digit's shape (see [Glyphs.signature]), or null for an empty cell. */
    fun signature(image: PixelImage, x0: Int, y0: Int, x1: Int, y1: Int): FloatArray? {
        val w = x1 - x0
        val h = y1 - y0
        val inset = (w * 0.14f).toInt()
        val bg = luma(image.pixel(x0 + inset / 2 + 2, y0 + inset / 2 + 2))
        return Glyphs.signature(image, x0 + inset, y0 + inset, x1 - inset, y1 - inset, w * h / 200, h / 5) { x, y ->
            abs(luma(image.pixel(x, y)) - bg) > 60
        }
    }


    private fun r(p: Int) = (p shr 16) and 0xFF
    private fun g(p: Int) = (p shr 8) and 0xFF
    private fun b(p: Int) = p and 0xFF
    private fun luma(p: Int) = (r(p) * 3 + g(p) * 6 + b(p)) / 10
    private fun isGreen(p: Int) = g(p) - maxOf(r(p), b(p)) > 35
}
