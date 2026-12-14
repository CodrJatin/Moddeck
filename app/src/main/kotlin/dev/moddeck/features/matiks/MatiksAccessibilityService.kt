package dev.moddeck.features.matiks

import dev.moddeck.core.pause.AccessibilityPause
import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import dev.moddeck.features.matiks.puzzle.MatiksPuzzle
import dev.moddeck.features.matiks.puzzle.MatiksPuzzles
import dev.moddeck.features.matiks.puzzle.PixelImage
import dev.moddeck.features.matiks.puzzle.ScreenLayout
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/**
 * Watches Matiks, recognises puzzle screens, solves them from a screenshot of the board
 * and draws the answer with [ReaderOverlay].
 *
 * Its config (res/xml/matiks_accessibility.xml) limits events to the Matiks package,
 * so this service never sees other apps' content.
 */
class MatiksAccessibilityService : AccessibilityService() {
    companion object {
        private const val TAG = "ModdeckMatiks"
        /** The menu button's width when there's no hint button to match, in dp. */
        private const val HINT_SIZE_DP = 44
        /** Screenshots taken while watching an empty screen, and how far apart (Android allows about three a second). */
        private const val BLIND_SHOTS = 25
        private const val BLIND_INTERVAL_MS = 350L
        /** How long a solution found that way waits for its puzzle to be recognised. */
        private const val BLIND_KEEP_MS = 20_000L
        /** Level counters at the bottom of a puzzle, e.g. "Level 7", "M7", "5 / 20", "/ 20". */
        private val LEVEL_TEXT = Regex("""^(Level \d+|M?\d+|\d+ / \d+|/ \d+)$""")

        @Volatile
        var running = false
            private set
    }

    private val handler = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var overlay: ReaderOverlay
    private var readPending = false
    private var lastSummary = ""
    private var misses = 0

    /** Identifies the puzzle and level on screen; a new key means solve again. */
    private var puzzleKey: String? = null
    /** Key of a board seen but not yet ready to capture (Flip before its cards show). */
    private var waitingKey: String? = null
    private var attempts = 0
    /** Counts capture runs; a run stops once a newer one starts (a rescan, a new board). */
    private var captureRun = 0
    /** Puzzle and level last seen, to tell a new board from a changed one (Wend's found words). */
    private var lastBoard: String? = null
    /** The last [puzzleKey] seen; unlike it, kept through a rescan. */
    private var lastKey: String? = null

    /** Watching an empty screen with screenshots; see [MatiksPuzzle.solveBlind]. */
    private var blindShots = -1
    private var blindFound: Pair<String, dev.moddeck.features.matiks.puzzle.PuzzleSolution>? = null
    private var blindFoundAt = 0L
    /** When the last screenshot was asked for; Android refuses ones closer than [BLIND_INTERVAL_MS]. */
    private var lastShotAt = 0L

    private val read = Runnable {
        readPending = false
        readScreen()
    }

    // Matiks events stop when it leaves the foreground, so check while the overlay is up.
    private val foregroundCheck = object : Runnable {
        override fun run() {
            if (!overlay.isShown) return
            if (rootInActiveWindow?.packageName == MatiksFeature.PACKAGE) {
                misses = 0
            } else if (++misses >= 2) {
                overlay.hide()
                puzzleKey = null
                captureRun++
                return
            }
            handler.postDelayed(this, 1_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        AccessibilityPause.attach(this)
        overlay = ReaderOverlay(this, onRescan = ::rescan, onDump = ::dump)
        // Load word lists and the like in the background so the first solve doesn't wait.
        worker.execute { MatiksPuzzles.all.forEach { p -> runCatching { p.prepare(this) }.onFailure { Log.e(TAG, "prepare ${p.title}", it) } } }
        scheduleRead()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName != MatiksFeature.PACKAGE) return
        scheduleRead()
    }

    /** Throttles reads: Matiks animates constantly and sends many content events. */
    private fun scheduleRead() {
        if (readPending) return
        readPending = true
        handler.postDelayed(read, 250)
    }

    private fun readScreen() {
        val root = rootInActiveWindow ?: return
        if (root.packageName != MatiksFeature.PACKAGE) return
        if (!overlay.isShown) {
            overlay.show()
            misses = 0
            handler.removeCallbacks(foregroundCheck)
            handler.postDelayed(foregroundCheck, 1_000)
        }
        val nodes = ScreenReader.collect(root)
        overlay.updateNodes(nodes)
        // Matiks sometimes shows a board before reporting anything about it.
        if (nodes.isEmpty()) watchBlind()
        val summary = nodes.joinToString(" | ") { it.text }
        if (summary != lastSummary) {
            lastSummary = summary
            Log.d(TAG, "read ${nodes.size}: $summary")
        }

        val titleNode = nodes.firstOrNull { MatiksPuzzles.forTitle(it.text) != null }
        val puzzle = titleNode?.let { MatiksPuzzles.forTitle(it.text) }
        // Any screen with a hint button gets the menu, so new puzzles can be dumped too.
        overlay.showControls(hintButton(nodes, titleNode.takeIf { puzzle != null }))
        if (puzzle == null) {
            if (puzzleKey != null) {
                puzzleKey = null
                captureRun++
                // Leaving the play screen ends any Solve request.
                lastBoard = null
                lastKey = null
                overlay.newBoard()
                overlay.clearSolution()
                overlay.setStatus("Open a puzzle")
            }
            return
        }
        val screenHeight = resources.displayMetrics.heightPixels
        val levelNodes = nodes.filter { LEVEL_TEXT.matches(it.text) && it.bounds.top > screenHeight / 2 }
        val layout = ScreenLayout(
            boardHint = ScreenReader.largestBounds(root, "TextureView"),
            boardCandidates = ScreenReader.allBounds(root, "TextureView"),
            playTop = titleNode.bounds.bottom,
            playBottom = levelNodes.minOfOrNull { it.bounds.top } ?: screenHeight,
            nodes = nodes,
        )
        // The level counter changes with every new board; the reported board position can't be trusted to.
        // Found words (Wend) change the answer to show, so they count as a new state too.
        val key = puzzle.title + "|" + levelNodes.joinToString(" ") { it.text } + "|" +
            nodes.filter { it.text.startsWith("Completed") }.joinToString(" ") { it.text }
        if (key == puzzleKey) return
        val board = puzzle.title + "|" + levelNodes.joinToString(" ") { it.text }
        // Without a level counter there's no telling boards apart: treat every change as a new one.
        val knownBoard = board.takeIf { levelNodes.isNotEmpty() }
        // A rescan (Solve) reads the same key again; that's still the same board.
        if (board != lastBoard || (knownBoard == null && key != lastKey)) {
            lastBoard = board
            overlay.newBoard()
        }
        lastKey = key
        if (!puzzle.readyToCapture(nodes)) {
            // Keep checking; the key is only taken once the board can be read.
            if (waitingKey != key) {
                waitingKey = key
                overlay.clearSolution()
                overlay.setStatus(puzzle.waitingMessage)
            }
            return
        }
        waitingKey = null
        puzzleKey = key
        attempts = 0
        val early = blindFound
        if (early != null && early.first == puzzle.title && System.currentTimeMillis() - blindFoundAt < BLIND_KEEP_MS) {
            blindFound = null
            Log.d(TAG, "using early capture: ${early.second.summary}")
            overlay.showSolution(early.second, knownBoard)
            return
        }
        overlay.clearSolution()
        overlay.setStatus("Reading ${puzzle.title.lowercase()}…")
        // Give the board's entry animation time to finish before capturing it.
        val run = ++captureRun
        handler.postDelayed({ capture(puzzle, layout, knownBoard, run) }, puzzle.captureDelayMs)
    }

    /**
     * Where Matiks' hint button is; the menu button goes under it. Only a real hint button
     * counts: fully on screen, near the top, square and button-sized. Matiks keeps other
     * screens alive behind the current one, and their nodes can still claim to be visible.
     * Without one, on a puzzle's play screen (its title in the top bar, not the big title of
     * its intro page), a button of the standard size goes at the right end of the title row.
     */
    private fun hintButton(nodes: List<ReadNode>, title: ReadNode?): android.graphics.Rect? {
        val metrics = resources.displayMetrics
        val d = metrics.density
        val screen = android.graphics.Rect(0, 0, metrics.widthPixels, metrics.heightPixels)
        nodes.firstOrNull { node ->
            val r = node.bounds
            node.text.startsWith("Get a hint") &&
                screen.contains(r) &&
                r.centerY() < screen.height() * 0.4f &&
                r.width() in (32 * d).toInt()..(80 * d).toInt() &&
                r.height() in (r.width() * 0.7f).toInt()..(r.width() * 1.4f).toInt()
        }?.let { return it.bounds }
        title ?: return null
        if (title.bounds.centerY() > screen.height() * 0.2f || title.bounds.height() > 48 * d) return null
        val size = (HINT_SIZE_DP * d).toInt()
        val right = screen.width() - (16 * d).toInt()
        return android.graphics.Rect(right - size, title.bounds.centerY() - size / 2, right, title.bounds.centerY() + size / 2)
    }

    private fun rescan() {
        captureRun++
        puzzleKey = null
        captureRun++
        scheduleRead()
    }

    /** Screenshots the screen without the overlay on it, then solves it off the main thread. */
    private fun capture(puzzle: MatiksPuzzle, layout: ScreenLayout, board: String?, run: Int) {
        if (run != captureRun) return
        attempts++
        // The board is recognised, so the empty-screen watch is done; its shots would crowd this one out.
        stopBlind()
        overlay.setCaptureMode(true)
        val wait = maxOf(150L, lastShotAt + BLIND_INTERVAL_MS - SystemClock.uptimeMillis())
        handler.postDelayed({
            if (run != captureRun) { overlay.setCaptureMode(false); return@postDelayed }
            lastShotAt = SystemClock.uptimeMillis()
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    // The service may have been switched off while the screenshot was taken.
                    if (worker.isShutdown) return result.hardwareBuffer.close()
                    overlay.setCaptureMode(false)
                    val image = toPixels(result)
                    if (image == null) {
                        retry(puzzle, layout, board, run, "Couldn't capture the screen")
                        return
                    }
                    worker.execute {
                        val started = System.currentTimeMillis()
                        val solution = runCatching { puzzle.solve(image, layout) }
                            .onFailure { Log.e(TAG, "solver crashed", it) }
                            .getOrNull()
                        val problem = if (solution == null) runCatching { puzzle.problem(image, layout) }.getOrNull() else null
                        val took = System.currentTimeMillis() - started
                        handler.post {
                            if (run != captureRun) return@post
                            if (solution != null) {
                                Log.d(TAG, "solved in ${took}ms: ${solution.summary}")
                                overlay.showSolution(solution, board)
                            } else {
                                if (attempts >= puzzle.maxAttempts && puzzle.saveFailures) worker.execute { saveFailure(image, layout) }
                                retry(puzzle, layout, board, run, problem ?: "Couldn't read this board")
                            }
                        }
                    }
                }

                override fun onFailure(errorCode: Int) {
                    overlay.setCaptureMode(false)
                    retry(puzzle, layout, board, run, "Screenshot failed ($errorCode)")
                }
            })
        }, wait)
    }

    private fun retry(puzzle: MatiksPuzzle, layout: ScreenLayout, board: String?, run: Int, reason: String) {
        Log.w(TAG, "$reason (attempt $attempts)")
        if (attempts < puzzle.maxAttempts) {
            overlay.setStatus("$reason, retrying…")
            handler.postDelayed({ capture(puzzle, layout, board, run) }, puzzle.retryDelayMs)
        } else {
            overlay.setStatus("$reason. Tap Solve to try again.")
        }
    }

    /** Starts screenshotting an empty screen, unless that's already running. */
    private fun watchBlind() {
        if (blindShots >= 0) return
        blindShots = 0
        handler.post(blindStep)
    }

    private fun stopBlind() {
        blindShots = -1
        handler.removeCallbacks(blindStep)
    }

    private val blindStep: Runnable = object : Runnable {
        override fun run() {
            if (blindShots < 0) return
            if (blindShots >= BLIND_SHOTS) { blindShots = -1; return }
            blindShots++
            lastShotAt = SystemClock.uptimeMillis()
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    if (worker.isShutdown) return result.hardwareBuffer.close()
                    val image = toPixels(result) ?: return next()
                    worker.execute {
                        val found = MatiksPuzzles.all.firstNotNullOfOrNull { p ->
                            runCatching { p.solveBlind(image) }.getOrNull()?.let { p.title to it }
                        }
                        handler.post {
                            if (found == null) return@post next()
                            Log.d(TAG, "caught early: ${found.second.summary}")
                            blindFound = found
                            blindFoundAt = System.currentTimeMillis()
                            blindShots = -1
                            // The puzzle may already be recognised and waiting; let it pick this up.
                            puzzleKey = null
                            captureRun++
                            scheduleRead()
                        }
                    }
                }

                override fun onFailure(errorCode: Int) = next()
            })
        }

        // Stopped (a capture took over) or shut down: no more shots.
        fun next() { if (blindShots >= 0 && !worker.isShutdown) handler.postDelayed(this, BLIND_INTERVAL_MS) }
    }

    private fun toPixels(result: ScreenshotResult): PixelImage? {
        val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
        val full = hw?.copy(Bitmap.Config.ARGB_8888, false)
        result.hardwareBuffer.close()
        full ?: return null
        val pixels = IntArray(full.width * full.height)
        full.getPixels(pixels, 0, full.width, 0, 0, full.width, full.height)
        // The three-dot button stays on screen during captures (hiding it made it blink);
        // paint it over with the background beside it so readers never see it.
        overlay.controlsBounds()?.let { r ->
            val w = full.width
            val fill = pixels[r.top.coerceIn(0, full.height - 1) * w + (r.left - 4).coerceIn(0, w - 1)]
            for (y in r.top.coerceAtLeast(0) until r.bottom.coerceAtMost(full.height))
                for (x in r.left.coerceAtLeast(0) until r.right.coerceAtMost(w)) pixels[y * w + x] = fill
        }
        return PixelImage(pixels, full.width, full.height).also { full.recycle() }
    }

    /**
     * Keeps the screenshot of a board that couldn't be read, with what was known about the
     * screen, as failed-<time>.png/.txt next to the dumps. Only the latest few are kept.
     */
    private fun saveFailure(image: PixelImage, layout: ScreenLayout) {
        runCatching {
            val dir = File(getExternalFilesDir(null), "matiks").apply { mkdirs() }
            val name = "failed-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            val pixels = IntArray(image.width * image.height) { k -> image.pixel(k % image.width, k / image.width) }
            val bitmap = Bitmap.createBitmap(pixels, image.width, image.height, Bitmap.Config.ARGB_8888)
            File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            File(dir, "$name.txt").writeText(buildString {
                appendLine("hint ${layout.boardHint}")
                appendLine("candidates ${layout.boardCandidates}")
                appendLine("play ${layout.playTop}..${layout.playBottom}")
                layout.nodes.forEach { appendLine("${it.bounds} ${it.text}") }
            })
            dir.listFiles { f -> f.name.startsWith("failed-") }?.sortedByDescending { it.name }?.drop(10)?.forEach { it.delete() }
            Log.d(TAG, "saved failed capture $name")
        }.onFailure { Log.e(TAG, "couldn't save failed capture", it) }
    }

    /** Saves the node tree and a screenshot (without the overlay) for studying the screen. */
    private fun dump() {
        val root = rootInActiveWindow ?: return
        val dir = File(getExternalFilesDir(null), "matiks").apply { mkdirs() }
        val name = "dump-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        File(dir, "$name.txt").writeText(ScreenReader.dump(root))
        Log.d(TAG, "dumped tree to ${dir.absolutePath}/$name.txt")

        overlay.setVisible(false)
        handler.postDelayed({
            lastShotAt = SystemClock.uptimeMillis()
            takeScreenshot(Display.DEFAULT_DISPLAY, mainExecutor, object : TakeScreenshotCallback {
                override fun onSuccess(result: ScreenshotResult) {
                    overlay.setVisible(true)
                    val hw = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)
                    val bitmap = hw?.copy(Bitmap.Config.ARGB_8888, false)
                    result.hardwareBuffer.close()
                    if (bitmap == null) {
                        overlay.showInfo("Saved $name.txt; screenshot couldn't be read")
                        return
                    }
                    File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    overlay.showInfo("Saved $name (.txt + .png)")
                    Log.d(TAG, "screenshot saved: $name.png")
                }

                override fun onFailure(errorCode: Int) {
                    overlay.setVisible(true)
                    val why = if (errorCode == ERROR_TAKE_SCREENSHOT_SECURE_WINDOW) "Matiks blocks screenshots" else "error $errorCode"
                    overlay.showInfo("Saved $name.txt; screenshot failed: $why")
                    Log.w(TAG, "screenshot failed: $errorCode")
                }
            })
        }, 150)
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        AccessibilityPause.detach(this)
        handler.removeCallbacksAndMessages(null)
        worker.shutdownNow()
        if (::overlay.isInitialized) overlay.hide()
        super.onDestroy()
    }
}
