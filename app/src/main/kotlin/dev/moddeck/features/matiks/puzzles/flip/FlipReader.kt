package dev.moddeck.features.matiks.puzzles.flip

import dev.moddeck.features.matiks.puzzle.PixelImage
import kotlin.math.abs

/** Flip's cards as seen in the moment they're all face up. */
class FlipBoard(
    val rows: Int,
    val cols: Int,
    /** Each card's bounds: left, top, right, bottom; row by row. */
    val cards: List<IntArray>,
    /** For each card, the index of the card with the same face. */
    val partner: IntArray,
)

/**
 * Reads a Flip board while its cards are face up and pairs cards with the same face.
 * Cards are rounded squares on the dark background, so they show up as runs of non-dark
 * columns and rows; each face is boiled down to a small colour picture, and cards pair with
 * the one whose picture is closest.
 */
object FlipReader {
    private const val GRID = 10

    /** Reads the board; [rows] and [cols] are found from the pixels when not given. */
    fun read(image: PixelImage, rows: Int?, cols: Int?, top: Int, bottom: Int): FlipBoard? {
        val height = bottom - top
        // Card columns: x where a good part of the play area is card. Card rows likewise, inside those columns.
        val xs = spans(0 until image.width) { x -> (top until bottom step 4).count { y -> isCard(image.pixel(x, y)) } * 4 > height / 4 }
        val colSpans = evenRuns(xs, cols) ?: return null
        val left = colSpans.first().first; val right = colSpans.last().last
        val ys = spans(top until bottom) { y -> (left..right step 4).count { x -> isCard(image.pixel(x, y)) } * 4 > (right - left) / 2 }
        val rowSpans = evenRuns(ys, rows) ?: return null
        if (rowSpans.size * colSpans.size % 2 != 0) return null

        val cards = rowSpans.flatMap { r -> colSpans.map { c -> intArrayOf(c.first, r.first, c.last + 1, r.last + 1) } }
        val pictures = cards.map { picture(image, it) }
        // Pair greedily, closest pairs first; every card must end up with a partner.
        val pairs = mutableListOf<Triple<Float, Int, Int>>()
        for (a in cards.indices) for (b in a + 1 until cards.size) pairs += Triple(distance(pictures[a], pictures[b]), a, b)
        pairs.sortBy { it.first }
        val partner = IntArray(cards.size) { -1 }
        var worst = 0f
        for ((d, a, b) in pairs) {
            if (partner[a] >= 0 || partner[b] >= 0) continue
            partner[a] = b; partner[b] = a
            worst = maxOf(worst, d)
        }
        if (partner.any { it < 0 }) return null
        // Each card's partner must be clearly its closest match; face-down or half-turned
        // cards all look alike, so they fail this.
        for (a in cards.indices) {
            val own = distance(pictures[a], pictures[partner[a]])
            val next = cards.indices.filter { it != a && it != partner[a] }.minOf { distance(pictures[a], pictures[it]) }
            if (own * 2 > next) return null
        }
        return FlipBoard(rowSpans.size, colSpans.size, cards, partner)
    }

    /** Average colours over a GRID×GRID grid of the card's middle. */
    private fun picture(image: PixelImage, card: IntArray): FloatArray {
        val (l, t, r, b) = card.toList()
        val inset = (r - l) / 8
        val w = r - l - 2 * inset; val h = b - t - 2 * inset
        val out = FloatArray(GRID * GRID * 3)
        for (gy in 0 until GRID) for (gx in 0 until GRID) {
            var rs = 0; var gs = 0; var bs = 0; var n = 0
            for (y in t + inset + gy * h / GRID until t + inset + (gy + 1) * h / GRID step 2)
                for (x in l + inset + gx * w / GRID until l + inset + (gx + 1) * w / GRID step 2) {
                    val p = image.pixel(x, y)
                    rs += (p shr 16) and 0xFF; gs += (p shr 8) and 0xFF; bs += p and 0xFF; n++
                }
            val k = (gy * GRID + gx) * 3
            if (n > 0) { out[k] = rs.toFloat() / n; out[k + 1] = gs.toFloat() / n; out[k + 2] = bs.toFloat() / n }
        }
        return out
    }

    private fun distance(a: FloatArray, b: FloatArray): Float {
        var d = 0f
        for (k in a.indices) d += abs(a[k] - b[k])
        return d / a.size
    }

    /** Ranges of positions passing [hit]. */
    private fun spans(range: IntRange, hit: (Int) -> Boolean): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var start = -1
        for (v in range.first..range.last + 1) {
            val h = v <= range.last && hit(v)
            if (h && start < 0) start = v
            if (!h && start >= 0) { out += start until v; start = -1 }
        }
        return out
    }

    /**
     * [count] neighbouring runs of about the same size (the cards), from runs that may include
     * other things. All are given the typical size, from where each starts: a card's darker
     * edge can cut one run short, and cards must be cropped alike to be compared.
     */
    private fun evenRuns(runs: List<IntRange>, count: Int?): List<IntRange>? {
        val sized = runs.filter { it.count() > 20 }
        val counts = count?.let { listOf(it) } ?: (sized.size downTo 2).toList()
        for (n in counts) for (start in 0..sized.size - n) {
            val group = sized.subList(start, start + n)
            val size = group.map { it.count() }.sorted()[n / 2]
            if (group.all { abs(it.count() - size) <= size / 6 }) return group.map { it.first until it.first + size }
        }
        return null
    }

    /** Anything clearly lighter or more colourful than the dark background. */
    private fun isCard(p: Int): Boolean {
        val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
        return maxOf(r, g, b) > 50
    }

}
