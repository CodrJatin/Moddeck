package dev.toolkit.features.matiks

import android.content.Context
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import dev.toolkit.features.matiks.puzzle.PuzzleSolution

/**
 * Draws over Matiks: a full-screen pass-through layer with puzzle solutions, and the
 * three-dot menu ([MatiksControls]) under Matiks' hint button.
 */
class ReaderOverlay(
    private val context: Context,
    private val onRescan: () -> Unit,
    private val onDump: () -> Unit,
) {
    /** Show solutions as soon as they're found; otherwise only after Solve is tapped. */
    private var autoSolve = MatiksFeature.isAutoSolve(context)
    /** Solve was tapped: show the next solution found, once. */
    private var solveRequested = false
    /** The board the current solution is for, when it can be told apart from others. */
    private var currentBoard: String? = null
    /** The board Solve revealed; its later solutions (Wend's found words) show too. */
    private var revealedBoard: String? = null

    private val wm = context.getSystemService(WindowManager::class.java)
    private val layer = DrawLayer(context)

    private val controls = MatiksControls(
        context,
        onSolve = {
            solveRequested = true
            // Solve on a board already showing its answer reads it again, in case it was misread.
            if (layer.solution != null && !layer.revealed) revealRequested() else onRescan()
        },
        onAutoSolve = { on -> MatiksFeature.setAutoSolve(context, on) },
        onDump = { onDump() },
    ).apply { setAutoSolve(autoSolve) }

    // Auto solve can also be switched from the edge panel; follow it from either place.
    private val autoSolveListener = MatiksFeature.onAutoSolveChanged(context) { on ->
        if (on == autoSolve) return@onAutoSolveChanged
        autoSolve = on
        controls.setAutoSolve(on)
        if (on && layer.solution != null) reveal()
        if (!on) { forgetSolve(); layer.revealed = false; layer.invalidate() }
    }

    private val layerParams = WindowManager.LayoutParams(
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.MATCH_PARENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    var isShown = false
        private set

    fun show() {
        if (isShown) return
        wm.addView(layer, layerParams)
        isShown = true
    }

    fun hide() {
        if (!isShown) return
        controls.hide()
        runCatching { wm.removeView(layer) }
        isShown = false
    }

    /** Hides everything without removing it, e.g. while taking a screenshot. */
    fun setVisible(visible: Boolean) {
        layer.visibility = if (visible) View.VISIBLE else View.INVISIBLE
        controls.setVisible(visible)
    }

    /**
     * While a board is captured: hides the solution, and the menu if it's open (it may lie
     * over the board). The three-dot button stays; it's off the board, and hiding it for
     * every screenshot made it blink.
     */
    fun setCaptureMode(capturing: Boolean) {
        layer.visibility = if (capturing) View.INVISIBLE else View.VISIBLE
        controls.setMenuVisible(!capturing)
    }

    private var hintMissingSince = 0L

    /**
     * Shows the three-dot menu button under Matiks' hint button. Matiks drops its hint
     * button for a moment while animating, so the button is only removed once the hint
     * has been gone for a while.
     */
    fun showControls(hint: android.graphics.Rect?) {
        val now = android.os.SystemClock.uptimeMillis()
        if (hint != null) {
            hintMissingSince = 0L
            controls.show(hint)
            return
        }
        if (hintMissingSince == 0L) hintMissingSince = now
        if (now - hintMissingSince > 1_200) controls.hide()
    }

    /** A different board is up, or none: wait for Solve again unless solving automatically. */
    fun newBoard() = forgetSolve()

    private fun forgetSolve() {
        solveRequested = false
        revealedBoard = null
    }

    /** Shows the solution because Solve was tapped: for this board only. */
    private fun revealRequested() {
        solveRequested = false
        revealedBoard = currentBoard
        reveal()
    }

    private fun reveal() {
        layer.revealed = true
        layer.invalidate()
        layer.solution?.let { controls.setStatus(it.summary) }
    }

    /** Where the three-dot button is on screen, if shown. */
    fun controlsBounds(): android.graphics.Rect? = controls.buttonBounds()

    /** One line of status, shown at the top of the menu. */
    fun setStatus(text: String) = controls.setStatus(text)

    /** Lets the solution follow what's on screen, e.g. Flip's matched cards. */
    fun updateNodes(nodes: List<ReadNode>) {
        lastNodes = nodes
        if (layer.solution?.update(nodes) == true) layer.invalidate()
    }

    private var lastNodes: List<ReadNode> = emptyList()

    /**
     * Shows [solution] if solving automatically or Solve asked for it. [board] names the board
     * it's for; null when the screen doesn't say, so a Solve tap never carries over to it.
     */
    fun showSolution(solution: PuzzleSolution, board: String?) {
        solution.update(lastNodes)
        layer.solution = solution
        currentBoard = board
        if (autoSolve) reveal()
        else if (solveRequested) revealRequested()
        else if (board != null && board == revealedBoard) reveal()
        else {
            layer.revealed = false
            layer.invalidate()
            controls.setStatus("Solved · tap Solve to show")
        }
    }

    fun clearSolution() {
        layer.solution = null
        layer.revealed = false
        layer.invalidate()
    }

    fun showInfo(message: String) = controls.setStatus(message)

    private class DrawLayer(context: Context) : View(context) {
        var solution: PuzzleSolution? = null
        var revealed = false
        private val location = IntArray(2)

        override fun onDraw(canvas: Canvas) {
            // Everything is in screen coordinates; shift into this window's.
            getLocationOnScreen(location)
            canvas.translate(-location[0].toFloat(), -location[1].toFloat())
            if (revealed) solution?.draw(canvas)
        }
    }
}
