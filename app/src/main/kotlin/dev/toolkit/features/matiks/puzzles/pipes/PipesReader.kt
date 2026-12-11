package dev.toolkit.features.matiks.puzzles.pipes

import dev.toolkit.features.matiks.puzzle.PixelImage
import kotlin.math.abs
import kotlin.math.min

/**
 * Reads Pipes tiles from the board image.
 *
 * Pipes are drawn as two bright walls either side of a tile's centre line, or filled once
 * connected. For each side, the reader scans a short line across where a pipe would leave
 * the tile: two wall crossings, or a filled centre, mean that side is open.
 */
object PipesReader {
    /** Where on the way from centre to edge to look (0.5 = the edge itself). */
    private const val SAMPLE_AT = 0.42f
    /** Half-length of the scan line, as a fraction of the tile. Pipes are ~0.28 tiles wide. */
    private const val SCAN_HALF = 0.25f

    /** Rows for a board [cols] tiles wide, assuming square tiles. */
    fun rowsFor(board: PixelImage, cols: Int): Int =
        Math.round(board.height * cols / board.width.toFloat()).coerceAtLeast(1)

    /** Tile masks, row by row, or null if the board doesn't look like a grid [cols] tiles wide. */
    fun read(board: PixelImage, cols: Int): IntArray? {
        val rows = rowsFor(board, cols)
        val cellW = board.width.toFloat() / cols
        val cellH = board.height.toFloat() / rows
        val half = (min(cellW, cellH) * SCAN_HALF).toInt()
        val masks = IntArray(rows * cols)
        for (row in 0 until rows) {
            for (col in 0 until cols) {
                val cx = (col + 0.5f) * cellW
                val cy = (row + 0.5f) * cellH
                var mask = 0
                for (side in 0 until 4) {
                    val dx = Pipes.DX[side]
                    val dy = Pipes.DY[side]
                    val sx = cx + dx * cellW * SAMPLE_AT
                    val sy = cy + dy * cellH * SAMPLE_AT
                    var crossings = 0
                    var wasBright = false
                    var filled = false
                    for (t in -half..half) {
                        // Scan across the pipe's direction.
                        val x = (if (dx != 0) sx else sx + t).toInt()
                        val y = (if (dx != 0) sy + t else sy).toInt()
                        val bright = isBright(board.pixel(x, y))
                        if (bright && !wasBright) crossings++
                        wasBright = bright
                        if (abs(t) <= 3 && bright) filled = true
                    }
                    if (crossings >= 2 || filled) mask = mask or (1 shl side)
                }
                masks[row * cols + col] = mask // 0 = an empty tile, which Matiks boards can have
            }
        }
        // Mostly empty means the grid size is wrong, not that the board is empty.
        if (masks.count { it == 0 } * 2 > masks.size) return null
        return masks
    }

    /**
     * How far the drawn pipes sit from where the grid puts them, as (dx, dy) in pixels.
     * For every open side, finds the two walls of the pipe and compares their midpoint with
     * the tile's centre line. Shift the board by this to line the overlay up exactly.
     */
    fun misalignment(board: PixelImage, rows: Int, cols: Int, tiles: IntArray): Pair<Int, Int> {
        val cellW = board.width.toFloat() / cols
        val cellH = board.height.toFloat() / rows
        val dxs = mutableListOf<Float>()
        val dys = mutableListOf<Float>()
        for (i in tiles.indices) {
            val cx = (i % cols + 0.5f) * cellW
            val cy = (i / cols + 0.5f) * cellH
            for (side in 0 until 4) {
                if (tiles[i] and (1 shl side) == 0) continue
                val horizontal = Pipes.DX[side] != 0
                val sx = cx + Pipes.DX[side] * cellW * SAMPLE_AT
                val sy = cy + Pipes.DY[side] * cellH * SAMPLE_AT
                val reach = ((if (horizontal) cellH else cellW) * 0.3f).toInt()
                val walls = mutableListOf<Float>()
                var runStart = Int.MIN_VALUE
                for (t in -reach..reach + 1) {
                    val bright = t <= reach && isBright(
                        if (horizontal) board.pixel(sx.toInt(), (sy + t).toInt()) else board.pixel((sx + t).toInt(), sy.toInt()),
                    )
                    if (bright && runStart == Int.MIN_VALUE) runStart = t
                    if (!bright && runStart != Int.MIN_VALUE) { walls += (runStart + t - 1) / 2f; runStart = Int.MIN_VALUE }
                }
                if (walls.size != 2) continue // filled or unclear: skip
                val offset = (walls[0] + walls[1]) / 2f
                if (horizontal) dys += offset else dxs += offset
            }
        }
        fun median(v: List<Float>) = if (v.isEmpty()) 0 else Math.round(v.sorted()[v.size / 2])
        return median(dxs) to median(dys)
    }

    fun isBright(argb: Int): Boolean {
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return maxOf(r, g, b) > 120
    }
}
