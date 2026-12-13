package dev.toolkit.features.matiks.puzzle

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import dev.toolkit.features.matiks.ReadNode

/**
 * One Matiks puzzle type that Moddeck can solve.
 *
 * Matiks draws its boards as images, so a puzzle gets a screenshot and works out the
 * board from pixels. Add new puzzles to [MatiksPuzzles.all].
 */
interface MatiksPuzzle {
    /** The title Matiks shows at the top of this puzzle's screen, e.g. "PIPES". */
    val title: String

    /** Loads anything slow (like a word list) once, off the main thread, before first use. */
    fun prepare(context: Context) {}

    /** Reads the board and solves it, or returns null if the board couldn't be read. */
    fun solve(screen: PixelImage, layout: ScreenLayout): PuzzleSolution?

    /**
     * Why [solve] couldn't read this screen, when there's something the player can do about
     * it (e.g. close a bubble covering the board); shown instead of a general failure.
     */
    fun problem(screen: PixelImage, layout: ScreenLayout): String? = null

    /**
     * Whether the screen shows what's needed to solve, judging by its texts. Most boards
     * can be read any time; Flip's cards can only be read in the moment they're all face up.
     */
    fun readyToCapture(nodes: List<ReadNode>): Boolean = true

    /** What to show while waiting for [readyToCapture]. */
    val waitingMessage: String get() = "Waiting…"

    /** How long after the board appears to take the screenshot, so its entry animation is over. */
    val captureDelayMs: Long get() = 800

    /** How many screenshots to try, and how far apart, before giving up on a board. */
    val maxAttempts: Int get() = 3
    val retryDelayMs: Long get() = 1_000

    /** Whether to keep the last screenshot of a board that couldn't be read, for study. */
    val saveFailures: Boolean get() = true

    /**
     * Tries to solve from pixels alone, for boards that show what's needed before Matiks
     * reports anything on screen (Flip's first look at the cards). Called on screenshots
     * taken while the screen's texts are still empty; null if nothing is recognised.
     */
    fun solveBlind(screen: PixelImage): PuzzleSolution? = null
}

/**
 * What the screen structure says about where things are.
 *
 * [boardHint] is the board's reported position. Matiks animates its puzzle stack and this
 * position is sometimes stale, so check it before trusting it. The board always lies
 * between [playTop] (below the title) and [playBottom] (above the level bar).
 */
class ScreenLayout(
    val boardHint: Rect?,
    val playTop: Int,
    val playBottom: Int,
    /** Everything with text on screen, in screen order. Some puzzles read their board from it. */
    val nodes: List<ReadNode> = emptyList(),
    /** Every board position Matiks reports, [boardHint] first; any may be the one on screen. */
    val boardCandidates: List<Rect> = listOfNotNull(boardHint),
)

/** What gets drawn over the board once a puzzle is solved. */
interface PuzzleSolution {
    /** One line for the overlay panel, e.g. "Pipes 5×5 · turn 14 tiles". */
    val summary: String

    /** Draws the answer, in screen coordinates. */
    fun draw(canvas: Canvas)

    /** Takes in what's on screen now (e.g. Flip's matched cards); true if the drawing changed. */
    fun update(nodes: List<ReadNode>): Boolean = false
}

/**
 * ARGB pixels, row by row. Plain data so readers can be unit tested on the JVM.
 * [crop] returns a window onto the same pixels, so trying many crops costs nothing.
 */
class PixelImage private constructor(
    private val pixels: IntArray,
    val width: Int,
    val height: Int,
    private val stride: Int,
    private val offsetX: Int,
    private val offsetY: Int,
) {
    constructor(pixels: IntArray, width: Int, height: Int) : this(pixels, width, height, width, 0, 0)

    /** Pixel at ([x], [y]) in this image's coordinates; positions outside are clamped to the edge. */
    fun pixel(x: Int, y: Int): Int =
        pixels[(offsetY + y.coerceIn(0, height - 1)) * stride + offsetX + x.coerceIn(0, width - 1)]

    fun crop(left: Int, top: Int, w: Int, h: Int): PixelImage {
        val l = left.coerceIn(0, width - 1)
        val t = top.coerceIn(0, height - 1)
        return PixelImage(pixels, w.coerceAtMost(width - l), h.coerceAtMost(height - t), stride, offsetX + l, offsetY + t)
    }
}

object MatiksPuzzles {
    val all: List<MatiksPuzzle> = listOf(
        dev.toolkit.features.matiks.puzzles.pipes.PipesPuzzle,
        dev.toolkit.features.matiks.puzzles.tango.TangoPuzzle,
        dev.toolkit.features.matiks.puzzles.wend.WendPuzzle,
        dev.toolkit.features.matiks.puzzles.flow.FlowPuzzle,
        dev.toolkit.features.matiks.puzzles.queens.QueensPuzzle,
        dev.toolkit.features.matiks.puzzles.sudoku.SudokuPuzzle,
        dev.toolkit.features.matiks.puzzles.zip.ZipPuzzle,
        dev.toolkit.features.matiks.puzzles.patches.PatchesPuzzle,
        dev.toolkit.features.matiks.puzzles.flip.FlipPuzzle,
    )

    fun forTitle(title: String): MatiksPuzzle? = all.firstOrNull { it.title.equals(title, ignoreCase = true) }
}
