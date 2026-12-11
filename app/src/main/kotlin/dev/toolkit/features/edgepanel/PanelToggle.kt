package dev.toolkit.features.edgepanel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator

/**
 * A Material 3 style switch for the panel, drawn by hand because overlay windows don't host
 * Compose. It only displays state; the row around it handles taps.
 */
@SuppressLint("ViewConstructor")
class PanelToggle(context: Context, private val colors: PanelColors) : View(context) {
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val box = RectF()
    private var position = 0f  // 0 off, 1 on
    private var animator: ValueAnimator? = null

    var checked = false
        private set

    init {
        isClickable = false
        isFocusable = false
    }

    fun setChecked(on: Boolean, animate: Boolean) {
        checked = on
        animator?.cancel()
        val target = if (on) 1f else 0f
        if (!animate) { position = target; invalidate(); return }
        animator = ValueAnimator.ofFloat(position, target).apply {
            duration = 180
            interpolator = DecelerateInterpolator()
            addUpdateListener { position = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((36 * density).toInt(), (22 * density).toInt())

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
        val stroke = 1.5f * density
        // Track: outlined surface when off, filled primary when on.
        box.set(stroke / 2, stroke / 2, w - stroke / 2, h - stroke / 2)
        paint.style = Paint.Style.FILL
        paint.color = blend(colors.surfaceHigh, colors.primary, position)
        canvas.drawRoundRect(box, r, r, paint)
        paint.style = Paint.Style.STROKE; paint.strokeWidth = stroke
        paint.color = blend(colors.outline, colors.primary, position)
        canvas.drawRoundRect(box, r, r, paint)
        // Thumb: small and outline-coloured when off, larger and onPrimary when on.
        val thumb = (5.5f + 2.5f * position) * density
        val cx = r + (w - 2 * r) * position
        paint.style = Paint.Style.FILL
        paint.color = blend(colors.outline, colors.onPrimary, position)
        canvas.drawCircle(cx, r, thumb, paint)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt() shl shift
        return ch(24) or ch(16) or ch(8) or ch(0)
    }
}
