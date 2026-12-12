package dev.toolkit.features.whatsapp

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.util.Log
import android.view.Display
import android.view.accessibility.AccessibilityNodeInfo
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils

/** The overlay's colours. */
data class Palette(
    /** The card, like WhatsApp's toolbar. */
    val card: Int,
    /** The answer's box, like others' bubbles. */
    val surface: Int,
    val text: Int,
    val muted: Int,
    val edge: Int,
    /** Main buttons and the pill, like WhatsApp's mic button. */
    val accent: Int,
    val onAccent: Int,
    /** Other buttons, like your own bubbles. */
    val chip: Int,
    val onChip: Int,
) {
    companion object {
        /** WhatsApp's default dark theme. */
        val DEFAULT = from(toolbar = 0xFF1F2C34.toInt(), incoming = 0xFF111B21.toInt(), outgoing = 0xFF2A3942.toInt(), accent = 0xFF21C063.toInt())

        fun from(toolbar: Int, incoming: Int, outgoing: Int, accent: Int): Palette {
            val text = readableOn(toolbar)
            val surface = if (distance(incoming, toolbar) < 12) shade(toolbar, 0.12f) else incoming
            val chip = if (distance(outgoing, toolbar) < 12) shade(toolbar, 0.18f) else outgoing
            return Palette(
                card = toolbar,
                surface = surface,
                text = text,
                muted = ColorUtils.blendARGB(text, toolbar, 0.4f),
                edge = ColorUtils.blendARGB(toolbar, text, 0.14f),
                accent = accent,
                onAccent = readableOn(accent),
                chip = chip,
                onChip = readableOn(chip),
            )
        }

        private fun readableOn(color: Int) =
            if (ColorUtils.calculateLuminance(color) > 0.45) 0xFF111B21.toInt() else 0xFFF1F4F5.toInt()

        /** A little lighter on dark colours, darker on light ones. */
        private fun shade(color: Int, amount: Float) =
            ColorUtils.blendARGB(color, if (ColorUtils.calculateLuminance(color) > 0.45) Color.BLACK else Color.WHITE, amount)

        private fun distance(a: Int, b: Int) =
            maxOf(Math.abs(Color.red(a) - Color.red(b)), Math.abs(Color.green(a) - Color.green(b)), Math.abs(Color.blue(a) - Color.blue(b)))
    }
}

/**
 * Matches the overlay to the chat theme the user picked in WhatsApp: takes a screenshot and
 * reads the colours of WhatsApp's toolbar, a bubble of each side and the mic or send button.
 * Only colours are kept, not the image. The last palette is remembered across restarts.
 */
object ChatTheme {
    private const val TAG = "ToolkitWhatsApp"
    private const val ID = "com.whatsapp:id/"

    fun saved(context: Context): Palette {
        val p = WhatsAppFeature.prefs(context)
        if (!p.contains("theme_toolbar")) return Palette.DEFAULT
        return Palette.from(
            p.getInt("theme_toolbar", 0), p.getInt("theme_incoming", 0),
            p.getInt("theme_outgoing", 0), p.getInt("theme_accent", 0),
        )
    }

    /**
     * Samples WhatsApp's colours from the screen and calls [onPalette] with them, on the main
     * thread, if they could be read. [avoid] are screen areas covered by the overlay.
     */
    fun sample(service: AccessibilityService, root: AccessibilityNodeInfo, avoid: List<Rect>, onPalette: (Palette) -> Unit) {
        val toolbar = bounds(root, "toolbar") ?: return
        val accentButton = bounds(root, "voice_note_btn") ?: bounds(root, "send")
        val list = ChatScreen.messageList(root)
        val (incoming, outgoing) = bubbles(list)
        service.takeScreenshot(Display.DEFAULT_DISPLAY, service.mainExecutor, object : AccessibilityService.TakeScreenshotCallback {
            override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                val bitmap = Bitmap.wrapHardwareBuffer(result.hardwareBuffer, result.colorSpace)?.copy(Bitmap.Config.ARGB_8888, false)
                result.hardwareBuffer.close()
                bitmap ?: return
                fun at(x: Int, y: Int): Int? =
                    if (x in 0 until bitmap.width && y in 0 until bitmap.height && avoid.none { it.contains(x, y) }) bitmap.getPixel(x, y) else null
                // Just left of the text and just below its top: inside the bubble's padding.
                fun bubbleColor(r: Rect?) = r?.let { mostCommon(listOfNotNull(at(it.left - 8, it.top + 6), at(it.left - 8, it.centerY()), at(it.left - 8, it.bottom - 6))) }

                val toolbarColor = mostCommon(listOfNotNull(at(toolbar.left + 4, toolbar.top + 4), at(toolbar.right - 4, toolbar.bottom - 4), at(toolbar.centerX(), toolbar.bottom - 3)))
                // A colour that can't be seen this time (a chat with only my messages, the mic
                // under the card) keeps the one learnt before, not WhatsApp's default.
                val prefs = WhatsAppFeature.prefs(service)
                fun known(key: String, default: Int) = if (prefs.contains(key)) prefs.getInt(key, default) else default
                val incomingColor = bubbleColor(incoming) ?: known("theme_incoming", Palette.DEFAULT.surface)
                val outgoingColor = bubbleColor(outgoing) ?: known("theme_outgoing", Palette.DEFAULT.chip)
                val accent = accentButton?.let { b -> mostCommon(listOfNotNull(at(b.centerX() - b.width() * 3 / 10, b.centerY()), at(b.centerX(), b.top + b.height() / 6))) }
                    ?: known("theme_accent", Palette.DEFAULT.accent)
                bitmap.recycle()
                toolbarColor ?: return
                val palette = Palette.from(toolbarColor, incomingColor, outgoingColor, accent)
                Log.d(TAG, "theme: toolbar %08x, incoming %08x, outgoing %08x, accent %08x".format(toolbarColor, incomingColor, outgoingColor, accent))
                WhatsAppFeature.prefs(service).edit {
                    putInt("theme_toolbar", toolbarColor)
                    putInt("theme_incoming", incomingColor)
                    putInt("theme_outgoing", outgoingColor)
                    putInt("theme_accent", accent)
                }
                onPalette(palette)
            }

            override fun onFailure(errorCode: Int) {
                Log.d(TAG, "screenshot for theme failed: $errorCode")
            }
        })
    }

    private fun bounds(root: AccessibilityNodeInfo, id: String): Rect? =
        root.findAccessibilityNodeInfosByViewId(ID + id).firstOrNull { it.isVisibleToUser }?.let { n -> Rect().also { n.getBoundsInScreen(it) } }

    /** The text of a fully visible message from someone else, and of one of the user's own: their bubbles surround them. */
    private fun bubbles(list: AccessibilityNodeInfo?): Pair<Rect?, Rect?> {
        list ?: return null to null
        val listBounds = Rect().also { list.getBoundsInScreen(it) }
        var incoming: Rect? = null
        var outgoing: Rect? = null
        for (i in 0 until list.childCount) {
            val row = list.getChild(i) ?: continue
            if (row.viewIdResourceName != ID + "conversation_row_text") continue
            val bubble = row.findAccessibilityNodeInfosByViewId(ID + "message_text").firstOrNull() ?: continue
            val r = Rect().also { bubble.getBoundsInScreen(it) }
            if (r.top < listBounds.top || r.bottom > listBounds.bottom) continue
            val own = row.findAccessibilityNodeInfosByViewId(ID + "status").isNotEmpty()
            if (own && outgoing == null) outgoing = r
            if (!own && incoming == null && row.findAccessibilityNodeInfosByViewId(ID + "quoted_message_holder").isEmpty()) incoming = r
        }
        return incoming to outgoing
    }

    private fun mostCommon(colors: List<Int>): Int? =
        colors.groupingBy { it or 0xFF000000.toInt() }.eachCount().maxByOrNull { it.value }?.key
}
