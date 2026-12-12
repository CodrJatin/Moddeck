package dev.toolkit.features.edgepanel

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import android.view.animation.OvershootInterpolator

/**
 * The panel's switch, drawn by hand because overlay windows don't host Compose: white track
 * and black knob when on, grey when off. It only displays state; the row around it handles taps.
 */
@SuppressLint("ViewConstructor")
class PanelToggle(context: Context, private val scale: Float, private val animated: Boolean) : View(context) {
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
        if (!animate || !animated) { position = target; invalidate(); return }
        animator = ValueAnimator.ofFloat(position, target).apply {
            duration = 260
            interpolator = OvershootInterpolator(1.4f)
            addUpdateListener { position = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) =
        setMeasuredDimension((36 * density * scale).toInt(), (22 * density * scale).toInt())

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
        val p = position.coerceIn(0f, 1f)
        box.set(0f, 0f, w, h)
        paint.color = blend(PanelInk.OFF_TRACK, PanelInk.ON, p)
        canvas.drawRoundRect(box, r, r, paint)
        val thumb = (6f + 2f * p) * density * scale
        val inset = 3f * density * scale
        val cx = (inset + thumb) + (w - 2 * (inset + thumb)) * position
        paint.color = blend(PanelInk.OFF_KNOB, PanelInk.TRAY, p)
        canvas.drawCircle(cx, r, thumb, paint)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt() shl shift
        return ch(24) or ch(16) or ch(8) or ch(0)
    }
}
