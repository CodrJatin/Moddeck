package dev.toolkit.features.matiks.puzzles.wend

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.toolkit.features.matiks.puzzle.MatiksPuzzle
import dev.toolkit.features.matiks.puzzle.PixelImage
import dev.toolkit.features.matiks.puzzle.PuzzleSolution
import dev.toolkit.features.matiks.puzzle.ScreenLayout
import kotlin.math.atan2

object WendPuzzle : MatiksPuzzle {
    override val title = "WEND"

    @Volatile
    private var dictionary: WendDictionary? = null

    override fun prepare(context: Context) {
        if (dictionary == null) dictionary = context.assets.open("wend/words.txt").use(WendDictionary::load)
    }

    private val LETTER = Regex("""^[A-Z], row (\d+), column (\d+)$""")

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val dict = dictionary ?: return null
        val board = WendBoard.parse(layout.nodes.map { it.text }) ?: return null
        val result = WendSolver.solve(board, dict) ?: return null

        // Columns from the letters' reported positions, which are right; rows from the
        // pixels, because Matiks reports this board's vertical position stale.
        val letters = layout.nodes.mapNotNull { n -> LETTER.matchEntire(n.text)?.let { n to it.groupValues[2].toInt() } }
        val (node, col) = letters.first()
        val cell = node.bounds.width()
        val left = node.bounds.left - (col - 1) * cell
        val top = WendGeometry.top(screen, board, left, cell, layout.playTop, layout.playBottom) ?: return null
        return WendSolution(board, result, left.toFloat(), top.toFloat(), cell.toFloat())
    }
}

/**
 * Draws each word still to find the way Matiks draws a found one: a coloured band along
 * its path, a dot on the first letter and chevrons showing the direction.
 */
class WendSolution(
    private val board: WendBoard,
    private val result: WendSolver.Result,
    private val left: Float,
    private val top: Float,
    private val cell: Float,
) : PuzzleSolution {
    private val remaining: List<WendSolver.Placed> = run {
        val found = board.completed.toMutableList()
        result.words.filterNot { found.remove(it.word) }
    }

    override val summary: String = buildString {
        append("Wend · ")
        append(if (remaining.isEmpty()) "all words found" else remaining.joinToString(", ") { it.word.uppercase() })
        if (result.answers > 1) append(" · best of ${result.answers} answers")
    }

    private val colours = intArrayOf(0x8000B8D4.toInt(), 0x80FFB300.toInt(), 0x80E040FB.toInt(), 0x8076FF03.toInt(), 0x80FF5252.toInt(),
        0x802979FF.toInt(), 0x80FF80AB.toInt(), 0x801DE9B6.toInt(), 0x80FF9100.toInt(), 0x80B0BEC5.toInt())
    private val band = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val chevron = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0xE6FFFFFF.toInt()
    }

    private fun cx(i: Int) = left + (i % board.cols + 0.5f) * cell
    private fun cy(i: Int) = top + (i / board.cols + 0.5f) * cell

    override fun draw(canvas: Canvas) {
        band.strokeWidth = cell * 0.5f
        chevron.strokeWidth = cell * 0.045f
        remaining.forEachIndexed { k, placed ->
            val colour = colours[k % colours.size]
            band.color = colour
            val path = Path()
            placed.cells.forEachIndexed { j, c -> if (j == 0) path.moveTo(cx(c), cy(c)) else path.lineTo(cx(c), cy(c)) }
            canvas.drawPath(path, band)
            // Start of the word.
            dot.color = colour or 0xFF000000.toInt()
            dot.alpha = 200
            val first = placed.cells.first()
            canvas.drawCircle(cx(first), cy(first), cell * 0.18f, dot)
            // Direction between consecutive letters.
            for (j in 0 until placed.cells.size - 1) {
                val a = placed.cells[j]
                val b = placed.cells[j + 1]
                val mx = (cx(a) + cx(b)) / 2
                val my = (cy(a) + cy(b)) / 2
                val angle = Math.toDegrees(atan2((cy(b) - cy(a)).toDouble(), (cx(b) - cx(a)).toDouble())).toFloat()
                val s = cell * 0.08f
                canvas.save()
                canvas.rotate(angle, mx, my)
                canvas.drawPath(Path().apply { moveTo(mx - s, my - s); lineTo(mx + s * 0.6f, my); lineTo(mx - s, my + s) }, chevron)
                canvas.restore()
            }
        }
    }
}
