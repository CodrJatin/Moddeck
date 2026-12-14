package dev.moddeck.features.matiks.puzzles.flow

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.moddeck.features.matiks.puzzle.MatiksPuzzle
import dev.moddeck.features.matiks.puzzle.PixelImage
import dev.moddeck.features.matiks.puzzle.PuzzleSolution
import dev.moddeck.features.matiks.puzzle.ScreenLayout

object FlowPuzzle : MatiksPuzzle {
    override val title = "FLOW"

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val board = FlowReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        // Flow boards are meant to be filled; if that's impossible, just connect the pairs.
        val result = FlowSolver.solve(board.rows, board.cols, board.dots, fillBoard = true)
            ?: FlowSolver.solve(board.rows, board.cols, board.dots, fillBoard = false)
            ?: return null
        return FlowSolution(board, result)
    }
}

/** Draws each pair's path in its own colour, through the middle of the cells. */
class FlowSolution(private val board: FlowBoard, private val result: FlowSolver.Result) : PuzzleSolution {
    override val summary: String =
        "Flow ${board.cols}×${board.rows} · ${board.colours.size} pairs" +
            if (result.guesses > 0) " · ${result.guesses} guesses" else ""

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private fun cx(i: Int) = (board.colLines[i % board.cols] + board.colLines[i % board.cols + 1]) / 2f
    private fun cy(i: Int) = (board.rowLines[i / board.cols] + board.rowLines[i / board.cols + 1]) / 2f

    override fun draw(canvas: Canvas) {
        val cell = (board.colLines.last() - board.colLines.first()).toFloat() / board.cols
        paint.strokeWidth = cell * 0.28f
        for (c in board.colours.indices) {
            // Walk from one dot along the links to the other.
            var cur = board.dots.indexOfFirst { it == c }
            var prev = -1
            val path = Path().apply { moveTo(cx(cur), cy(cur)) }
            while (true) {
                val next = (0 until 4).firstNotNullOfOrNull { side ->
                    if (result.links[cur] and (1 shl side) == 0) return@firstNotNullOfOrNull null
                    val r = cur / board.cols + intArrayOf(-1, 0, 1, 0)[side]
                    val col = cur % board.cols + intArrayOf(0, 1, 0, -1)[side]
                    (r * board.cols + col).takeIf { it != prev }
                } ?: break
                path.lineTo(cx(next), cy(next))
                prev = cur
                cur = next
                if (board.dots[cur] >= 0) break
            }
            paint.color = (board.colours[c] and 0x00FFFFFF) or 0xB0000000.toInt()
            canvas.drawPath(path, paint)
        }
    }
}
