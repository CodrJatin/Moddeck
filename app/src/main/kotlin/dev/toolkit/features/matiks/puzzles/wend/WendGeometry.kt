package dev.toolkit.features.matiks.puzzles.wend

import dev.toolkit.features.matiks.puzzle.PixelImage

/** Where a Wend board's rows are on screen. */
object WendGeometry {
    /**
     * The board's top edge. Matiks reports the board's vertical position stale, so it's found
     * in the pixels: the grid is slid down the screen and placed where letter cells land on
     * tiles and empty cells on dark grey. Tiles are light grey, or coloured once their word
     * is found, so "not dark grey" is what counts. (A light line across the top edge can't
     * be relied on: empty cells along the top row leave gaps in it.)
     */
    fun top(screen: PixelImage, board: WendBoard, left: Int, cell: Int, from: Int, to: Int): Int? {
        val n = board.letters.size
        fun tile(x: Int, y: Int): Boolean {
            val p = screen.pixel(x, y)
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val darkGrey = maxOf(r, g, b) < 50 && maxOf(r, g, b) - minOf(r, g, b) < 12
            return !darkGrey
        }
        // A point in each cell's top-left area, clear of the letter and the grid lines.
        val dx = IntArray(n) { left + (it % board.cols) * cell + cell / 5 }
        val dy = IntArray(n) { (it / board.cols) * cell + cell / 5 }
        var best = -1
        var bestStart = -1
        var bestEnd = -1
        var runStart = -1
        for (y in from..to - board.rows * cell) {
            var score = 0
            for (i in 0 until n) if (tile(dx[i], y + dy[i]) == (board.letters[i] != 0.toChar())) score++
            when {
                score > best -> { best = score; bestStart = y; bestEnd = y; runStart = y }
                score == best && runStart == bestStart && y == bestEnd + 1 -> bestEnd = y
            }
        }
        // Every letter cell has to sit on a tile.
        if (best < n - board.cols) return null
        // The sample points sit a fifth of a cell into each cell, so they first land on the
        // tiles when the grid is a fifth of a cell above the board's real top.
        return bestStart + cell / 5
    }
}
