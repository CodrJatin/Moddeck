package dev.toolkit.features.whatsapp

import android.animation.ValueAnimator
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.ClipDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.core.graphics.ColorUtils
import dev.toolkit.R

/**
 * Draws over WhatsApp: a pill just below the chat's header that starts reading and then shows
 * what's going on (reading, loading the model, writing, done) with the time left, and a
 * compact card at the bottom with what was read, the actions and the answer. Both are their
 * own overlay windows, so they only take touches where they're drawn, and the card can be
 * closed while the pill keeps showing progress. Colours come from a [Palette] that matches
 * the chat theme set in WhatsApp.
 */
class ChatOverlay(
    private val context: Context,
    /** The pill was tapped. */
    private val onPill: () -> Unit,
    /** The card was closed with its ✕. */
    private val onCardClosed: () -> Unit,
) {
    /** A button in the card's bottom row. */
    /** A button at the bottom of the card. An empty [label] makes an icon-only button, described by [description]. */
    data class Action(
        @DrawableRes val icon: Int,
        val label: String,
        val primary: Boolean = false,
        val description: String = label,
        val onClick: () -> Unit,
    )

    /** A small icon button in the card's header; [marked] adds a dot, e.g. when instructions are set. */
    /** A choice in the card's menu; [checked] marks the one that's the default. */
    data class MenuItem(val label: String, val detail: String?, val checked: Boolean = false, val onClick: () -> Unit)

    data class Tool(@DrawableRes val icon: Int, val description: String, val marked: Boolean = false, val onClick: () -> Unit)

    sealed interface Loader {
        data object None : Loader
        data object Busy : Loader
        data class Progress(val fraction: Float) : Loader
    }

    private val wm = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val screenHeight get() = wm.currentWindowMetrics.bounds.height()
    private fun dp(v: Float) = (v * density).toInt()
    private var palette = Palette.DEFAULT

    private fun rounded(color: Int, radius: Float, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * density
        stroke?.let { setStroke(dp(1f), it) }
    }

    private fun params(width: Int, height: Int, gravity: Int) = WindowManager.LayoutParams(
        width,
        height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
        PixelFormat.TRANSLUCENT,
    ).apply { this.gravity = gravity }

    private fun text(size: Float, medium: Boolean = false) = TextView(context).apply {
        textSize = size
        if (medium) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private fun icon(@DrawableRes res: Int, sizeDp: Float) = ImageView(context).apply {
        setImageResource(res)
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp))
    }

    // ---- The pill ----

    private enum class PillMode { Idle, Busy, Done }
    private var pillMode = PillMode.Idle
    /** The fill that grows with progress while busy. */
    private var pillFill = ClipDrawable(rounded(0, 20f), Gravity.START, ClipDrawable.HORIZONTAL)
    private val spinner = ProgressBar(context, null, android.R.attr.progressBarStyleSmall).apply {
        layoutParams = LinearLayout.LayoutParams(dp(16f), dp(16f)).apply { marginEnd = dp(8f) }
        visibility = View.GONE
    }
    private val pillIcon = icon(R.drawable.ic_wa_sparkle, 16f).apply {
        (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6f)
    }
    private val pillLabel = text(13f, medium = true).apply { maxLines = 1 }
    private val pill = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(12f), dp(8f), dp(14f), dp(8f))
        elevation = dp(6f).toFloat()
        addView(spinner)
        addView(pillIcon)
        addView(pillLabel)
        setOnClickListener { onPill() }
    }
    private val pillParams = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END)
        .apply {
            x = dp(8f)
            y = dp(120f)
        }
    private var pillShown = false
    private var fillAnimator: ValueAnimator? = null

    fun showPill() {
        if (pillShown) return
        wm.addView(pill, pillParams)
        pillShown = true
    }

    fun hidePill() {
        if (pillShown) runCatching { wm.removeView(pill) }
        pillShown = false
    }

    /** Puts the pill's top edge at [y], in screen pixels: just below WhatsApp's header. */
    fun setPillTop(y: Int) {
        if (pillParams.y == y) return
        pillParams.y = y
        if (pillShown) runCatching { wm.updateViewLayout(pill, pillParams) }
    }

    /** Where the pill is on screen, to keep it out of colour sampling. */
    fun pillBounds(): Rect? = if (!pillShown) null else bounds(pill)

    fun cardBounds(): Rect? = if (!cardShown || cardAway) null else bounds(card)

    private fun bounds(view: View) = IntArray(2).let { at ->
        view.getLocationOnScreen(at)
        Rect(at[0], at[1], at[0] + view.width, at[1] + view.height)
    }

    /** Ready to start: "Summarize". */
    fun pillIdle() {
        pillMode = PillMode.Idle
        fillAnimator?.cancel()
        spinner.visibility = View.GONE
        pillIcon.visibility = View.VISIBLE
        pillIcon.setImageResource(R.drawable.ic_wa_sparkle)
        pillLabel.text = "Summarize"
        paintPill()
    }

    /** Working: a spinner, [label], and a fill for [progress] (0..1) when known. */
    fun pillBusy(label: String, progress: Float? = null) {
        if (pillMode != PillMode.Busy) {
            pillMode = PillMode.Busy
            paintPill()
            pillFill.level = 0
        }
        spinner.visibility = View.VISIBLE
        pillIcon.visibility = View.GONE
        pillLabel.text = label
        val target = ((progress ?: 0f).coerceIn(0f, 1f) * 10_000).toInt()
        if (target != pillFill.level) {
            fillAnimator?.cancel()
            val fill = pillFill
            fillAnimator = ValueAnimator.ofInt(fill.level, target).apply {
                duration = 600
                interpolator = DecelerateInterpolator()
                addUpdateListener { fill.level = it.animatedValue as Int }
                start()
            }
        }
    }

    /** Finished: [label], e.g. "Summary ready"; tapping opens the card. */
    fun pillDone(label: String) {
        pillMode = PillMode.Done
        fillAnimator?.cancel()
        spinner.visibility = View.GONE
        pillIcon.visibility = View.VISIBLE
        pillIcon.setImageResource(R.drawable.ic_wa_done)
        pillLabel.text = label
        paintPill()
    }

    private fun paintPill() {
        val p = palette
        if (pillMode == PillMode.Busy) {
            val level = pillFill.level
            pillFill = ClipDrawable(rounded(ColorUtils.setAlphaComponent(p.accent, 0x66), 20f), Gravity.START, ClipDrawable.HORIZONTAL)
            pillFill.level = level
            pill.background = LayerDrawable(arrayOf(rounded(p.card, 20f, p.edge), pillFill))
            pillLabel.setTextColor(p.text)
        } else {
            pill.background = rounded(p.accent, 20f)
            pillLabel.setTextColor(p.onAccent)
            pillIcon.imageTintList = ColorStateList.valueOf(p.onAccent)
        }
        spinner.indeterminateTintList = ColorStateList.valueOf(p.accent)
    }

    // ---- The card ----

    private val title = text(16f, medium = true).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
    }
    private val subtitle = text(13f).apply { setPadding(0, dp(2f), 0, 0) }
    private val tools = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val closeTool = Tool(R.drawable.ic_wa_minimize, "Minimize") { hideCard(); onCardClosed() }
    private val closeHolder = FrameLayout(context)
    private val loader = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = 1000
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(4f)).apply { topMargin = dp(12f) }
        visibility = View.GONE
    }
    private val body = text(14f).apply {
        setLineSpacing(0f, 1.2f)
        setTextIsSelectable(false)
    }
    private val bodyScroll = object : ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val max = (screenHeight * 0.5f).toInt()
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(max, MeasureSpec.AT_MOST))
        }
    }.apply {
        addView(body)
        setPadding(dp(14f), dp(12f), dp(14f), dp(12f))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) }
        visibility = View.GONE
    }
    /** A short list of choices shown above the buttons, e.g. which mode to summarise in. */
    private val menu = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(6f), dp(6f), dp(6f), dp(6f))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(12f) }
        visibility = View.GONE
    }
    private var menuHeading: String? = null
    private val actions = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(14f) }
    }
    private val inner = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        elevation = dp(10f).toFloat()
        setPadding(dp(18f), dp(14f), dp(10f), dp(16f))
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            val titles = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(title)
                addView(subtitle)
            }
            addView(titles, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(tools)
            addView(closeHolder)
        }
        addView(header)
        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(8f), 0)
            addView(loader)
            addView(bodyScroll)
            addView(menu)
            addView(actions)
        }
        addView(content)
    }
    private val card: View = LinearLayout(context).apply {
        setPadding(dp(10f), 0, dp(10f), 0)
        addView(inner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }
    private val cardParams = params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
        .apply { y = dp(14f) }
    private var cardShown = false
    /** Off screen for a moment, e.g. while a dialog is open, but not closed. */
    private var cardAway = false
    private var lastTools: List<Tool> = emptyList()
    private var lastActions: List<Action> = emptyList()

    val isCardShown get() = cardShown

    fun showCard() {
        if (cardShown) return
        cardShown = true
        cardAway = false
        wm.addView(card, cardParams)
        card.alpha = 0f
        card.translationY = dp(24f).toFloat()
        card.animate().alpha(1f).translationY(0f).setDuration(220).setInterpolator(DecelerateInterpolator()).start()
    }

    fun hideCard() {
        if (cardShown && !cardAway) runCatching { wm.removeView(card) }
        cardShown = false
        cardAway = false
    }

    /**
     * Takes the card off screen without closing it, e.g. while a dialog is over WhatsApp.
     * Its window is removed, not just hidden, so it can't swallow the dialog's touches.
     */
    fun setCardAway(away: Boolean) {
        if (!cardShown || away == cardAway) return
        if (away) runCatching { wm.removeView(card) } else wm.addView(card, cardParams)
        cardAway = away
    }

    fun setHeader(heading: String, sub: String?) {
        title.text = heading
        subtitle.text = sub ?: ""
        subtitle.visibility = if (sub.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    fun setLoader(state: Loader) {
        when (state) {
            Loader.None -> loader.visibility = View.GONE
            Loader.Busy -> {
                loader.isIndeterminate = true
                loader.visibility = View.VISIBLE
            }
            is Loader.Progress -> {
                loader.isIndeterminate = false
                loader.setProgress((state.fraction.coerceIn(0f, 1f) * 1000).toInt(), true)
                loader.visibility = View.VISIBLE
            }
        }
    }

    /**
     * Shows [text], or hides the text area for null. With [follow], it keeps the end in view
     * as the text grows, unless you've scrolled up to read; otherwise a new text starts at
     * the top. The same text again changes nothing, so the clock ticking doesn't move it.
     */
    fun setBody(text: String?, follow: Boolean = false) {
        val value = text ?: ""
        if (value == body.text.toString()) return
        val atEnd = bodyScroll.scrollY + bodyScroll.height >= body.height + bodyScroll.paddingTop + bodyScroll.paddingBottom - dp(24f)
        val continues = body.text.isNotEmpty() && value.startsWith(body.text)
        body.text = value
        bodyScroll.visibility = if (value.isEmpty()) View.GONE else View.VISIBLE
        when {
            follow && continues && atEnd -> bodyScroll.post { bodyScroll.scrollTo(0, Int.MAX_VALUE / 2) }
            follow && continues -> Unit
            else -> bodyScroll.scrollTo(0, 0)
        }
    }

    /** The icon buttons next to ✕ in the header. */
    fun setTools(list: List<Tool>) {
        val same = list.map { Triple(it.icon, it.description, it.marked) } == lastTools.map { Triple(it.icon, it.description, it.marked) }
        lastTools = list
        if (same && tools.childCount == list.size) return
        tools.removeAllViews()
        list.indices.forEach { i -> tools.addView(toolView(list[i]) { lastTools.getOrNull(i)?.onClick?.invoke() }) }
    }

    private fun toolView(tool: Tool, onClick: () -> Unit = tool.onClick): View = FrameLayout(context).apply {
        contentDescription = tool.description
        setPadding(dp(9f), dp(9f), dp(9f), dp(9f))
        addView(ImageView(context).apply {
            setImageResource(tool.icon)
            imageTintList = ColorStateList.valueOf(palette.muted)
        }, FrameLayout.LayoutParams(dp(20f), dp(20f)))
        if (tool.marked) addView(View(context).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(palette.accent) }
        }, FrameLayout.LayoutParams(dp(7f), dp(7f), Gravity.TOP or Gravity.END))
        setOnClickListener { onClick() }
    }

    /** The buttons at the bottom; a primary one is filled with the accent colour and takes the room left. */
    fun setActions(list: List<Action>) {
        val same = list.map { Triple(it.icon, it.label, it.primary) } == lastActions.map { Triple(it.icon, it.label, it.primary) }
        lastActions = list
        if (same && actions.childCount == list.size) return
        if (!same) hideMenu()
        actions.removeAllViews()
        list.forEachIndexed { i, action ->
            val fg = if (action.primary) palette.onAccent else palette.onChip
            val chip = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                background = rounded(if (action.primary) palette.accent else palette.chip, 22f)
                val iconOnly = action.label.isEmpty()
                if (iconOnly) setPadding(dp(11f), dp(10f), dp(11f), dp(10f)) else setPadding(dp(14f), dp(10f), dp(16f), dp(10f))
                addView(icon(action.icon, 18f).apply {
                    imageTintList = ColorStateList.valueOf(fg)
                    if (!iconOnly) (layoutParams as LinearLayout.LayoutParams).marginEnd = dp(6f)
                })
                if (iconOnly) contentDescription = action.description
                else addView(text(14f, medium = true).apply {
                    text = action.label
                    setTextColor(fg)
                    maxLines = 1
                })
                setOnClickListener { lastActions.getOrNull(i)?.onClick?.invoke() }
            }
            actions.addView(chip, LinearLayout.LayoutParams(
                if (action.primary) 0 else ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                if (action.primary) 1f else 0f,
            ).apply { if (i > 0) marginStart = dp(8f) })
        }
        actions.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
    }

    val isMenuShown get() = menu.visibility == View.VISIBLE

    /** Shows [items] under [heading] above the buttons, or hides the menu if it's already showing it. */
    fun toggleMenu(heading: String, items: List<MenuItem>) {
        if (isMenuShown && menuHeading == heading) { hideMenu(); return }
        menuHeading = heading
        menu.removeAllViews()
        menu.addView(text(12f, medium = true).apply {
            text = heading
            setTextColor(palette.muted)
            setPadding(dp(10f), dp(4f), dp(10f), dp(6f))
        })
        items.forEach { item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = if (item.checked) rounded(palette.chip, 10f) else null
                setPadding(dp(10f), dp(9f), dp(10f), dp(9f))
                val texts = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(text(14f, medium = true).apply { text = item.label; setTextColor(palette.text) })
                    item.detail?.let { d -> addView(text(12f).apply { text = d; setTextColor(palette.muted) }) }
                }
                addView(texts, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (item.checked) addView(icon(R.drawable.ic_wa_check, 18f).apply { imageTintList = ColorStateList.valueOf(palette.accent) })
                setOnClickListener { hideMenu(); item.onClick() }
            }
            menu.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(2f) })
        }
        menu.background = rounded(palette.surface, 14f, palette.edge)
        menu.visibility = View.VISIBLE
    }

    fun hideMenu() {
        menu.visibility = View.GONE
        menuHeading = null
    }

    /** Recolours everything to match WhatsApp's chat theme. */
    fun setPalette(p: Palette) {
        palette = p
        inner.background = rounded(p.card, 24f, p.edge)
        title.setTextColor(p.text)
        subtitle.setTextColor(p.muted)
        body.setTextColor(p.text)
        bodyScroll.background = rounded(p.surface, 14f)
        hideMenu()
        loader.progressTintList = ColorStateList.valueOf(p.accent)
        loader.indeterminateTintList = ColorStateList.valueOf(p.accent)
        loader.progressBackgroundTintList = ColorStateList.valueOf(p.edge)
        closeHolder.removeAllViews()
        closeHolder.addView(toolView(closeTool))
        // Rebuild the buttons in the new colours.
        lastTools.also { tools.removeAllViews(); setTools(it) }
        lastActions.also { actions.removeAllViews(); setActions(it) }
        paintPill()
    }

    init {
        setPalette(Palette.DEFAULT)
        pillIdle()
    }

    fun copy(label: String, text: String) {
        context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText(label, text))
        toast("Copied")
    }

    fun hideAll() {
        hidePill()
        hideCard()
    }

    private var toastView: View? = null
    private val hideToast = Runnable { toastView?.let { v -> runCatching { wm.removeView(v) } }; toastView = null }

    /** Shows a short message in the theme's colours, above the card's place, for two seconds. */
    fun toast(message: String) {
        hideToast.run()
        val view = text(14f).apply {
            text = message
            setTextColor(palette.text)
            background = rounded(palette.card, 18f, palette.edge)
            setPadding(dp(16f), dp(10f), dp(16f), dp(10f))
            elevation = dp(6f).toFloat()
        }
        val lp = params(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
            .apply {
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                y = dp(110f)
            }
        runCatching { wm.addView(view, lp) }.onSuccess {
            toastView = view
            view.alpha = 0f
            view.animate().alpha(1f).setDuration(150).start()
            view.postDelayed(hideToast, 2_000)
        }
    }
}
