package dev.toolkit.features.matiks.puzzles.patches

import dev.toolkit.features.matiks.puzzle.Glyphs
import dev.toolkit.features.matiks.puzzle.GridLines
import dev.toolkit.features.matiks.puzzle.PixelImage

/** What shape a clue's rectangle must be. */
enum class PatchShape { TALL, WIDE, SQUARE, ANY }

class PatchClue(
    val cell: Int,
    val shape: PatchShape,
    /** Cells the rectangle covers, or null if not given. */
    val size: Int?,
    /** The clue's colour, for drawing. */
    val colour: Int,
    /** False if the number was only a loose match, so might be misread. */
    val sizeSure: Boolean = true,
    /** The tile's bounds on screen: left, top, right, bottom. */
    val tile: IntArray = IntArray(4),
)

class PatchesBoard(val n: Int, val clues: List<PatchClue>, val rowLines: List<Int>, val colLines: List<Int>)

/**
 * Finds a Patches board: grey grid lines, and in some cells a coloured tile with a white
 * number. The tile's outline gives the patch's shape: a tall tile, a wide tile, a square,
 * or a tall and a wide tile overlapped (any shape).
 */
object PatchesReader {
    fun read(image: PixelImage, top: Int = 0, bottom: Int = image.height): PatchesBoard? {
        val rowCandidates = GridLines.runs(top until bottom) { y -> (0 until image.width step 3).count { x -> isLine(image.pixel(x, y)) } * 3 > image.width / 2 }
        val rowLines = GridLines.evenlySpaced(rowCandidates, minGap = 40) { it in 3..14 } ?: return null
        val n = rowLines.size - 1
        val span = rowLines.last() - rowLines.first()
        val colLines = GridLines.runs(0 until image.width) { x ->
            (rowLines.first()..rowLines.last() step 3).count { y -> isLine(image.pixel(x, y)) } * 3 > span / 2
        }.let { GridLines.withGaps(it, span.toFloat() / n) }
        if (colLines.size != n + 1) return null

        val clues = mutableListOf<PatchClue>()
        for (i in 0 until n * n) {
            val x0 = colLines[i % n] + 6; val x1 = colLines[i % n + 1] - 6
            val y0 = rowLines[i / n] + 6; val y1 = rowLines[i / n + 1] - 6
            var minX = Int.MAX_VALUE; var maxX = -1; var minY = Int.MAX_VALUE; var maxY = -1
            var rSum = 0L; var gSum = 0L; var bSum = 0L; var count = 0
            for (y in y0 until y1) for (x in x0 until x1) {
                val p = image.pixel(x, y)
                if (!isColour(p)) continue
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
                rSum += (p shr 16) and 0xFF; gSum += (p shr 8) and 0xFF; bSum += p and 0xFF; count++
            }
            if (count < (x1 - x0) * (y1 - y0) / 10) continue
            val w = maxX - minX + 1
            val h = maxY - minY + 1
            val shape = when {
                w < h * 0.85f -> PatchShape.TALL
                h < w * 0.85f -> PatchShape.WIDE
                // A square tile fills its corners; overlapped tall and wide tiles leave them empty.
                isColour(image.pixel(minX + w / 10, minY + h / 10)) -> PatchShape.SQUARE
                else -> PatchShape.ANY
            }
            val colour = (0xFF shl 24) or ((rSum / count).toInt() shl 16) or ((gSum / count).toInt() shl 8) or (bSum / count).toInt()
            val number = number(image, minX, minY, maxX + 1, maxY + 1)
            clues += PatchClue(i, shape, number?.first, colour, sizeSure = number?.second ?: true, tile = intArrayOf(minX, minY, maxX + 1, maxY + 1))
        }
        if (clues.isEmpty()) return null
        return PatchesBoard(n, clues, rowLines, colLines)
    }

    /** Shapes of the white digits on a tile, left to right; empty if there's no number. */
    fun glyphs(image: PixelImage, left: Int, top: Int, right: Int, bottom: Int): List<FloatArray>? {
        fun ink(x: Int, y: Int) = image.pixel(x, y).let { p -> minOf((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) > 200 }
        // Digits are separated by columns with no ink.
        val columns = (left until right).map { x -> (top until bottom).any { y -> ink(x, y) } }
        val out = mutableListOf<FloatArray>()
        var start = -1
        for (k in 0..columns.size) {
            val on = k < columns.size && columns[k]
            if (on && start < 0) start = k
            if (!on && start >= 0) {
                out += Glyphs.signature(image, left + start, top, left + k, bottom, minPixels = 15, minHeight = (bottom - top) / 5, ink = ::ink) ?: return null
                start = -1
            }
        }
        return out
    }

    /**
     * The number on a tile, and whether every digit matched closely; null if there's no
     * number or a digit is unlike any known one.
     */
    private fun number(image: PixelImage, left: Int, top: Int, right: Int, bottom: Int): Pair<Int, Boolean>? {
        val glyphs = glyphs(image, left, top, right, bottom) ?: return null
        if (glyphs.isEmpty()) return null
        var value = 0
        var sure = true
        for (sig in glyphs) {
            val (digit, distance) = Glyphs.nearest(sig, DIGITS) ?: return null
            if (distance > LOOSE) return null
            if (distance > SURE) sure = false
            value = value * 10 + digit
        }
        return value to sure
    }

    /**
     * Patches' digits are bolder than Sudoku's, so the ones seen on Patches boards are
     * recorded here (see PatchesTest.printDigits); the rest fall back to Sudoku's.
     */
    val DIGITS: Map<Int, FloatArray> = Glyphs.DIGITS + mapOf(
        0 to floatArrayOf(0.00f, 0.50f, 1.00f, 0.67f, 0.07f, 0.50f, 0.94f, 0.50f, 0.81f, 0.60f, 0.88f, 0.56f, 0.00f, 0.31f, 0.90f, 1.00f, 0.50f, 0.00f, 0.25f, 1.00f, 0.94f, 0.50f, 0.00f, 0.25f, 0.95f, 0.63f, 0.88f, 0.25f, 0.69f, 0.70f, 0.06f, 0.63f, 1.00f, 0.75f, 0.15f, 0.85f),
        1 to floatArrayOf(1.00f, 1.00f, 1.00f, 1.00f, 1.00f, 0.50f, 0.50f, 0.75f, 1.00f, 1.00f, 0.00f, 0.00f, 0.50f, 1.00f, 1.00f, 0.00f, 0.00f, 0.50f, 1.00f, 1.00f, 0.00f, 0.00f, 0.50f, 1.00f, 1.00f, 0.00f, 0.00f, 0.50f, 1.00f, 1.00f, 0.00f, 0.00f, 0.50f, 1.00f, 1.00f, 0.42f),
        2 to floatArrayOf(0.17f, 0.75f, 1.00f, 0.75f, 0.07f, 0.63f, 0.69f, 0.50f, 0.81f, 0.60f, 0.00f, 0.00f, 0.00f, 0.56f, 0.70f, 0.00f, 0.00f, 0.08f, 0.92f, 0.40f, 0.00f, 0.19f, 0.81f, 0.63f, 0.00f, 0.19f, 0.94f, 0.69f, 0.00f, 0.00f, 0.75f, 1.00f, 1.00f, 1.00f, 1.00f, 0.81f),
        4 to floatArrayOf(0.00f, 0.00f, 0.60f, 0.73f, 0.00f, 0.00f, 0.15f, 0.95f, 0.20f, 0.00f, 0.00f, 0.70f, 0.65f, 0.00f, 0.00f, 0.25f, 1.00f, 0.13f, 1.00f, 0.20f, 0.81f, 0.90f, 0.50f, 1.00f, 0.60f, 0.75f, 0.75f, 0.75f, 1.00f, 0.80f, 0.00f, 0.00f, 0.00f, 1.00f, 0.20f, 0.92f),
        6 to floatArrayOf(0.00f, 0.33f, 0.87f, 1.00f, 0.40f, 0.31f, 1.00f, 0.55f, 0.50f, 0.25f, 0.81f, 0.56f, 0.25f, 0.25f, 0.00f, 1.00f, 0.92f, 1.00f, 1.00f, 0.60f, 0.94f, 0.75f, 0.00f, 0.44f, 0.90f, 0.63f, 0.81f, 0.25f, 0.50f, 0.85f, 0.06f, 0.63f, 0.95f, 0.88f, 0.25f, 0.85f),
    )

    /** Distances under which a digit counts as surely recognised, and as probably recognised. */
    private const val SURE = 0.9f
    private const val LOOSE = 2.5f

    private fun isLine(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return maxOf(r, g, b) in 48..125 && maxOf(r, g, b) - minOf(r, g, b) < 12
    }

    private fun isColour(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        // Low enough to catch the dim, see-through outer parts of the "any shape" tile.
        return maxOf(r, g, b) - minOf(r, g, b) > 25
    }
}
