package dev.moddeck.features.matiks

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.LinearLayout
import android.widget.TextView

/** Matiks' own colours, sampled from its screens. */
object MatiksColors {
    const val BACKGROUND = 0xFF171717.toInt()
    const val EDGE = 0xFF747474.toInt()
    const val DOTS = 0xFFB4B4B4.toInt()
    const val LIME = 0xFFB0F862.toInt()
    const val LIME_EDGE = 0xFF6E9E3A.toInt()
    const val TRACK_OFF = 0xFF2E2E2E.toInt()
    const val TEXT = 0xFFFFFFFF.toInt()
}

/**
 * A button like Matiks' hint button: a rounded face on a thick lip that it sinks into when
 * pressed and springs back from. [content] draws the label inside the face.
 */
@SuppressLint("ViewConstructor")
class SpringButton(
    context: Context,
    private val face: Int,
    private val edge: Int,
    private val content: (Canvas, RectF) -> Unit,
) : View(context) {
    private val density = resources.displayMetrics.density
    /** Matiks' sizes, in dp: measured from its hint button. */
    var lip = 6 * density
    var stroke = 0.95f * density
    var corner = 7.5f * density
    private var press = 0f  // 0 up, 1 fully sunk
    private var animator: ValueAnimator? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()

    var onClick: () -> Unit = {}

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val sink = lip * press
        // The lip, showing below the face.
        paint.style = Paint.Style.FILL; paint.color = edge
        box.set(stroke / 2, lip + stroke / 2, w - stroke / 2, h - stroke / 2)
        canvas.drawRoundRect(box, corner, corner, paint)
        // The face, outlined in the lip colour.
        box.set(stroke / 2, sink + stroke / 2, w - stroke / 2, h - lip + sink - stroke / 2)
        paint.color = face
        canvas.drawRoundRect(box, corner, corner, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = stroke; paint.color = edge
        canvas.drawRoundRect(box, corner, corner, paint)
        content(canvas, box)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> animateTo(1f, 60, spring = false)
            MotionEvent.ACTION_UP -> {
                animateTo(0f, 260, spring = true)
                if (e.x in 0f..width.toFloat() && e.y in 0f..height.toFloat()) {
                    performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
                    onClick()
                }
            }
            MotionEvent.ACTION_CANCEL -> animateTo(0f, 200, spring = true)
        }
        return true
    }

    private fun animateTo(target: Float, ms: Long, spring: Boolean) {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(press, target).apply {
            duration = ms
            if (spring) interpolator = OvershootInterpolator(3f)
            addUpdateListener { press = (it.animatedValue as Float).coerceIn(-0.4f, 1f); invalidate() }
            start()
        }
    }
}

/** An on/off switch: a pill track that turns lime when on, with a sliding knob. */
class SlideToggle(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var position = 0f  // 0 off, 1 on
    private var animator: ValueAnimator? = null
    private val box = RectF()

    var checked = false
        private set
    var onChange: (Boolean) -> Unit = {}

    fun setChecked(on: Boolean, animate: Boolean) {
        checked = on
        animator?.cancel()
        if (!animate) { position = if (on) 1f else 0f; invalidate(); return }
        animator = ValueAnimator.ofFloat(position, if (on) 1f else 0f).apply {
            duration = 220
            interpolator = OvershootInterpolator(1.5f)
            addUpdateListener { position = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((38 * density).toInt(), (22 * density).toInt())

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
        val stroke = 0.95f * density
        box.set(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
        paint.style = Paint.Style.FILL
        paint.color = blend(MatiksColors.TRACK_OFF, MatiksColors.LIME, position.coerceIn(0f, 1f))
        canvas.drawRoundRect(box, r, r, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = stroke
        paint.color = blend(MatiksColors.EDGE, MatiksColors.LIME_EDGE, position.coerceIn(0f, 1f))
        canvas.drawRoundRect(box, r, r, paint)
        val knob = r - 3.5f * density
        val cx = r + (w - 2 * r) * position
        paint.style = Paint.Style.FILL
        paint.color = if (position > 0.5f) MatiksColors.BACKGROUND else MatiksColors.DOTS
        canvas.drawCircle(cx, r, knob, paint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY)
            setChecked(!checked, animate = true)
            onChange(checked)
        }
        return true
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt() shl shift
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }
}

/**
 * The three-dot button under Matiks' hint button, and the menu it opens: Solve, and an
 * Auto solve switch. Both are their own overlay windows so they take touches only where drawn.
 */
class MatiksControls(
    private val context: Context,
    private val onSolve: () -> Unit,
    private val onAutoSolve: (Boolean) -> Unit,
    private val onDump: () -> Unit,
) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()

    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MatiksColors.DOTS }
    private val dots = SpringButton(context, MatiksColors.BACKGROUND, MatiksColors.EDGE) { canvas, face ->
        val r = face.width() * 0.055f
        val gap = face.width() * 0.2f
        for (k in -1..1) canvas.drawCircle(face.centerX() + k * gap, face.centerY(), r, dotPaint)
    }.apply { onClick = { toggleMenu() } }

    private val toggle = SlideToggle(context).apply { onChange = { onAutoSolve(it) } }
    private val status = TextView(context).apply {
        setTextColor(MatiksColors.DOTS)
        textSize = 11f
        maxLines = 2
        text = "Open a puzzle"
        setPadding(dp(2f), 0, dp(2f), dp(8f))
    }
    private val menu = buildMenu()

    private fun params(flags: Int) = WindowManager.LayoutParams(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private val dotsParams = params(0)
    private val menuParams = params(WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
    private var dotsShown = false
    private var menuShown = false
    /** When the menu last closed from a touch outside it; that touch may be the button itself. */
    private var closedAt = 0L

    fun setAutoSolve(on: Boolean) = toggle.setChecked(on, animate = false)

    /** What the solver is doing, shown at the top of the menu. */
    fun setStatus(text: String) {
        status.text = text
    }

    /**
     * Shows the button below [hint] (Matiks' hint button), drawn like it: [hint] covers the
     * hint button's face, and its lip shows below that. Proportions are measured from it:
     * outline 2.8%, corners 27% and lip 18% of its width, and 23% between it and Skips,
     * which is also the gap left above this button.
     */
    fun show(hint: Rect) {
        val w = hint.width().toFloat()
        dots.lip = w * 0.18f
        dots.stroke = w * 0.028f
        dots.corner = w * 0.27f
        val lip = dots.lip.toInt()
        dotsParams.width = hint.width()
        dotsParams.height = hint.height() + lip
        dotsParams.x = hint.left
        dotsParams.y = hint.bottom + lip + (w * 0.23f).toInt()
        if (dotsShown) {
            // Only touch the window when something moved; relayouts can flicker.
            if (dotsParams.x != shownAt[0] || dotsParams.y != shownAt[1] || dotsParams.width != shownAt[2] || dotsParams.height != shownAt[3]) {
                runCatching { wm.updateViewLayout(dots, dotsParams) }
            }
        } else {
            wm.addView(dots, dotsParams)
            dotsShown = true
        }
        shownAt[0] = dotsParams.x; shownAt[1] = dotsParams.y; shownAt[2] = dotsParams.width; shownAt[3] = dotsParams.height
    }

    private val shownAt = IntArray(4)

    /** The button's place on screen, lip included; null while it isn't shown. */
    fun buttonBounds(): Rect? =
        if (dotsShown) Rect(dotsParams.x, dotsParams.y, dotsParams.x + dotsParams.width, dotsParams.y + dotsParams.height) else null

    fun hide() {
        closeMenu()
        if (dotsShown) runCatching { wm.removeView(dots) }
        dotsShown = false
    }

    fun setMenuVisible(visible: Boolean) {
        menu.visibility = if (visible) View.VISIBLE else View.INVISIBLE
    }

    /** Hides both without removing them, e.g. while taking a screenshot. */
    fun setVisible(visible: Boolean) {
        val v = if (visible) View.VISIBLE else View.INVISIBLE
        dots.visibility = v
        menu.visibility = v
    }

    private fun toggleMenu() {
        if (menuShown) closeMenu()
        else if (android.os.SystemClock.uptimeMillis() - closedAt > 300) openMenu()
    }

    private fun openMenu() {
        val width = dp(176f)
        menuParams.width = width
        // Right-aligned with the button, just below it.
        menuParams.x = dotsParams.x + dotsParams.width - width
        menuParams.y = dotsParams.y + dotsParams.height + dp(8f)
        wm.addView(menu, menuParams)
        menuShown = true
    }

    private fun closeMenu() {
        if (menuShown) runCatching { wm.removeView(menu) }
        menuShown = false
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildMenu(): View {
        val bold = Typeface.create("sans-serif", Typeface.BOLD)
        fun label(size: Float, colour: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = bold
            color = colour
            textAlign = Paint.Align.CENTER
            textSize = size * density
            letterSpacing = 0.08f
        }
        fun springLabel(text: String, paint: Paint): (Canvas, RectF) -> Unit = { canvas, face ->
            canvas.drawText(text, face.centerX(), face.centerY() - (paint.ascent() + paint.descent()) / 2, paint)
        }
        val solve = SpringButton(context, MatiksColors.LIME, MatiksColors.LIME_EDGE, springLabel("SOLVE", label(13f, MatiksColors.BACKGROUND))).apply {
            lip = 4 * density
            onClick = { closeMenu(); onSolve() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38f))
        }
        val dump = SpringButton(context, MatiksColors.BACKGROUND, MatiksColors.EDGE, springLabel("DUMP", label(11f, MatiksColors.DOTS))).apply {
            lip = 3 * density
            onClick = { closeMenu(); onDump() }
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(28f)).apply { topMargin = dp(10f) }
        }
        val autoLabel = TextView(context).apply {
            text = "Auto solve"
            setTextColor(MatiksColors.TEXT)
            textSize = 13f
            typeface = bold
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(2f), dp(10f), 0, 0)
            addView(autoLabel); addView(toggle)
        }
        return object : LinearLayout(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            private val box = RectF()
            private val lip = 5 * density
            private val stroke = 0.95f * density
            private val corner = 9 * density

            init { setWillNotDraw(false) }

            // The card has the same lip as the buttons.
            override fun onDraw(canvas: Canvas) {
                val w = width.toFloat(); val h = height.toFloat()
                paint.style = Paint.Style.FILL; paint.color = MatiksColors.EDGE
                box.set(stroke / 2, lip, w - stroke / 2, h - stroke / 2)
                canvas.drawRoundRect(box, corner, corner, paint)
                box.set(stroke / 2, stroke / 2, w - stroke / 2, h - lip)
                paint.color = MatiksColors.BACKGROUND
                canvas.drawRoundRect(box, corner, corner, paint)
                paint.style = Paint.Style.STROKE; paint.strokeWidth = stroke; paint.color = MatiksColors.EDGE
                canvas.drawRoundRect(box, corner, corner, paint)
            }

            override fun onTouchEvent(e: MotionEvent): Boolean {
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    closeMenu()
                    closedAt = android.os.SystemClock.uptimeMillis()
                }
                return true
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10f), dp(10f), dp(10f), dp(10f) + (5 * density).toInt())
            addView(status); addView(solve); addView(row); addView(dump)
        }
    }
}
