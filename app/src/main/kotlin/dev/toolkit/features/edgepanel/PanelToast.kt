package dev.toolkit.features.edgepanel

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.TextView

/** The panel's toast: a white pill with black text near the bottom, for 2.4 s. */
object PanelToast {
    private var current: View? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hide = Runnable { dismiss() }

    fun show(context: Context, text: String) {
        val wm = context.getSystemService(WindowManager::class.java) ?: return
        dismiss()
        val d = context.resources.displayMetrics.density
        val view = TextView(context).apply {
            this.text = text
            textSize = 13.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(PanelInk.TRAY)
            maxLines = 1
            setPadding((18 * d).toInt(), (11 * d).toInt(), (18 * d).toInt(), (11 * d).toInt())
            background = GradientDrawable().apply { setColor(PanelInk.ON); cornerRadius = 999f }
            elevation = 6 * d
            alpha = 0f
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            y = (96 * d).toInt()
        }
        runCatching { wm.addView(view, params) }.onFailure { return }
        view.animate().alpha(1f).setDuration(160).start()
        current = view
        handler.postDelayed(hide, 2_400)
    }

    private fun dismiss() {
        handler.removeCallbacks(hide)
        val view = current ?: return
        current = null
        val wm = view.context.getSystemService(WindowManager::class.java)
        view.animate().alpha(0f).setDuration(150).withEndAction { runCatching { wm?.removeView(view) } }.start()
    }
}
