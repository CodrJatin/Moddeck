package dev.toolkit.features.edgepanel

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import dev.toolkit.ui.MainActivity
import kotlin.math.abs

/**
 * A thin handle on the screen edge. Tap it or swipe it inwards to slide out the tray of
 * [PanelSwitch]es; drag it up or down to move it. Both are accessibility overlay windows.
 * Colours come from [PanelColors], so the panel matches the app and the system theme.
 */
class EdgePanel(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val prefs = EdgePanelFeature.prefs(context)
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private val onLeft get() = prefs.getBoolean(EdgePanelFeature.PREF_LEFT, false)
    private var palette = PanelColors.from(context)
    private val handleView = HandleView(context)
    private val handleParams = params(dp(22f), dp(84f), 0)
    private val trayParams = params(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
    )
    /** Room around the tray card for its shadow. */
    private val shadowRoom = dp(12f)
    private var tray: View? = null
    private var rows: List<Row> = emptyList()
    private var shown = false

    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == EdgePanelFeature.PREF_LEFT || key == EdgePanelFeature.PREF_Y) {
            closeTray()
            placeHandle()
        }
    }

    private val delayedRefresh = Runnable { rows.forEach { it.refresh() } }

    private fun params(w: Int, h: Int, flags: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or flags,
        PixelFormat.TRANSLUCENT,
    ).apply {
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    fun show() {
        if (shown) return
        prefs.registerOnSharedPreferenceChangeListener(prefsListener)
        placeHandle(add = true)
        shown = true
    }

    fun remove() {
        if (!shown) return
        prefs.unregisterOnSharedPreferenceChangeListener(prefsListener)
        closeTray(animate = false)
        runCatching { wm.removeView(handleView) }
        shown = false
    }

    /** Rotation, screen size or light/dark changed: re-place the handle and recolour. */
    fun onConfigurationChanged() {
        if (!shown) return
        closeTray(animate = false)
        palette = PanelColors.from(context)
        placeHandle()
    }

    private fun screenHeight() = wm.currentWindowMetrics.bounds.height()

    private fun placeHandle(add: Boolean = false) {
        handleParams.gravity = Gravity.TOP or if (onLeft) Gravity.START else Gravity.END
        handleParams.x = 0
        val fraction = prefs.getFloat(EdgePanelFeature.PREF_Y, 0.35f)
        handleParams.y = (fraction * screenHeight()).toInt().coerceIn(0, screenHeight() - handleParams.height)
        handleView.invalidate()
        if (add) wm.addView(handleView, handleParams) else runCatching { wm.updateViewLayout(handleView, handleParams) }
    }

    // ---- Tray ----

    @SuppressLint("ClickableViewAccessibility")  // The frame only watches for outside touches.
    private fun openTray() {
        if (tray != null) return
        palette = PanelColors.from(context)
        rows = EdgePanelFeature.switches(context).map { Row(it) }
        val card = buildCard(rows)
        // The card sits inside a transparent frame so its shadow isn't clipped by the window.
        val view = FrameLayout(context).apply {
            setPadding(shadowRoom, shadowRoom, shadowRoom, shadowRoom)
            clipToPadding = false
            addView(card)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) closeTray()
                false
            }
        }
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val h = view.measuredHeight
        trayParams.gravity = Gravity.TOP or if (onLeft) Gravity.START else Gravity.END
        trayParams.x = dp(8f) - shadowRoom
        // Centre the tray on the handle, kept on screen.
        val centre = handleParams.y + handleParams.height / 2
        trayParams.y = (centre - h / 2).coerceIn(dp(16f), (screenHeight() - h - dp(16f)).coerceAtLeast(0))
        wm.addView(view, trayParams)
        tray = view
        handleView.visibility = View.INVISIBLE

        view.translationX = (view.measuredWidth + trayParams.x).toFloat() * if (onLeft) -1 else 1
        view.alpha = 0f
        view.animate().translationX(0f).alpha(1f).setDuration(240)
            .setInterpolator(DecelerateInterpolator(2.5f)).start()
    }

    private fun closeTray(animate: Boolean = true) {
        val view = tray ?: return
        tray = null
        rows = emptyList()
        handler.removeCallbacks(delayedRefresh)
        handleView.visibility = View.VISIBLE
        if (!animate) { runCatching { wm.removeView(view) }; return }
        val to = (view.width + trayParams.x).toFloat() * if (onLeft) -1 else 1
        view.animate().translationX(to).alpha(0f).setDuration(160)
            .withEndAction { runCatching { wm.removeView(view) } }.start()
    }

    private fun openApp() {
        closeTray()
        context.startActivity(
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }

    private fun ripple(radius: Float, oval: Boolean = false): RippleDrawable {
        val mask = GradientDrawable().apply {
            setColor(0xFFFFFFFF.toInt())
            if (oval) shape = GradientDrawable.OVAL else cornerRadius = radius
        }
        val pressed = (palette.onSurface and 0x00FFFFFF) or 0x1F000000
        return RippleDrawable(ColorStateList.valueOf(pressed), null, mask)
    }

    private fun buildCard(rows: List<Row>): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable().apply {
            setColor(palette.surface)
            cornerRadius = 20 * density
        }
        elevation = 4 * density
        setPadding(dp(4f), dp(2f), dp(4f), dp(6f))
        minimumWidth = dp(216f)

        // Header: app name, and a gear that opens Toolkit.
        addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10f), 0, 0, 0)
            addView(TextView(context).apply {
                text = "Toolkit"
                typeface = medium
                textSize = 13f
                setTextColor(palette.onSurface)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(ImageView(context).apply {
                setImageResource(dev.toolkit.R.drawable.ic_settings)
                imageTintList = ColorStateList.valueOf(palette.onSurfaceVariant)
                contentDescription = "Open Toolkit"
                scaleType = ImageView.ScaleType.CENTER_INSIDE
                setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
                background = ripple(0f, oval = true)
                setOnClickListener {
                    performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                    openApp()
                }
            }, LinearLayout.LayoutParams(dp(36f), dp(36f)))
        })

        if (rows.isEmpty()) {
            addView(TextView(context).apply {
                text = "No switches to show. Choose them in Toolkit."
                setTextColor(palette.onSurfaceVariant)
                textSize = 12.5f
                setPadding(dp(10f), dp(4f), dp(10f), dp(8f))
            })
        }
        rows.forEach { addView(it.view) }
    }

    /** One switch in the tray: icon, title, live status, toggle. The whole row is tappable. */
    private inner class Row(private val switch: PanelSwitch) {
        private val iconBg = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        private val icon = ImageView(context).apply {
            setImageResource(switch.icon)
            background = iconBg
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
        }
        private val title = TextView(context).apply {
            text = switch.title
            typeface = medium
            textSize = 13.5f
            setTextColor(palette.onSurface)
            maxLines = 1
        }
        private val status = TextView(context).apply {
            textSize = 11f
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        private val toggle = PanelToggle(context, palette)

        val view: View = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(46f)
            setPadding(dp(8f), dp(5f), dp(8f), dp(5f))
            background = ripple(14 * density)
            addView(icon, LinearLayout.LayoutParams(dp(28f), dp(28f)))
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(title)
                addView(status)
                // Some switches do something else when their name is tapped, like moving to
                // the next DNS server; the icon and switch still turn them on and off.
                switch.onTitle?.let { action ->
                    background = ripple(10 * density)
                    setOnClickListener {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        report(action(context), animate = true)
                    }
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(10f)
                marginEnd = dp(10f)
            })
            addView(toggle)
            setOnClickListener {
                performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                change(!toggle.checked)
            }
        }

        init { refresh() }

        private fun show(on: Boolean, animate: Boolean) {
            toggle.setChecked(on, animate)
            iconBg.setColor(if (on) palette.primaryContainer else palette.surfaceHigh)
            icon.imageTintList = ColorStateList.valueOf(if (on) palette.onPrimaryContainer else palette.onSurfaceVariant)
        }

        fun refresh() {
            show(switch.isOn(context), animate = false)
            status.text = switch.status(context)
            status.setTextColor(palette.onSurfaceVariant)
        }

        private fun change(on: Boolean) {
            show(on, animate = true)
            report(switch.setOn(context, on), animate = true)
        }

        /** Shows the result of a change: the new state, or [error] in the status line. */
        private fun report(error: String?, animate: Boolean) {
            if (error != null) {
                show(switch.isOn(context), animate = true)
                status.text = error
                status.setTextColor(palette.error)
                return
            }
            show(switch.isOn(context), animate)
            status.text = switch.status(context)
            status.setTextColor(palette.onSurfaceVariant)
            // Some state (like the wireless debugging port) settles a moment later.
            handler.removeCallbacks(delayedRefresh)
            handler.postDelayed(delayedRefresh, 1_500)
        }
    }

    // ---- Handle ----

    /** Draws a slim pill against the edge; the window is wider so it's easy to grab. */
    private inner class HandleView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pill = RectF()
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private var downX = 0f
        private var downY = 0f
        private var startY = 0
        private var dragging = false
        private var opened = false

        override fun onDraw(canvas: Canvas) {
            val w = dp(5f).toFloat()
            val inset = dp(3f).toFloat()
            val left = if (onLeft) inset else width - inset - w
            pill.set(left, dp(6f).toFloat(), left + w, height - dp(6f).toFloat())
            paint.color = (palette.primary and 0x00FFFFFF) or 0xC0000000.toInt()
            canvas.drawRoundRect(pill, w / 2, w / 2, paint)
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startY = handleParams.y
                    dragging = false; opened = false
                }
                MotionEvent.ACTION_MOVE -> {
                    if (opened) return true
                    val dx = (e.rawX - downX) * if (onLeft) 1 else -1  // > 0 means inwards
                    val dy = e.rawY - downY
                    if (!dragging && dx > slop * 2 && dx > abs(dy)) {
                        opened = true
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        openTray()
                    } else if (dragging || abs(dy) > slop && abs(dy) > abs(dx)) {
                        dragging = true
                        handleParams.y = (startY + dy.toInt()).coerceIn(0, screenHeight() - handleParams.height)
                        runCatching { wm.updateViewLayout(this, handleParams) }
                    }
                }
                MotionEvent.ACTION_UP -> when {
                    dragging -> prefs.edit {
                        putFloat(EdgePanelFeature.PREF_Y, handleParams.y.toFloat() / screenHeight())
                    }
                    !opened -> {
                        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                        openTray()
                    }
                }
            }
            return true
        }
    }
}
