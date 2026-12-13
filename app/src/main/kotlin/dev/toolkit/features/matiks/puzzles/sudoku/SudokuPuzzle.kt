package dev.toolkit.features.matiks.puzzles.sudoku

import android.graphics.Canvas
import android.graphics.Paint
import dev.toolkit.features.matiks.puzzle.MatiksPuzzle
import dev.toolkit.features.matiks.puzzle.PixelImage
import dev.toolkit.features.matiks.puzzle.PuzzleSolution
import dev.toolkit.features.matiks.puzzle.ScreenLayout

object SudokuPuzzle : MatiksPuzzle {
    override val title = "SUDOKU"

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val board = SudokuReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        // A hidden given would be read as empty, and the answer could come out wrong.
        if (SudokuReader.topRowCovered(screen, board)) return null
        val result = SudokuSolver.solve(board.n, board.boxRows, board.boxCols, board.digits) ?: return null
        return SudokuSolution(board, result)
    }

    override fun problem(screen: PixelImage, layout: ScreenLayout): String? {
        val board = SudokuReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        return if (SudokuReader.topRowCovered(screen, board)) "Matiks' hint bubble covers the board. Tap the board to close it" else null
    }
}

/**
 * Writes each missing digit small in its cell's bottom-right corner, in a colour unlike the
 * game's, so a digit typed into the cell doesn't cover it.
 */
class SudokuSolution(private val board: SudokuBoard, private val result: SudokuSolver.Result) : PuzzleSolution {
    override val summary: String =
        "Sudoku ${board.n}×${board.n} · fill ${board.digits.count { it == 0 }} cells" +
            if (result.guesses > 0) " · ${result.guesses} guesses" else ""

    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF00E5FF.toInt()
        textAlign = Paint.Align.RIGHT
        isFakeBoldText = true
    }

    override fun draw(canvas: Canvas) {
        val n = board.n
        for (i in 0 until n * n) {
            if (board.digits[i] != 0) continue
            val x0 = board.colLines[i % n]; val x1 = board.colLines[i % n + 1]
            val y0 = board.rowLines[i / n]; val y1 = board.rowLines[i / n + 1]
            val cell = (y1 - y0).toFloat()
            text.textSize = cell * 0.26f
            canvas.drawText(result.digits[i].toString(), x1 - cell * 0.1f, y1 - cell * 0.1f - text.descent(), text)
        }
    }
}
