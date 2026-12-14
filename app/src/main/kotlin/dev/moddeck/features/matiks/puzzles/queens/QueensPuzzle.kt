package dev.moddeck.features.matiks.puzzles.queens

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.moddeck.features.matiks.puzzle.MatiksPuzzle
import dev.moddeck.features.matiks.puzzle.PixelImage
import dev.moddeck.features.matiks.puzzle.PuzzleSolution
import dev.moddeck.features.matiks.puzzle.ScreenLayout

object QueensPuzzle : MatiksPuzzle {
    override val title = "QUEENS"

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val board = QueensReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        val result = QueensSolver.solve(board.n, board.regions) ?: return null
        return QueensSolution(board, result)
    }
}

/**
 * Outlines the game's crown in black, 1.5× its size and centred on the same spot, on each queen's
 * cell: a crown placed in the game sits inside it, an empty outline is one still to place.
 */
class QueensSolution(private val board: QueensBoard, private val result: QueensSolver.Result) : PuzzleSolution {
    override val summary: String =
        "Queens ${board.n}×${board.n}" + if (result.guesses > 0) " · ${result.guesses} guesses" else ""

    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
    }

    /** The game's crown, measured on a 77 px cell, in units of that cell around its centre. */
    private fun crown(cx: Float, cy: Float, unit: Float): Path {
        fun x(v: Float) = cx + v * unit
        fun y(v: Float) = cy + v * unit
        fun polygon(vararg pts: Float) = Path().apply {
            moveTo(x(pts[0]), y(pts[1]))
            for (i in 2 until pts.size step 2) lineTo(x(pts[i]), y(pts[i + 1]))
            close()
        }
        // A slanted prong: a bar 4 wide from (x0,y0) to (x1,y1).
        fun prong(x0: Float, y0: Float, x1: Float, y1: Float): Path {
            val dx = x1 - x0; val dy = y1 - y0
            val len = kotlin.math.sqrt(dx * dx + dy * dy)
            val px = -dy / len * 2f; val py = dx / len * 2f
            return polygon(x0 + px, y0 + py, x1 + px, y1 + py, x1 - px, y1 - py, x0 - px, y0 - py)
        }
        val shape = polygon(-14.5f, -3.5f, -7.5f, -3.5f, 0f, -10.5f, 7.5f, -3.5f, 14.5f, -3.5f, 12.5f, 9.5f, -12.5f, 9.5f)
        shape.op(Path().apply { addCircle(x(0f), y(-13.5f), 3f * unit, Path.Direction.CW) }, Path.Op.UNION)
        shape.op(prong(-15.5f, -9f, -11f, -3f), Path.Op.UNION)
        shape.op(prong(15.5f, -9f, 11f, -3f), Path.Op.UNION)
        shape.addRect(x(-12.5f), y(13.5f), x(12.5f), y(16.5f), Path.Direction.CW)
        return shape
    }

    override fun draw(canvas: Canvas) {
        val s = board.cell
        for ((row, col) in result.queens.withIndex()) {
            val path = crown(board.left + (col + 0.5f) * s, board.top + (row + 0.5f) * s, s / 77f * 1.5f)
            line.color = 0xFF000000.toInt()
            line.strokeWidth = s * 0.035f
            canvas.drawPath(path, line)
        }
    }
}
