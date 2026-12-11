package dev.toolkit.features.matiks.puzzles.tango

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import dev.toolkit.features.matiks.puzzle.MatiksPuzzle
import dev.toolkit.features.matiks.puzzle.PixelImage
import dev.toolkit.features.matiks.puzzle.PuzzleSolution
import dev.toolkit.features.matiks.puzzle.ScreenLayout

object TangoPuzzle : MatiksPuzzle {
    override val title = "TANGO"

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        // The reported board position is unreliable for Tango, so find the grid in the pixels.
        val board = TangoReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        val result = TangoSolver.solve(board.rows, board.cols, board.cells, board.links) ?: return null
        return TangoSolution(board, result)
    }
}

/** Marks each empty cell with the colour it should be: a pink square or a green circle. */
class TangoSolution(private val board: TangoBoard, private val result: TangoSolver.Result) : PuzzleSolution {
    override val summary: String = run {
        val open = board.cells.count { it == TangoSolver.EMPTY }
        val how = if (result.guesses == 0) "" else " · ${result.guesses} guesses"
        "Tango ${board.cols}×${board.rows} · fill $open cells$how"
    }

    private val pink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3E0559A.toInt() }
    private val green = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB32EB872.toInt() }

    override fun draw(canvas: Canvas) {
        for (i in board.cells.indices) {
            if (board.cells[i] != TangoSolver.EMPTY) continue
            val rows = board.rowSpans[i / board.cols]
            val cols = board.colSpans[i % board.cols]
            val cx = (cols.first + cols.last) / 2f
            val cy = (rows.first + rows.last) / 2f
            val half = minOf(rows.count(), cols.count()) * 0.2f
            if (result.cells[i] == TangoSolver.A) {
                canvas.drawRoundRect(RectF(cx - half, cy - half, cx + half, cy + half), half * 0.35f, half * 0.35f, pink)
            } else {
                canvas.drawCircle(cx, cy, half, green)
            }
        }
    }
}
