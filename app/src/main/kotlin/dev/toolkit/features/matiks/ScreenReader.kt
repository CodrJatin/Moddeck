package dev.toolkit.features.matiks

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo

/** A piece of text found on screen, in screen coordinates. */
data class ReadNode(
    val text: String,
    val bounds: Rect,
    val className: String?,
    val viewId: String?,
    val clickable: Boolean,
)

object ScreenReader {
    /** Every node with text or a content description, in tree order. */
    fun collect(root: AccessibilityNodeInfo): List<ReadNode> {
        val out = mutableListOf<ReadNode>()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            val text = (node.text ?: node.contentDescription)?.toString()?.trim()
            if (!text.isNullOrEmpty() && node.isVisibleToUser) {
                val r = Rect().also { node.getBoundsInScreen(it) }
                out += ReadNode(
                    text = text,
                    bounds = r,
                    className = node.className?.toString()?.substringAfterLast('.'),
                    viewId = node.viewIdResourceName,
                    clickable = node.isClickable,
                )
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return out
    }

    /**
     * Screen bounds of the largest visible node of [className] (e.g. "TextureView") that
     * doesn't span the whole screen width: Matiks draws puzzle boards in one, and also has a
     * full-screen one for effects, which isn't the board. Null if there is none.
     */
    fun largestBounds(root: AccessibilityNodeInfo, className: String): Rect? {
        val screen = Rect().also { root.getBoundsInScreen(it) }
        val found = mutableListOf<Rect>()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            if (node.isVisibleToUser && node.className?.toString()?.endsWith(className) == true) {
                val r = Rect().also { node.getBoundsInScreen(it) }
                if (!r.isEmpty) found += r
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return found.filter { it.width() < screen.width() * 0.98f }.maxByOrNull { it.width() * it.height() }
    }

    /**
     * Bounds of every node of [className] that isn't full-width, visible ones first, larger
     * first. Matiks keeps several boards in an animated stack; the one on screen isn't
     * always the one reported visible at the moment of capture.
     */
    fun allBounds(root: AccessibilityNodeInfo, className: String): List<Rect> {
        val screen = Rect().also { root.getBoundsInScreen(it) }
        val found = mutableListOf<Pair<Rect, Boolean>>()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            if (node.className?.toString()?.endsWith(className) == true) {
                val r = Rect().also { node.getBoundsInScreen(it) }
                if (!r.isEmpty && r.width() < screen.width() * 0.98f) found += r to node.isVisibleToUser
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return found.sortedWith(compareBy<Pair<Rect, Boolean>> { !it.second }.thenByDescending { it.first.width() * it.first.height() })
            .map { it.first }.distinct()
    }

    /** The whole tree, indented, for studying a screen's structure. */
    fun dump(root: AccessibilityNodeInfo): String = buildString {
        fun walk(node: AccessibilityNodeInfo?, depth: Int) {
            node ?: return
            val r = Rect().also { node.getBoundsInScreen(it) }
            append("  ".repeat(depth))
            append(node.className?.toString()?.substringAfterLast('.') ?: "?")
            node.viewIdResourceName?.let { append(" #").append(it) }
            node.text?.let { append(" text=\"").append(it).append('"') }
            node.contentDescription?.let { append(" desc=\"").append(it).append('"') }
            append(" [").append(r.left).append(',').append(r.top).append("][")
                .append(r.right).append(',').append(r.bottom).append(']')
            if (node.isClickable) append(" clickable")
            if (node.isEditable) append(" editable")
            if (!node.isVisibleToUser) append(" hidden")
            append('\n')
            for (i in 0 until node.childCount) walk(node.getChild(i), depth + 1)
        }
        walk(root, 0)
    }
}
