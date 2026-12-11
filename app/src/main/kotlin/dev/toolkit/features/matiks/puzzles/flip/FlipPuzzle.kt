package dev.toolkit.features.matiks.puzzles.flip

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import dev.toolkit.features.matiks.ReadNode
import dev.toolkit.features.matiks.puzzle.MatiksPuzzle
import dev.toolkit.features.matiks.puzzle.PixelImage
import dev.toolkit.features.matiks.puzzle.PuzzleSolution
import dev.toolkit.features.matiks.puzzle.ScreenLayout

/**
 * Flip (memory): all cards show for a moment, then turn face down; match the pairs.
 * The cards are captured in that moment and their faces drawn back over them.
 */
object FlipPuzzle : MatiksPuzzle {
    override val title = "FLIP"

    /** How Matiks describes each card, e.g. "Flip, 6 by 6, 0 of 18 pairs matched. Card 7 revealed". */
    private val CARD = Regex("""^Flip, (\d+) by (\d+), (\d+) of (\d+) pairs matched\. Card (\d+) (\w+)$""")

    /**
     * Worth capturing while no pair is matched yet. Matiks doesn't reliably report the cards
     * while they're face up, so screenshots are taken quickly until one shows all the faces.
     */
    override fun readyToCapture(nodes: List<ReadNode>): Boolean =
        nodes.mapNotNull { CARD.matchEntire(it.text) }.let { cards -> cards.isNotEmpty() && cards[0].groupValues[3] == "0" }

    override val waitingMessage = "Missed the cards. Start a new Flip board to catch them."

    override val captureDelayMs = 0L
    override val maxAttempts = 12
    override val retryDelayMs = 350L
    // Missing the reveal is normal; those screenshots show only face-down cards.
    override val saveFailures = false

    override fun solveBlind(screen: PixelImage): PuzzleSolution? =
        FlipReader.read(screen, rows = null, cols = null, top = 0, bottom = screen.height)?.let { FlipSolution(it, screen) }

    override fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution? {
        val first = layout.nodes.firstNotNullOfOrNull { CARD.matchEntire(it.text) } ?: return null
        val rows = first.groupValues[1].toInt()
        val cols = first.groupValues[2].toInt()
        val board = FlipReader.read(screen, rows, cols, layout.playTop, layout.playBottom) ?: return null
        return FlipSolution(board, screen)
    }
}

/**
 * Draws each card as it looked face up, over the card, until its pair is matched; matched
 * cards are left alone so it's clear which are done.
 */
class FlipSolution(private val board: FlipBoard, screen: PixelImage) : PuzzleSolution {
    override val summary = "Flip ${board.cols}×${board.rows} · ${board.cards.size / 2} pairs"

    private val faces: List<Bitmap> = board.cards.map { (l, t, r, b) ->
        val w = r - l; val h = b - t
        val pixels = IntArray(w * h) { k -> screen.pixel(l + k % w, t + k / w) }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Cards Matiks reports as matched. */
    private var matched = BooleanArray(board.cards.size)

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val NUMBER = Regex("""Card (\d+) matched$""")

    /**
     * Finds matched cards from Matiks' card texts ("… Card 7 matched"). A text can be tied to
     * a card by where it sits or by its number (cards count row by row from 1); whichever
     * gives whole pairs, as paired when the cards were read, is used. Matched stays matched.
     */
    override fun update(nodes: List<ReadNode>): Boolean {
        val byPlace = BooleanArray(board.cards.size)
        val byNumber = BooleanArray(board.cards.size)
        for (node in nodes) {
            if (!node.text.startsWith("Flip, ") || !node.text.endsWith(" matched")) continue
            val x = node.bounds.centerX(); val y = node.bounds.centerY()
            val place = board.cards.indexOfFirst { (l, t, r, b) -> x in l until r && y in t until b }
            if (place >= 0) byPlace[place] = true
            val number = (NUMBER.find(node.text)?.groupValues?.get(1)?.toInt() ?: 0) - 1
            if (number in byNumber.indices) byNumber[number] = true
        }
        fun wholePairs(set: BooleanArray) = set.indices.count { set[it] && set[board.partner[it]] }
        if (!byPlace.contentEquals(byNumber)) {
            android.util.Log.d("ToolkitMatiks", "flip: place and number disagree; pairs by place ${wholePairs(byPlace)}, by number ${wholePairs(byNumber)}")
        }
        val now = if (wholePairs(byNumber) > wholePairs(byPlace)) byNumber else byPlace
        var changed = false
        for (i in now.indices) {
            // A card shown matched takes its pair with it: the two always go together.
            if (now[i] && now[board.partner[i]] && !matched[i]) { matched[i] = true; changed = true }
        }
        return changed
    }

    override fun draw(canvas: Canvas) {
        board.cards.forEachIndexed { i, (l, t, r, b) ->
            if (!matched[i]) canvas.drawBitmap(faces[i], null, RectF(l.toFloat(), t.toFloat(), r.toFloat(), b.toFloat()), paint)
        }
    }
}
