package dev.moddeck.features.matiks.puzzles.pipes

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import dev.moddeck.features.matiks.puzzle.PixelImage
import dev.moddeck.features.matiks.puzzle.MatiksPuzzle
import dev.moddeck.features.matiks.puzzle.PuzzleSolution
import dev.moddeck.features.matiks.puzzle.ScreenLayout
import kotlin.math.abs

/** A read and solved board: its size, the tiles as they are on screen, and how they should be. */
class PipesGrid(val rows: Int, val cols: Int, val tiles: IntArray, val target: IntArray)

object PipesPuzzle : MatiksPuzzle {
    override val title = "PIPES"

    /**
     * Board widths (in tiles) to try. Matiks changes the size from level to level and the
     * image doesn't say which it is, so the first width that reads cleanly and solves wins.
     */
    private val WIDTHS = 3..16

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        // Try the reported board first, then the others Matiks keeps (one may be the real one).
        val candidates = (listOfNotNull(layout.boardHint) + layout.boardCandidates).distinct()
        if (candidates.isEmpty()) return solveAt(screen, layout, null)
        return candidates.firstNotNullOfOrNull { solveAt(screen, layout, it) }
    }

    private fun solveAt(screen: PixelImage, layout: ScreenLayout, hint: Rect?): PuzzleSolution? {
        // A square hint inside the play area is the real board; use it as is.
        if (hint != null && abs(hint.width() - hint.height()) < hint.width() / 10 && hint.top >= layout.playTop) {
            val grid = solveGrid(screen.crop(hint.left, hint.top, hint.width(), hint.height()))
            if (grid != null) return PipesSolution(grid, aligned(screen, Rect(hint), grid))
        }
        // Otherwise the hint is a stale position from Matiks' animated puzzle stack. Its left and
        // right edges still hold, so find the top from the pixels.
        val left = hint?.left ?: 0
        val width = hint?.width() ?: screen.width
        val found = locate(screen, left, width, layout.playTop, layout.playBottom) ?: return null
        return PipesSolution(found.grid, aligned(screen, Rect(left, found.top, left + width, found.top + width), found.grid))
    }

    /** [board] shifted so the grid's centre lines run down the middle of the drawn pipes. */
    private fun aligned(screen: PixelImage, board: Rect, grid: PipesGrid): Rect {
        val image = screen.crop(board.left, board.top, board.width(), board.height())
        val (dx, dy) = PipesReader.misalignment(image, grid.rows, grid.cols, grid.tiles)
        return Rect(board).apply { offset(dx, dy) }
    }

    class Located(val grid: PipesGrid, val top: Int)

    /**
     * Finds a square board [width] wide whose left edge is [left], somewhere below [from].
     *
     * The board starts at or a little above the first row with pipe drawing in it (pipes in
     * the top row needn't reach the edge). Each candidate top and size is read and solved;
     * of the tops that give the same solved board, the middle one is used so the overlay
     * lines up.
     */
    fun locate(screen: PixelImage, left: Int, width: Int, from: Int, to: Int): Located? {
        val first = (from + 40 until to).firstOrNull { y ->
            (left until left + width step 2).count { x -> PipesReader.isBright(screen.pixel(x, y)) } >= 3
        } ?: return null
        for (cols in WIDTHS) {
            val cell = width.toFloat() / cols
            var match: PipesGrid? = null
            var lowest = 0
            var highest = 0
            for (offset in 0..(cell * 0.4f).toInt() step 2) {
                val top = first - offset
                if (top < from) break
                val board = screen.crop(left, top, width, width)
                val tiles = PipesReader.read(board, cols)
                if (match == null) {
                    if (tiles == null) continue
                    val target = PipesSolver.solve(PipesReader.rowsFor(board, cols), cols, tiles) ?: continue
                    match = PipesGrid(PipesReader.rowsFor(board, cols), cols, tiles, target)
                    lowest = top
                    highest = top
                } else if (tiles != null && tiles.contentEquals(match.tiles)) {
                    highest = top
                } else {
                    break
                }
            }
            if (match != null) return Located(match, (lowest + highest) / 2)
        }
        return null
    }

    fun solveGrid(board: PixelImage): PipesGrid? {
        for (cols in WIDTHS) {
            val tiles = PipesReader.read(board, cols) ?: continue
            val rows = PipesReader.rowsFor(board, cols)
            val target = PipesSolver.solve(rows, cols, tiles) ?: continue
            return PipesGrid(rows, cols, tiles, target)
        }
        return null
    }
}

/**
 * Draws each tile's target shape as a thin line along the pipe's centre. A tile that's
 * already turned right shows the line inside its pipe; one that isn't shows it crossing
 * the background.
 */
class PipesSolution(private val grid: PipesGrid, private val board: Rect) : PuzzleSolution {
    override val summary: String = with(grid) {
        val changed = tiles.indices.count { tiles[it] != target[it] }
        "Pipes $cols×$rows · turn $changed of ${tiles.count { it != 0 }} tiles"
    }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xCC00E5FF.toInt()
    }

    override fun draw(canvas: Canvas) {
        val cellW = board.width().toFloat() / grid.cols
        val cellH = board.height().toFloat() / grid.rows
        paint.strokeWidth = minOf(cellW, cellH) * 0.12f
        // One path, drawn once, so translucent segments don't double up where they meet.
        val path = Path()
        grid.target.forEachIndexed { i, mask ->
            val cx = board.left + (i % grid.cols + 0.5f) * cellW
            val cy = board.top + (i / grid.cols + 0.5f) * cellH
            for (side in 0 until 4) {
                if (mask and (1 shl side) == 0) continue
                path.moveTo(cx, cy)
                path.lineTo(cx + Pipes.DX[side] * cellW / 2f, cy + Pipes.DY[side] * cellH / 2f)
            }
        }
        canvas.drawPath(path, paint)
    }
}
