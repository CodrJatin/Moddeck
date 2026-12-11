package dev.toolkit.features.matiks.puzzles.zip

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import dev.toolkit.features.matiks.puzzle.Glyphs
import dev.toolkit.features.matiks.puzzle.MatiksPuzzle
import dev.toolkit.features.matiks.puzzle.PixelImage
import dev.toolkit.features.matiks.puzzle.PuzzleSolution
import dev.toolkit.features.matiks.puzzle.ScreenLayout

object ZipPuzzle : MatiksPuzzle {
    override val title = "ZIP"

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val board = ZipReader.read(screen, layout.playTop, layout.playBottom) ?: return null
        for (numbers in numberings(board)) {
            val result = ZipSolver.solve(board.n, numbers, board.right, board.down) ?: continue
            return ZipSolution(board, result)
        }
        return null
    }

    /** Distance under which a disc counts as recognised. */
    private const val SURE = 0.6f

    /**
     * Possible values for the discs. They hold 1..k, each once. Discs that clearly match a
     * known number get it; the rest share the values left over, in every order (the wrong
     * orders have no path, so the solver rules them out).
     */
    fun numberings(board: ZipBoard): Sequence<IntArray> = sequence {
        val k = board.numbered.size
        val value = IntArray(k)
        val taken = mutableSetOf<Int>()
        board.digits.forEachIndexed { d, glyphs ->
            val read = glyphs.map { digit(it) ?: return@forEachIndexed }.fold(0) { acc, v -> acc * 10 + v }
            if (read in 1..k && taken.add(read)) value[d] = read
        }
        val unknown = (0 until k).filter { value[it] == 0 }
        val left = (1..k).filter { it !in taken }
        if (unknown.size > 5) return@sequence  // too many orders to try
        // What can still be read of an unread number: how many digits, and any clear digit.
        // A wrong order can have a path too, so every bit of this matters.
        val known = unknown.map { d -> board.digits[d].map { digit(it) } }
        fun fits(j: Int, v: Int): Boolean {
            val text = v.toString()
            return text.length == known[j].size && known[j].withIndex().all { (i, g) -> g == null || text[i] - '0' == g }
        }
        for (order in permutations(left)) {
            if (unknown.indices.any { j -> !fits(j, order[j]) }) continue
            unknown.forEachIndexed { j, d -> value[d] = order[j] }
            yield(IntArray(board.n * board.n).also { cells -> board.numbered.forEachIndexed { d, cell -> cells[cell] = value[d] } })
        }
    }

    /** The digit [sig] shows, if it's clearly one of them: close to it, or much closer than to any other. */
    private fun digit(sig: FloatArray): Int? {
        val ranked = (TEMPLATES + (0 to ZERO)).map { (v, t) -> v to Glyphs.distance(sig, t) }.sortedBy { it.second }
        val (best, distance) = ranked[0]
        return best.takeIf { distance < SURE || (distance < 4 * SURE && ranked[1].second > 4 * distance) }
    }

    private val ZERO = dev.toolkit.features.matiks.puzzles.patches.PatchesReader.DIGITS.getValue(0)

    private fun permutations(items: List<Int>): Sequence<List<Int>> = sequence {
        if (items.size <= 1) { yield(items); return@sequence }
        for (i in items.indices) for (rest in permutations(items.filterIndexed { j, _ -> j != i })) yield(listOf(items[i]) + rest)
    }

    /**
     * Recorded from Matiks' discs (see ZipTest.printTemplates). 8 and 9 haven't been seen on
     * a Zip board yet; Sudoku's digits are the same font, so those are used.
     */
    val TEMPLATES: Map<Int, FloatArray> = mapOf(
        1 to floatArrayOf(1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 0.40f, 0.40f, 0.80f, 1.00f, 1.00f, 0.00f, 0.00f, 0.67f, 1.00f, 1.00f, 0.00f, 0.00f, 0.67f, 1.00f, 1.00f, 0.00f, 0.00f, 0.67f, 1.00f, 1.00f, 0.00f, 0.00f, 0.67f, 1.00f, 1.00f, 0.00f, 0.00f, 0.67f, 1.00f, 1.00f, 0.41f),
        2 to floatArrayOf(0.36f, 0.90f, 1.00f, 0.83f, 0.10f, 0.56f, 0.57f, 0.23f, 0.83f, 0.60f, 0.00f, 0.00f, 0.00f, 0.70f, 0.63f, 0.00f, 0.00f, 0.28f, 0.97f, 0.25f, 0.00f, 0.20f, 0.97f, 0.40f, 0.00f, 0.20f, 0.90f, 0.67f, 0.20f, 0.20f, 0.80f, 1.00f, 1.00f, 1.00f, 1.00f, 0.78f),
        3 to floatArrayOf(0.80f, 1.00f, 1.00f, 1.00f, 0.83f, 0.32f, 0.40f, 0.48f, 1.00f, 0.50f, 0.00f, 0.03f, 0.76f, 0.70f, 0.00f, 0.00f, 0.33f, 1.00f, 0.97f, 0.47f, 0.00f, 0.00f, 0.00f, 0.47f, 0.97f, 0.36f, 0.17f, 0.00f, 0.57f, 0.93f, 0.67f, 0.94f, 1.00f, 0.92f, 0.33f, 0.76f),
        4 to floatArrayOf(0.00f, 0.00f, 0.60f, 0.63f, 0.00f, 0.00f, 0.14f, 0.94f, 0.11f, 0.00f, 0.00f, 0.66f, 0.57f, 0.00f, 0.00f, 0.31f, 0.93f, 0.07f, 0.83f, 0.12f, 0.90f, 0.91f, 0.80f, 1.00f, 0.83f, 0.60f, 0.60f, 0.60f, 1.00f, 0.66f, 0.00f, 0.00f, 0.00f, 1.00f, 0.14f, 0.92f),
        5 to floatArrayOf(0.20f, 1.00f, 1.00f, 1.00f, 0.67f, 0.32f, 1.00f, 0.40f, 0.40f, 0.27f, 0.40f, 0.87f, 0.20f, 0.03f, 0.00f, 0.50f, 1.00f, 1.00f, 0.97f, 0.50f, 0.00f, 0.00f, 0.00f, 0.43f, 0.97f, 0.36f, 0.17f, 0.00f, 0.57f, 0.93f, 0.67f, 0.94f, 1.00f, 0.92f, 0.33f, 0.76f),
        6 to floatArrayOf(0.00f, 0.57f, 0.97f, 1.00f, 0.53f, 0.43f, 0.97f, 0.33f, 0.23f, 0.20f, 0.80f, 0.50f, 0.23f, 0.17f, 0.00f, 0.97f, 0.92f, 0.83f, 0.97f, 0.56f, 0.90f, 0.60f, 0.00f, 0.40f, 1.00f, 0.67f, 0.70f, 0.03f, 0.57f, 0.93f, 0.14f, 0.78f, 1.00f, 0.92f, 0.31f, 0.81f),
        7 to floatArrayOf(1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 0.70f, 0.40f, 0.73f, 0.87f, 0.60f, 0.30f, 0.00f, 0.87f, 0.53f, 0.00f, 0.00f, 0.25f, 1.00f, 0.17f, 0.00f, 0.00f, 0.67f, 0.77f, 0.00f, 0.00f, 0.07f, 0.97f, 0.40f, 0.00f, 0.00f, 0.42f, 0.94f, 0.06f, 0.00f, 0.78f),
        8 to Glyphs.DIGITS.getValue(8),
        9 to Glyphs.DIGITS.getValue(9),
    )
}

/** Draws the path through the cell centres, from 1 to the last number. */
class ZipSolution(private val board: ZipBoard, private val result: ZipSolver.Result) : PuzzleSolution {
    override val summary: String = "Zip ${board.n}×${board.n} · ${board.numbered.size} numbers"

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = 0x9900E5FF.toInt()
    }

    override fun draw(canvas: Canvas) {
        val n = board.n
        fun x(i: Int) = (board.colLines[i % n] + board.colLines[i % n + 1]) / 2f
        fun y(i: Int) = (board.rowLines[i / n] + board.rowLines[i / n + 1]) / 2f
        paint.strokeWidth = (board.colLines[1] - board.colLines[0]) * 0.22f
        val path = Path()
        result.path.forEachIndexed { k, i -> if (k == 0) path.moveTo(x(i), y(i)) else path.lineTo(x(i), y(i)) }
        canvas.drawPath(path, paint)
    }
}
