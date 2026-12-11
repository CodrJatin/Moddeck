package dev.toolkit.features.matiks.puzzles.zip

import dev.toolkit.features.matiks.puzzle.Glyphs
import dev.toolkit.features.matiks.puzzle.GridLines
import dev.toolkit.features.matiks.puzzle.PixelImage

/** A read Zip board. Numbers are given as signatures; [ZipPuzzle] decides their values. */
class ZipBoard(
    val n: Int,
    /** Cells holding a numbered disc. */
    val numbered: List<Int>,
    /** Shape of each disc's number, same order as [numbered]. */
    val signatures: List<FloatArray>,
    /** Each disc's number split into its digits, left to right (two for 10 and up). */
    val digits: List<List<FloatArray>>,
    /** Walls: [right] between a cell and the one to its right, [down] the one below. */
    val right: BooleanArray,
    val down: BooleanArray,
    val rowLines: List<Int>,
    val colLines: List<Int>,
)

/**
 * Finds a Zip board: grey grid lines, white discs with black numbers in some cells, and
 * thick white bars (walls) along some cell edges.
 */
object ZipReader {
    fun read(image: PixelImage, top: Int = 0, bottom: Int = image.height): ZipBoard? {
        val rowCandidates = GridLines.runs(top until bottom) { y -> (0 until image.width step 3).count { x -> isLine(image.pixel(x, y)) } * 3 > image.width / 2 }
        val rowLines = GridLines.evenlySpaced(rowCandidates, minGap = 40) { it in 3..12 } ?: return null
        val n = rowLines.size - 1
        val span = rowLines.last() - rowLines.first()
        val colLines = GridLines.runs(0 until image.width) { x ->
            (rowLines.first()..rowLines.last() step 3).count { y -> isLine(image.pixel(x, y)) } * 3 > span / 2
        }.let { GridLines.withGaps(it, span.toFloat() / n) }
        if (colLines.size != n + 1) return null
        val cell = span.toFloat() / n

        fun cx(c: Int) = (colLines[c] + colLines[c + 1]) / 2
        fun cy(r: Int) = (rowLines[r] + rowLines[r + 1]) / 2

        // Discs: mostly white around the middle of the cell (the number covers the rest).
        val numbered = mutableListOf<Int>()
        val signatures = mutableListOf<FloatArray>()
        val digits = mutableListOf<List<FloatArray>>()
        val ring = (cell * 0.19f).toInt()
        for (i in 0 until n * n) {
            val x = cx(i % n); val y = cy(i / n)
            val samples = (0 until 16).map { k ->
                val a = k * Math.PI / 8
                image.pixel(x + (ring * Math.cos(a)).toInt(), y + (ring * Math.sin(a)).toInt())
            }
            if (samples.count { luma(it) > 200 } < 10) continue
            // The number fills most of the disc: look for ink just inside the disc's own edge.
            val edge = (ring until (cell * 0.45f).toInt()).firstOrNull { d -> luma(image.pixel(x, y - d)) <= 200 } ?: ring
            val reach = edge - 3
            fun ink(px: Int, py: Int): Boolean {
                val dx = px - x; val dy = py - y
                return dx * dx + dy * dy <= reach * reach && luma(image.pixel(px, py)) < 100
            }
            val sig = Glyphs.signature(image, x - reach, y - reach, x + reach, y + reach, minPixels = 20, minHeight = reach / 2, ink = ::ink)
                ?: return null
            // Digits are separated by columns without ink.
            val inkColumns = mutableListOf<IntRange>()
            var start = -1
            for (px in x - reach..x + reach + 1) {
                val hit = px <= x + reach && (y - reach..y + reach).any { py -> ink(px, py) }
                if (hit && start < 0) start = px
                if (!hit && start >= 0) { inkColumns += start until px; start = -1 }
            }
            val parts = inkColumns.mapNotNull { cols ->
                Glyphs.signature(image, cols.first, y - reach, cols.last + 1, y + reach, minPixels = 30, minHeight = reach / 2, ink = ::ink)
            }
            numbered += i
            signatures += sig
            digits += if (parts.size == 2) parts else listOf(sig)
        }
        if (numbered.size < 2) return null

        // Walls: a white bar along most of the shared edge.
        fun white(x: Int, y: Int) = luma(image.pixel(x, y)) > 200
        val along = (-cell * 0.3f).toInt()..(cell * 0.3f).toInt()
        val right = BooleanArray(n * n) { i ->
            val c = i % n
            c < n - 1 && along.count { d -> white(colLines[c + 1], cy(i / n) + d) } > along.count() * 0.7
        }
        val down = BooleanArray(n * n) { i ->
            val r = i / n
            r < n - 1 && along.count { d -> white(cx(i % n) + d, rowLines[r + 1]) } > along.count() * 0.7
        }
        return ZipBoard(n, numbered, signatures, digits, right, down, rowLines, colLines)
    }

    private fun luma(p: Int) = (((p shr 16) and 0xFF) * 3 + ((p shr 8) and 0xFF) * 6 + (p and 0xFF)) / 10
    private fun isLine(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return maxOf(r, g, b) in 80..125 && maxOf(r, g, b) - minOf(r, g, b) < 12
    }
}
