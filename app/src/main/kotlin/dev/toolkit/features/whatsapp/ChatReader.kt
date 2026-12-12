package dev.toolkit.features.whatsapp

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Handler
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo

/**
 * Reads the open chat from the top message on screen down to the newest one, so you choose
 * where it starts by scrolling there first. The list only holds the rows on screen, so it
 * reads a screen, scrolls the list forward, waits for it to settle and reads again, merging
 * screens with [MessageCollector]. Scrolling stops at the bottom.
 *
 * On the way it taps "Read more" on long messages so their whole text is read, and for a
 * reply whose quote WhatsApp cut short and whose original wasn't read, it taps the quote,
 * reads the original where WhatsApp scrolls to, and scrolls back down to carry on.
 */
class ChatReader(
    private val service: AccessibilityService,
    /** WhatsApp's screen, or null when it isn't in front. */
    private val root: () -> AccessibilityNodeInfo?,
    private val handler: Handler,
    private val onProgress: (List<ChatMessage>) -> Unit,
    private val onDone: (Result) -> Unit,
) {
    data class Result(val messages: List<ChatMessage>, val problem: String?)

    private companion object {
        const val TAG = "ToolkitWhatsApp"
        /** How long the list must be quiet after a scroll before it's read. */
        const val SETTLE_MS = 350L
        const val MAX_WAIT_MS = 2_000L
        const val MAX_SCROLLS = 400
        const val MAX_EXPANDS = 30
        const val MAX_JUMPS = 10
        /** Scrolls allowed to get back down after a quote jump. */
        const val MAX_RETURN_SCROLLS = 40
        const val ID = "com.whatsapp:id/"
    }

    private sealed interface Mode {
        data object Reading : Mode
        /** Tapped the quote in the reply with [replyKey]; the original should now be on screen. */
        data class Jumped(val replyKey: String, val quote: Quote) : Mode
        /** Scrolling back down to where reading stopped. */
        data class Returning(val scrolls: Int) : Mode
    }

    private val collector = MessageCollector()
    private var mode: Mode = Mode.Reading
    private var first = true
    /** The day of the first message, from WhatsApp's floating day label. */
    private var startDay: String? = null
    private var scrolls = 0
    private var unchanged = 0
    private var expands = 0
    private var jumps = 0
    private val tried = mutableSetOf<String>()
    /** Whole texts of cut quotes, found by jumping, by the reply's key. */
    private val fullQuotes = mutableMapOf<String, String>()
    private var cancelled = false
    private var lastChange = 0L
    private var waitStarted = 0L

    fun start() {
        handler.post { step() }
    }

    fun cancel() {
        cancelled = true
    }

    /** WhatsApp changed something on screen; reading waits until it stops. */
    fun onContentChanged() {
        lastChange = SystemClock.uptimeMillis()
    }

    private fun step() {
        if (cancelled) return
        val root = root()
        if (root == null || !ChatScreen.isChat(root)) return finish("Stopped: the chat was closed")
        val list = ChatScreen.messageList(root) ?: return finish("Couldn't find the message list")
        val width = service.resources.displayMetrics.widthPixels

        if (first) startDay = ChatScreen.floatingDay(root)
        if (mode == Mode.Reading && expandReadMore(list)) return waitThenStep()

        val snapshot = ChatScreen.snapshot(list)
        val screen = messagesIn(ChatParser.parseRows(if (first) visibleOnly(snapshot) else snapshot, width))

        when (val m = mode) {
            is Mode.Jumped -> {
                // The original is the newest message from that sender that the quote begins.
                val wanted = m.quote.text.removeSuffix("…").removeSuffix("...").trim()
                val who = ChatText.senders(screen)
                val original = screen.indices.lastOrNull { i ->
                    who[i] == m.quote.sender && screen[i].text.startsWith(wanted)
                }?.let { screen[it] }
                if (original != null && !original.cut) fullQuotes[m.replyKey] = original.text
                Log.d(TAG, "quote jump ${if (original != null) "found" else "missed"} the original")
                mode = Mode.Returning(0)
                return scrollThenStep(list)
            }
            is Mode.Returning -> {
                if (!collector.reaches(screen)) {
                    if (m.scrolls >= MAX_RETURN_SCROLLS) return finish("Couldn't get back after opening a quote")
                    mode = Mode.Returning(m.scrolls + 1)
                    return scrollThenStep(list)
                }
                mode = Mode.Reading
            }
            Mode.Reading -> Unit
        }

        val added = collector.add(screen)
        if (first) first = false else unchanged = if (added == 0) unchanged + 1 else 0
        onProgress(collector.messages)

        if (jumpToCutQuote(list, screen)) return waitThenStep()
        if (unchanged >= 2) return finish(null)
        if (scrolls >= MAX_SCROLLS) return finish("Stopped after $MAX_SCROLLS screens")
        scrolls++
        if (!list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            // At the bottom already; one more read catches anything that was still loading.
            unchanged++
        }
        waitThenStep()
    }

    /** Rows of the first screen that are at least half on screen: reading starts with what you can see. */
    private fun visibleOnly(list: UiNode) = list.copy(children = list.children.filter { row ->
        row.bottom - maxOf(row.top, list.top) >= (row.bottom - row.top) / 2
    })

    private fun messagesIn(rows: List<ChatRow>): List<ChatMessage> {
        val out = mutableListOf<ChatMessage>()
        var day: String? = null
        for (row in rows) when (row) {
            is ChatRow.DateHeader -> day = row.text
            is ChatRow.Message -> {
                out += if (day != null && row.message.day == null) row.message.copy(day = day) else row.message
                day = null
            }
            else -> Unit
        }
        return out
    }

    /**
     * Taps "Read more" on the first message that shows it on screen. WhatsApp exposes it as a
     * small clickable element of its own inside the message text, and then shows the whole
     * text in place. Returns whether it tapped.
     */
    private fun expandReadMore(list: AccessibilityNodeInfo): Boolean {
        if (expands >= MAX_EXPANDS) return false
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            if (node.contentDescription?.toString() == "Read more" && node.isClickable) found += node
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(list)
        if (found.isNotEmpty()) Log.d(TAG, "Read more: ${found.size} found, ${found.count { it.isVisibleToUser }} on screen")
        for (node in found) {
            if (!node.isVisibleToUser) continue
            val key = node.parent?.text?.toString() ?: continue
            if (!tried.add(key)) continue
            if (!node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) continue
            expands++
            return true
        }
        return false
    }

    /**
     * For a reply on screen whose quote is cut short and whose original isn't among the
     * messages read, taps the quote so WhatsApp scrolls to the original. Returns whether it did.
     */
    private fun jumpToCutQuote(list: AccessibilityNodeInfo, screen: List<ChatMessage>): Boolean {
        if (jumps >= MAX_JUMPS) return false
        val all = collector.messages
        val who = ChatText.senders(all)
        val reply = screen.firstOrNull { m ->
            val q = m.quote ?: return@firstOrNull false
            if (!q.isCut || m.key in fullQuotes || !tried.add("quote:" + m.key)) return@firstOrNull false
            val index = all.indexOfFirst { it.key == m.key }
            index >= 0 && ChatText.quoted(all, who, index, q) == null
        } ?: return false
        // Find the reply's quote on screen by the quoted text it shows.
        val frame = list.findAccessibilityNodeInfosByViewId(ID + "bubble_quoted_message_frame").firstOrNull { f ->
            f.findAccessibilityNodeInfosByViewId(ID + "quoted_text").any { ChatParser.clean(it.text?.toString() ?: "") == reply.quote!!.text }
        } ?: return false
        if (!frame.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return false
        jumps++
        mode = Mode.Jumped(reply.key, reply.quote!!)
        Log.d(TAG, "jumped to a cut quote")
        return true
    }

    private fun scrollThenStep(list: AccessibilityNodeInfo) {
        list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)
        waitThenStep()
    }

    /** Reads again once the list has been quiet for [SETTLE_MS], or after [MAX_WAIT_MS]. */
    private fun waitThenStep() {
        waitStarted = SystemClock.uptimeMillis()
        lastChange = waitStarted
        handler.postDelayed(::waitForQuiet, SETTLE_MS)
    }

    private fun waitForQuiet() {
        if (cancelled) return
        val now = SystemClock.uptimeMillis()
        if (now - lastChange >= SETTLE_MS || now - waitStarted >= MAX_WAIT_MS) step()
        else handler.postDelayed(::waitForQuiet, 100)
    }

    private fun finish(problem: String?) {
        if (cancelled) return
        cancelled = true
        // Every message gets its day, and cut quotes their whole text where a jump found it.
        collector.update { messages ->
            var day = startDay
            messages.map { m ->
                if (m.day != null) day = m.day
                val full = fullQuotes[m.key]
                m.copy(day = day, quote = if (full != null) m.quote?.copy(text = full) else m.quote)
            }
        }
        Log.d(TAG, "finished: ${collector.messages.size} messages, $expands expanded, $jumps quote jumps${problem?.let { ", $it" } ?: ""}")
        onDone(Result(collector.messages.toList(), problem))
    }
}

/** WhatsApp's chat screen: recognising it and finding its parts. */
object ChatScreen {
    private const val ID = "com.whatsapp:id/"

    /** A chat has a message box; the chat list, calls and settings don't. */
    fun isChat(root: AccessibilityNodeInfo): Boolean =
        root.findAccessibilityNodeInfosByViewId(ID + "entry").isNotEmpty()

    fun chatName(root: AccessibilityNodeInfo): String? =
        root.findAccessibilityNodeInfosByViewId(ID + "conversation_contact_name").firstOrNull()?.text?.toString()

    /** The day label WhatsApp floats at the top of the list while scrolling: the top message's day. */
    fun floatingDay(root: AccessibilityNodeInfo): String? =
        root.findAccessibilityNodeInfosByViewId(ID + "date_divider_header").firstOrNull()?.text?.toString()?.let(ChatParser::clean)?.ifEmpty { null }

    /** The scrollable list of messages: the largest scrollable node on screen. */
    fun messageList(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = 0
        val r = Rect()
        fun walk(node: AccessibilityNodeInfo?) {
            node ?: return
            if (node.isScrollable && node.isVisibleToUser) {
                node.getBoundsInScreen(r)
                val area = r.width() * r.height()
                if (area > bestArea) { bestArea = area; best = node }
            }
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return best
    }

    /**
     * Copies [node]'s subtree. Children that are off screen are kept: a row cut off at the
     * top of the list still reports its text that way, so it reads the same as when it was
     * fully on screen.
     */
    fun snapshot(node: AccessibilityNodeInfo): UiNode {
        val r = Rect().also { node.getBoundsInScreen(it) }
        val children = (0 until node.childCount).mapNotNull { node.getChild(it) }.map { snapshot(it) }
        return UiNode(
            id = node.viewIdResourceName,
            className = node.className?.toString()?.substringAfterLast('.'),
            text = node.text?.toString(),
            desc = node.contentDescription?.toString(),
            left = r.left, top = r.top, right = r.right, bottom = r.bottom,
            children = children,
        )
    }
}
