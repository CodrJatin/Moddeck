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
import android.os.Build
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
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import dev.toolkit.R
import dev.toolkit.ui.MainActivity
import dev.toolkit.ui.theme.AppSettings
import kotlin.math.abs

/**
 * A slim handle on the screen edge. Tap it or swipe it inwards (as the user chose) to slide
 * out the tray of [PanelSwitch]es; drag it up or down to move it; long-press it for the chosen
 * shortcut. Both are accessibility overlay windows, drawn in black and white only.
 * Everything about its look comes from [PanelConfig], re-read whenever it changes.
 */
class EdgePanel(private val context: Context) {
    private val wm = context.getSystemService(WindowManager::class.java)
    private val prefs = EdgePanelFeature.prefs(context)
    private val handler = Handler(Looper.getMainLooper())
    private val density = context.resources.displayMetrics.density
    private fun dp(v: Float) = (v * density).toInt()
    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)

    private var config = PanelConfig.read(context)
    private val handleView = HandleView(context)
    private val handleParams = params(0, 0, 0)
    private val trayParams = params(
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.WRAP_CONTENT,
        WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
    )
    /** Room around the tray card for its shadow. */
    private val shadowRoom = dp(12f)
    private var tray: View? = null
    private var items: List<Item> = emptyList()
    private var shown = false

    private val reconfigure = Runnable {
        config = PanelConfig.read(context)
        closeTray(animate = false)
        placeHandle()
    }

    // The studio saves many keys at once: redraw once, after the last of them.
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == EdgePanelFeature.PREF_Y && handleView.dragging) return@OnSharedPreferenceChangeListener
        handler.removeCallbacks(reconfigure)
        handler.post(reconfigure)
    }

    private val delayedRefresh = Runnable { items.forEach { it.refresh() } }

    private val motion get() = AppSettings.effectiveMotion(context)
    private val haptics get() = AppSettings.haptics(context)

    private fun tick(view: View) {
        if (haptics) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
    }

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
        handler.removeCallbacks(reconfigure)
        closeTray(animate = false)
        runCatching { wm.removeView(handleView) }
        shown = false
    }

    /** Rotation or screen size changed: re-place the handle. */
    fun onConfigurationChanged() {
        if (!shown) return
        closeTray(animate = false)
        placeHandle()
    }

    private fun screenHeight() = wm.currentWindowMetrics.bounds.height()

    /**
     * Hides the handle while the tray is open by making it transparent and letting touches
     * through. (It can't hide for full-screen apps: an accessibility overlay sits above the
     * status bar, so Android never tells it whether the status bar is showing.)
     */
    private fun updateHandleVisibility() {
        val hidden = tray != null
        handleView.alpha = if (hidden) 0f else 1f
        val flags = if (hidden) {
            handleParams.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        } else {
            handleParams.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        }
        if (flags != handleParams.flags) {
            handleParams.flags = flags
            if (handleView.isAttachedToWindow) runCatching { wm.updateViewLayout(handleView, handleParams) }
        }
    }

    private fun placeHandle(add: Boolean = false) {
        val left = config.left
        handleParams.width = dp(config.handleThickness + 18f)
        handleParams.height = dp(config.handleLength.toFloat())
        handleParams.gravity = Gravity.TOP or if (left) Gravity.START else Gravity.END
        handleParams.x = 0
        handleParams.y = (config.y * screenHeight()).toInt().coerceIn(0, (screenHeight() - handleParams.height).coerceAtLeast(0))
        handleView.invalidate()
        updateHandleVisibility()
        if (add) wm.addView(handleView, handleParams) else runCatching { wm.updateViewLayout(handleView, handleParams) }
    }

    // ---- Tray ----

    @SuppressLint("ClickableViewAccessibility")  // The frame only watches for outside touches.
    private fun openTray() {
        if (tray != null) return
        config = PanelConfig.read(context)
        items = EdgePanelFeature.switches(context).map { Item(it) }
        val card = buildCard(items)
        // The card sits inside a transparent frame so its shadow isn't clipped by the window.
        val view = FrameLayout(context).apply {
            setPadding(shadowRoom, shadowRoom, shadowRoom, shadowRoom)
            clipToPadding = false
            clipChildren = false
            addView(card)
            setOnTouchListener { _, e ->
                if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) closeTray()
                false
            }
        }
        view.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        val h = view.measuredHeight
        val left = config.left
        trayParams.gravity = Gravity.TOP or if (left) Gravity.START else Gravity.END
        trayParams.x = dp(8f) - shadowRoom
        // Centre the tray on the handle, kept on screen.
        val centre = handleParams.y + handleParams.height / 2
        trayParams.y = (centre - h / 2).coerceIn(dp(16f), (screenHeight() - h - dp(16f)).coerceAtLeast(0))
        // Frosted blurs what's behind on phones that allow it.
        val frosted = config.material == PanelConfig.Material.Frosted
        if (frosted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && wm.isCrossWindowBlurEnabled) {
            trayParams.flags = trayParams.flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
            trayParams.blurBehindRadius = dp(24f)
        } else {
            trayParams.flags = trayParams.flags and WindowManager.LayoutParams.FLAG_BLUR_BEHIND.inv()
        }
        wm.addView(view, trayParams)
        tray = view
        updateHandleVisibility()
        animateIn(card)
    }

    private fun animateIn(card: View) {
        val left = config.left
        when (motion) {
            AppSettings.Motion.Off -> return
            AppSettings.Motion.Calm -> {
                card.alpha = 0f
                card.animate().alpha(1f).setDuration(150).start()
            }
            AppSettings.Motion.Full -> {
                card.pivotX = if (left) 0f else card.measuredWidth.toFloat()
                card.pivotY = card.measuredHeight / 2f
                card.scaleX = 0.88f; card.scaleY = 0.88f
                card.translationX = dp(26f).toFloat() * if (left) -1 else 1
                card.alpha = 0f
                card.animate().scaleX(1f).scaleY(1f).translationX(0f).alpha(1f)
                    .setDuration(340).setInterpolator(OvershootInterpolator(0.9f)).start()
                // Items follow one after another.
                items.forEachIndexed { i, item ->
                    item.view.alpha = 0f
                    item.view.translationX = dp(10f).toFloat() * if (left) -1 else 1
                    item.view.animate().alpha(1f).translationX(0f).setStartDelay(60L + i * 45L)
                        .setDuration(260).setInterpolator(DecelerateInterpolator(2f)).start()
                }
            }
        }
    }

    private fun closeTray(animate: Boolean = true) {
        val view = tray ?: return
        tray = null
        items = emptyList()
        handler.removeCallbacks(delayedRefresh)
        updateHandleVisibility()
        if (!animate || motion == AppSettings.Motion.Off) { runCatching { wm.removeView(view) }; return }
        val to = if (motion == AppSettings.Motion.Full) (view.width + trayParams.x).toFloat() * if (config.left) -1 else 1 else 0f
        view.animate().translationX(to).alpha(0f).setDuration(if (motion == AppSettings.Motion.Full) 180 else 150)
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
        return RippleDrawable(ColorStateList.valueOf(PanelInk.PRESSED), null, mask)
    }

    private fun rounded(color: Int, radius: Float, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius
        if (stroke != null) setStroke(dp(1f), stroke)
    }

    private val scale get() = config.size.scale
    private fun sdp(v: Float) = dp(v * scale)

    private fun buildCard(items: List<Item>): View = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        val frosted = config.material == PanelConfig.Material.Frosted
        background = rounded(
            if (frosted) PanelInk.TRAY_FROSTED else PanelInk.TRAY,
            20 * density,
            if (frosted) PanelInk.BORDER_FROSTED else PanelInk.BORDER,
        )
        elevation = 10 * density
        setPadding(dp(6f), dp(4f), dp(6f), dp(6f))

        val rail = config.layout == PanelConfig.Layout.Rail
        if (!rail) {
            minimumWidth = when (config.layout) {
                PanelConfig.Layout.List -> sdp(204f)
                else -> sdp(if (config.columns == 3) 62f else 76f) * config.columns + dp(12f)
            }
            // Header: the mark, the name, and a gear that opens Moddeck.
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8f), 0, 0, 0)
                addView(ImageView(context).apply {
                    setImageResource(R.drawable.ic_launcher_monochrome)
                    imageTintList = ColorStateList.valueOf(PanelInk.TEXT)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }, LinearLayout.LayoutParams(dp(24f), dp(24f)).apply { marginStart = -dp(4f) })
                addView(TextView(context).apply {
                    text = "moddeck"
                    typeface = medium
                    textSize = 13f
                    letterSpacing = -0.02f
                    setTextColor(PanelInk.TEXT)
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4f) })
                addView(gear(), LinearLayout.LayoutParams(dp(36f), dp(36f)))
            })
        }

        if (items.isEmpty()) {
            addView(TextView(context).apply {
                text = if (rail) "–" else "Nothing to show. Choose items in Moddeck."
                setTextColor(PanelInk.MUTED)
                textSize = 12.5f
                setPadding(dp(10f), dp(4f), dp(10f), dp(8f))
            })
        }
        when (config.layout) {
            PanelConfig.Layout.List, PanelConfig.Layout.Rail -> items.forEach { addView(it.view) }
            PanelConfig.Layout.Grid -> items.chunked(config.columns).forEach { row ->
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    row.forEach { addView(it.view, LinearLayout.LayoutParams(0, sdp(58f), 1f).apply { setMargins(dp(2f), dp(2f), dp(2f), dp(2f)) }) }
                    repeat(config.columns - row.size) { addView(View(context), LinearLayout.LayoutParams(0, 0, 1f)) }
                })
            }
        }
        if (rail) addView(gear().apply { setPadding(dp(11f), dp(11f), dp(11f), dp(11f)) }, LinearLayout.LayoutParams(sdp(40f), sdp(40f)).apply { topMargin = dp(2f) })
    }

    private fun gear() = ImageView(context).apply {
        setImageResource(R.drawable.ic_settings)
        imageTintList = ColorStateList.valueOf(PanelInk.MUTED)
        contentDescription = "Open Moddeck"
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
        background = ripple(0f, oval = true)
        setOnClickListener { tick(this); openApp() }
    }

    /** One switch in the tray, drawn for the chosen layout. The whole item is tappable. */
    private inner class Item(private val switch: PanelSwitch) {
        private val style = config.layout
        private val icon = ImageView(context).apply {
            setImageResource(switch.icon)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        private val title = TextView(context).apply {
            text = if (style == PanelConfig.Layout.Grid) switch.shortTitle else switch.title
            typeface = medium
            textSize = (if (style == PanelConfig.Layout.Grid) 11f else 13.5f) * scale
            setTextColor(PanelInk.TEXT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        private val status = TextView(context).apply {
            textSize = 11f * scale
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        private val toggle = PanelToggle(context, scale, animated = motion != AppSettings.Motion.Off)
        private val cellBg = GradientDrawable().apply {
            if (style == PanelConfig.Layout.Rail) shape = GradientDrawable.OVAL else cornerRadius = 14 * density
        }

        val view: View = when (style) {
            PanelConfig.Layout.List -> LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = sdp(if (config.statusLine) 48f else 40f)
                setPadding(dp(8f), dp(4f), dp(8f), dp(4f))
                background = ripple(14 * density)
                addView(icon, LinearLayout.LayoutParams(sdp(20f), sdp(20f)))
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(title)
                    if (config.statusLine) addView(status)
                    // Some switches do something else when their name is tapped, like moving to
                    // the next DNS server; the icon and switch still turn them on and off.
                    switch.onTitle?.let { action ->
                        background = ripple(10 * density)
                        setOnClickListener {
                            tick(this)
                            report(action(context), animate = true)
                        }
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(12f)
                    marginEnd = dp(10f)
                })
                addView(toggle)
            }
            PanelConfig.Layout.Grid -> LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = RippleDrawable(ColorStateList.valueOf(PanelInk.PRESSED), cellBg, null)
                addView(icon, LinearLayout.LayoutParams(sdp(20f), sdp(20f)))
                addView(title, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4f) })
                contentDescription = switch.title
            }
            PanelConfig.Layout.Rail -> FrameLayout(context).apply {
                background = RippleDrawable(ColorStateList.valueOf(PanelInk.PRESSED), cellBg, null)
                val pad = sdp(11f)
                addView(icon, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
                setPadding(pad, pad, pad, pad)
                contentDescription = switch.title
                layoutParams = LinearLayout.LayoutParams(sdp(42f), sdp(42f)).apply { setMargins(0, dp(3f), 0, dp(3f)) }
            }
        }

        init {
            view.setOnClickListener {
                tick(view)
                change(!switch.isOn(context))
            }
            // In grid and rail, long-press runs the name action (like the next DNS server).
            if (style != PanelConfig.Layout.List) switch.onTitle?.let { action ->
                view.setOnLongClickListener { tick(view); report(action(context), animate = true); true }
            }
            refresh()
        }

        private fun show(on: Boolean, animate: Boolean) {
            when (style) {
                PanelConfig.Layout.List -> {
                    toggle.setChecked(on, animate)
                    icon.imageTintList = ColorStateList.valueOf(if (on) PanelInk.ON else PanelInk.OFF_GLYPH)
                }
                else -> {
                    cellBg.setColor(if (on) PanelInk.ON else PanelInk.CELL)
                    icon.imageTintList = ColorStateList.valueOf(if (on) PanelInk.TRAY else PanelInk.OFF_KNOB)
                    title.setTextColor(if (on) PanelInk.TRAY else PanelInk.MUTED)
                }
            }
            view.stateDescription = if (on) "On" else "Off"
        }

        fun refresh() {
            show(switch.isOn(context), animate = false)
            status.text = switch.status(context)
            status.setTextColor(PanelInk.MUTED)
        }

        private fun change(on: Boolean) {
            show(on, animate = true)
            val error = switch.setOn(context, on)
            report(error, animate = true)
            if (error == null && config.autoClose) handler.postDelayed({ closeTray() }, 280)
        }

        /** Shows the result of a change: the new state, or [error] (in the status line or a toast). */
        private fun report(error: String?, animate: Boolean) {
            if (error != null) {
                show(switch.isOn(context), animate = true)
                if (style == PanelConfig.Layout.List && config.statusLine) {
                    status.text = error
                    status.setTextColor(PanelInk.TEXT)
                } else {
                    PanelToast.show(context, error)
                }
                return
            }
            show(switch.isOn(context), animate)
            status.text = switch.status(context)
            status.setTextColor(PanelInk.MUTED)
            // Some state (like the wireless debugging port) settles a moment later.
            handler.removeCallbacks(delayedRefresh)
            handler.postDelayed(delayedRefresh, 1_500)
        }
    }

    private fun longPress() {
        when (config.longPress) {
            PanelConfig.LongPress.OpenApp -> openApp()
            PanelConfig.LongPress.StayAwake -> {
                val on = !StayAwake.isOn(context)
                val error = StayAwake.setOn(context, on)
                PanelToast.show(context, error ?: if (on) "Screen stays on" else StayAwake.status(context))
            }
            PanelConfig.LongPress.Nothing -> {}
        }
    }

    // ---- Handle ----

    /** Draws a slim pill against the edge; the window is wider so it's easy to grab. */
    private inner class HandleView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val pill = RectF()
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val longPressMs = ViewConfiguration.getLongPressTimeout().toLong()
        private var downX = 0f
        private var downY = 0f
        private var startY = 0
        var dragging = false
            private set
        private var opened = false
        private var longPressed = false
        private val longPressRunnable = Runnable {
            if (!dragging && !opened && config.longPress != PanelConfig.LongPress.Nothing) {
                longPressed = true
                tick(this)
                longPress()
            }
        }

        init {
            contentDescription = "Moddeck edge panel"
        }

        override fun onDraw(canvas: Canvas) {
            val w = dp(config.handleThickness.toFloat()).toFloat()
            val inset = dp(3f).toFloat()
            val left = if (config.left) inset else width - inset - w
            pill.set(left, dp(4f).toFloat(), left + w, height - dp(4f).toFloat())
            val alpha = (config.handleOpacity * 255).toInt().coerceIn(0, 255)
            paint.style = Paint.Style.FILL
            paint.color = (config.handleColor.argb and 0x00FFFFFF) or (alpha shl 24)
            canvas.drawRoundRect(pill, w / 2, w / 2, paint)
            if (config.handleColor == PanelConfig.HandleColor.Black) {
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = density
                paint.color = (0xFFFFFF) or ((alpha * 0.75f).toInt() shl 24)
                canvas.drawRoundRect(pill, w / 2, w / 2, paint)
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            val canTap = config.openWith != PanelConfig.OpenWith.Swipe
            val canSwipe = config.openWith != PanelConfig.OpenWith.Tap
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startY = handleParams.y
                    dragging = false; opened = false; longPressed = false
                    handler.postDelayed(longPressRunnable, longPressMs)
                }
                MotionEvent.ACTION_MOVE -> {
                    if (opened || longPressed) return true
                    val dx = (e.rawX - downX) * if (config.left) 1 else -1  // > 0 means inwards
                    val dy = e.rawY - downY
                    if (abs(dx) > slop || abs(dy) > slop) handler.removeCallbacks(longPressRunnable)
                    if (!dragging && canSwipe && dx > slop * 2 && dx > abs(dy)) {
                        opened = true
                        tick(this)
                        openTray()
                    } else if (dragging || abs(dy) > slop && abs(dy) > abs(dx)) {
                        dragging = true
                        handleParams.y = (startY + dy.toInt()).coerceIn(0, screenHeight() - handleParams.height)
                        runCatching { wm.updateViewLayout(this, handleParams) }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(longPressRunnable)
                    when {
                        dragging -> {
                            prefs.edit { putFloat(EdgePanelFeature.PREF_Y, handleParams.y.toFloat() / screenHeight()) }
                            dragging = false
                            config = PanelConfig.read(context)
                        }
                        !opened && !longPressed && canTap -> {
                            tick(this)
                            openTray()
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    dragging = false
                }
            }
            return true
        }
    }
}
