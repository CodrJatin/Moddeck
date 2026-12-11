package dev.toolkit.features.matiks.puzzles.patches

import android.graphics.Canvas
import android.graphics.Paint
import dev.toolkit.features.matiks.puzzle.MatiksPuzzle
import dev.toolkit.features.matiks.puzzle.PixelImage
import dev.toolkit.features.matiks.puzzle.PuzzleSolution
import dev.toolkit.features.matiks.puzzle.ScreenLayout

object PatchesPuzzle : MatiksPuzzle {
    override val title = "PATCHES"

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val board = PatchesReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        // If no answer fits the numbers as read, a loosely read one may be wrong: try again
        // with those sizes left open.
        val patches = PatchesSolver.solve(board.n, board.clues)
            ?: PatchesSolver.solve(board.n, board.clues.map { if (it.sizeSure) it else PatchClue(it.cell, it.shape, null, it.colour) })
            ?: return null
        return PatchesSolution(board, patches)
    }
}

/** Outlines each patch in its clue's colour, lightly filled. */
class PatchesSolution(private val board: PatchesBoard, private val patches: List<PatchesSolver.Patch>) : PuzzleSolution {
    override val summary: String = "Patches ${board.n}×${board.n} · ${patches.size} patches"

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    override fun draw(canvas: Canvas) {
        val cell = (board.colLines.last() - board.colLines.first()).toFloat() / board.n
        val inset = cell * 0.08f
        edge.strokeWidth = cell * 0.07f
        for (p in patches) {
            val colour = board.clues[p.clue].colour and 0x00FFFFFF
            val l = board.colLines[p.left] + inset
            val t = board.rowLines[p.top] + inset
            val r = board.colLines[p.left + p.width] - inset
            val b = board.rowLines[p.top + p.height] - inset
            fill.color = colour or 0x40000000
            edge.color = colour or 0xE0000000.toInt()
            canvas.drawRoundRect(l, t, r, b, cell * 0.12f, cell * 0.12f, fill)
            canvas.drawRoundRect(l, t, r, b, cell * 0.12f, cell * 0.12f, edge)
        }
    }
}
