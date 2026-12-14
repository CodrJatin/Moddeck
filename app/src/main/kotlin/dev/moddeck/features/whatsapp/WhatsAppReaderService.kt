package dev.moddeck.features.whatsapp

import dev.moddeck.core.pause.AccessibilityPause
import android.accessibilityservice.AccessibilityService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import dev.moddeck.BuildConfig
import dev.moddeck.R
import dev.moddeck.core.system.SystemProps
import dev.moddeck.features.matiks.ScreenReader
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Shows a pill while a WhatsApp chat is open. Tapping it reads the chat from the top message
 * on screen down to the newest ([ChatReader]); a card then offers to summarise the messages,
 * answer a question about them, or set instructions for the chat, which the model on the
 * phone does ([ChatSummarizer]). While it works the pill shows how far along it is, so the
 * card can be closed and WhatsApp used meanwhile. Nothing is stored except the prompts you
 * write.
 *
 * Its config (res/xml/whatsapp_accessibility.xml) limits events to WhatsApp, so this
 * service never sees other apps' content.
 */
class WhatsAppReaderService : AccessibilityService() {
    companion object {
        private const val TAG = "ModdeckWhatsApp"

        @Volatile
        var running = false
            private set
    }

    /** Where things stand, for the chat in [chat]. */
    private sealed interface State {
        data object Idle : State
        data class Reading(val count: Int) : State
        data object Ready : State
        data class Working(val task: ChatSummarizer.Task, val mode: ChatSummarizer.Mode, val progress: ChatSummarizer.Progress?, val partial: String) : State
        data class Answered(val task: ChatSummarizer.Task, val text: String, val model: String) : State
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var overlay: ChatOverlay
    private lateinit var summarizer: ChatSummarizer
    private var checkPending = false
    private var reader: ChatReader? = null
    private var inDialog = false

    private var state: State = State.Idle
    private var chat: String? = null
    private var messages: List<ChatMessage> = emptyList()
    private var problem: String? = null

    private val check = Runnable {
        checkPending = false
        updatePill()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        AccessibilityPause.attach(this)
        summarizer = ChatSummarizer(this)
        overlay = ChatOverlay(this, onPill = ::onPill, onCardClosed = ::onCardClosed)
        overlay.setPalette(ChatTheme.saved(this))
        scheduleCheck()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.packageName != WhatsAppFeature.PACKAGE) return
        reader?.onContentChanged()
        scheduleCheck()
    }

    private fun scheduleCheck() {
        if (checkPending) return
        checkPending = true
        handler.postDelayed(check, 300)
    }

    // WhatsApp's events stop when it leaves the foreground, so keep checking while the pill is up.
    private val foregroundCheck = Runnable { updatePill() }

    /**
     * WhatsApp's screen, if it's the app in front. Not [rootInActiveWindow]: touching this
     * service's own overlay makes the overlay the active window.
     */
    fun whatsAppRoot(): AccessibilityNodeInfo? {
        val app = windows.firstOrNull { it.type == AccessibilityWindowInfo.TYPE_APPLICATION } ?: return null
        return app.root?.takeIf { it.packageName == WhatsAppFeature.PACKAGE }
    }

    /** Shows the pill in WhatsApp's chats, and hides everything outside WhatsApp. */
    private fun updatePill() {
        handler.removeCallbacks(foregroundCheck)
        // The input dialog sits over WhatsApp; leave everything as it is meanwhile.
        if (inDialog) return
        val root = whatsAppRoot()
        dumpIfAsked(root)
        if (root == null) {
            overlay.hidePill()
            overlay.setCardAway(true)
            return
        }
        val openChat = if (ChatScreen.isChat(root)) ChatScreen.chatName(root) ?: "" else null
        val busy = state is State.Reading || state is State.Working
        // The card belongs to the chat it was read from; elsewhere it steps aside until you're back.
        overlay.setCardAway(openChat == null || openChat != chat)
        if (openChat != null || busy) {
            placePill(root)
            showPillState(openChat)
            overlay.showPill()
            if (openChat != null) matchTheme(root, openChat)
        } else {
            overlay.hidePill()
        }
        handler.postDelayed(foregroundCheck, 1_000)
    }

    /** Just below WhatsApp's header, with a small gap. */
    private fun placePill(root: AccessibilityNodeInfo) {
        val header = root.findAccessibilityNodeInfosByViewId("com.whatsapp:id/toolbar").firstOrNull { it.isVisibleToUser } ?: return
        val r = android.graphics.Rect().also { header.getBoundsInScreen(it) }
        if (r.bottom > 0) overlay.setPillTop(r.bottom + (6 * resources.displayMetrics.density).toInt())
    }

    private var themedChat: String? = null
    private var themedAt = 0L

    /** Matches the overlay's colours to the chat's theme: once per chat opened, at most every 20 s. */
    private fun matchTheme(root: AccessibilityNodeInfo, openChat: String) {
        val now = SystemClock.uptimeMillis()
        if (openChat == themedChat && now - themedAt < 10 * 60_000L || now - themedAt < 20_000L) return
        // The card would cover the mic button, whose colour is the accent: sample without it.
        if (reader != null || overlay.isCardShown) return
        themedChat = openChat
        themedAt = now
        ChatTheme.sample(this, root, listOfNotNull(overlay.pillBounds(), overlay.cardBounds())) { overlay.setPalette(it) }
    }

    /** The pill for the current state; results belong to their chat, so other chats get a fresh pill. */
    private fun showPillState(openChat: String? = whatsAppRoot()?.let { if (ChatScreen.isChat(it)) ChatScreen.chatName(it) else null }) {
        val ours = openChat == null || openChat == chat
        when (val s = state) {
            is State.Reading -> overlay.pillBusy("Reading · ${s.count}")
            is State.Working -> overlay.pillBusy(workLabel(s), s.progress?.progress)
            State.Ready -> if (ours) overlay.pillDone("${messages.size} read") else overlay.pillIdle()
            is State.Answered -> if (ours) overlay.pillDone(if (s.task is ChatSummarizer.Task.Question) "Answer ready" else "Summary ready") else overlay.pillIdle()
            State.Idle -> overlay.pillIdle()
        }
    }

    private fun onPill() {
        val root = whatsAppRoot()
        val openChat = root?.let { if (ChatScreen.isChat(it)) ChatScreen.chatName(it) else null }
        val busy = state is State.Reading || state is State.Working
        val hasResult = state !is State.Idle && (busy || openChat == chat)
        when {
            busy && openChat != chat -> overlay.toast("Open ${chat ?: "the chat"} to see it")
            hasResult && overlay.isCardShown -> overlay.hideCard()
            hasResult -> { overlay.showCard(); render() }
            openChat != null -> startReading()
        }
    }

    // ---- Reading ----

    private fun startReading() {
        if (reader != null) return
        val root = whatsAppRoot() ?: return
        if (!ChatScreen.isChat(root)) return
        summarizer.cancel()
        chat = ChatScreen.chatName(root) ?: ""
        messages = emptyList()
        problem = null
        setState(State.Reading(0))
        overlay.showCard()
        reader = ChatReader(
            service = this,
            root = ::whatsAppRoot,
            handler = handler,
            onProgress = { read ->
                messages = read
                setState(State.Reading(read.size))
            },
            onDone = { result ->
                reader = null
                messages = result.messages
                problem = result.problem
                Log.d(TAG, "read ${messages.size} messages${result.problem?.let { ": $it" } ?: ""}")
                setState(if (messages.isEmpty()) State.Idle else State.Ready)
                if (messages.isEmpty()) {
                    overlay.hideCard()
                    overlay.toast(result.problem ?: "No messages on screen to read")
                }
            },
        ).also { it.start() }
    }

    // ---- The model ----

    private fun run(task: ChatSummarizer.Task, mode: ChatSummarizer.Mode = ChatSummarizer.Mode.default(this)) {
        if (messages.isEmpty()) return
        setState(State.Working(task, mode, null, ""))
        summarizer.start(chat, messages, task, mode, object : ChatSummarizer.Listener {
            override fun onProgress(progress: ChatSummarizer.Progress) {
                (state as? State.Working)?.let { setState(it.copy(progress = progress)) }
            }

            override fun onPartial(text: String) {
                (state as? State.Working)?.let { setState(it.copy(partial = text)) }
            }

            override fun onDone(text: String, model: String) {
                setState(State.Answered(task, text, model))
                if (!overlay.isCardShown) overlay.toast(if (task is ChatSummarizer.Task.Question) "Answer ready" else "Summary ready")
            }

            override fun onError(message: String) {
                setState(State.Ready)
                overlay.toast(message)
            }
        })
        tick()
    }

    /** Counts the time left down every second while the model works. */
    private val ticker = Runnable { tick() }

    private fun tick() {
        handler.removeCallbacks(ticker)
        if (state !is State.Working) return
        render()
        handler.postDelayed(ticker, 1_000)
    }

    private fun stop() {
        reader?.cancel()
        reader = null
        summarizer.cancel()
        setState(if (messages.isEmpty()) State.Idle else State.Ready)
    }

    // ---- What's shown ----

    private fun setState(new: State) {
        state = new
        render()
    }

    private fun render() {
        showPillState()
        if (!overlay.isCardShown) return
        val name = chat ?: "WhatsApp chat"
        val chatTools = listOf(
            ChatOverlay.Tool(R.drawable.ic_wa_instructions, "Instructions for this chat", marked = hasInstructions()) { openDialog(instructions = true) },
            ChatOverlay.Tool(R.drawable.ic_wa_clear, "Clear and start over") { clear() },
        )
        when (val s = state) {
            State.Idle -> overlay.hideCard()
            is State.Reading -> {
                overlay.setHeader(name, if (s.count == 0) "Reading from the top of the screen…" else "Reading… ${ChatStats.describe(messages)}")
                overlay.setTools(emptyList())
                overlay.setLoader(ChatOverlay.Loader.Busy)
                overlay.setBody(null)
                overlay.setActions(listOf(ChatOverlay.Action(R.drawable.ic_wa_stop, "Stop") { stop() }))
            }
            State.Ready -> {
                overlay.setHeader(name, readLine())
                overlay.setTools(chatTools)
                overlay.setLoader(ChatOverlay.Loader.None)
                overlay.setBody(null)
                overlay.setActions(listOf(
                    ChatOverlay.Action(R.drawable.ic_wa_sparkle, "Summarize", primary = true) { run(ChatSummarizer.Task.Summary) },
                    modesButton("Summarize with"),
                    ChatOverlay.Action(R.drawable.ic_wa_ask, "Ask") { ask() },
                ))
            }
            is State.Working -> {
                val doing = if (s.task is ChatSummarizer.Task.Question) "Answering" else "Summarizing"
                overlay.setHeader(name, "$doing ${messages.size} messages · ${timeLeft(s.progress)}")
                overlay.setTools(emptyList())
                overlay.setLoader(s.progress?.let { ChatOverlay.Loader.Progress(liveProgress(it)) } ?: ChatOverlay.Loader.Busy)
                overlay.setBody(questionHeader(s.task) + s.partial.ifEmpty { stageText(s) }, follow = s.partial.isNotEmpty())
                overlay.setActions(listOf(ChatOverlay.Action(R.drawable.ic_wa_stop, "Stop") { stop() }))
            }
            is State.Answered -> {
                overlay.setHeader(name, "${readLine()} · ${s.model}")
                overlay.setTools(chatTools)
                overlay.setLoader(ChatOverlay.Loader.None)
                overlay.setBody(questionHeader(s.task) + s.text)
                overlay.setActions(listOf(
                    ChatOverlay.Action(R.drawable.ic_wa_copy, "Copy", primary = true) { overlay.copy(name, s.text) },
                    ChatOverlay.Action(R.drawable.ic_wa_ask, "Ask") { ask() },
                    modesButton(if (s.task is ChatSummarizer.Task.Question) "Summarize with" else "Summarize again with"),
                ))
            }
        }
    }

    /** A ⋮ button that opens [modeMenu] under [heading]. */
    private fun modesButton(heading: String) =
        ChatOverlay.Action(R.drawable.ic_wa_more, "", description = heading) { overlay.toggleMenu(heading, modeMenu()) }

    /**
     * The ways a summary can be made just this once: Gemini at each reasoning level (with a
     * key), and the phone's model (with a model file). The default from Moddeck is ticked.
     */
    private fun modeMenu(): List<ChatOverlay.MenuItem> {
        val default = ChatSummarizer.Mode.default(this)
        val items = mutableListOf<ChatOverlay.MenuItem>()
        if (SummarySettings.geminiKey(this) != null) {
            val details = mapOf(
                SummarySettings.Reasoning.Full to "Most careful, slowest",
                SummarySettings.Reasoning.Light to "Nearly as good, much faster",
                SummarySettings.Reasoning.Off to "Fastest, may guess more",
            )
            SummarySettings.Reasoning.entries.forEach { r ->
                val mode = ChatSummarizer.Mode(SummarySettings.Engine.Gemini, r)
                val label = if (r == SummarySettings.Reasoning.Off) "Gemini · no reasoning" else "Gemini · ${r.title.lowercase()} reasoning"
                items += ChatOverlay.MenuItem(label, details[r], checked = mode == default) { run(ChatSummarizer.Task.Summary, mode) }
            }
        }
        if (ChatSummarizer.modelFile(this) != null) {
            val mode = ChatSummarizer.Mode(SummarySettings.Engine.OnDevice, default.reasoning)
            items += ChatOverlay.MenuItem("This phone", "Gemma, offline and private, slower", checked = default.engine == SummarySettings.Engine.OnDevice) {
                run(ChatSummarizer.Task.Summary, mode)
            }
        }
        return items
    }

    private fun hasInstructions() = chat?.let { SummarySettings.chatInstructions(this, it) } != null

    /** Reads again from what's on screen now, e.g. after scrolling to another start. */
    /**
     * Drops what was read and any answer, closes the card and turns the pill back into
     * Summarize, so another part of the chat can be summed up: scroll there, tap the pill.
     */
    private fun clear() {
        reader?.cancel()
        reader = null
        summarizer.cancel()
        messages = emptyList()
        overlay.hideCard()
        setState(State.Idle)
        showPillState()
        overlay.toast("Cleared. Scroll to where to start, then tap Summarize")
    }

    private fun readLine() = ChatStats.describe(messages) + (problem?.let { " · $it" } ?: "")

    private fun questionHeader(task: ChatSummarizer.Task) =
        if (task is ChatSummarizer.Task.Question) "Q: ${task.question}\n\n" else ""

    private fun stageText(s: State.Working) = when (s.progress?.stage) {
        null, ChatSummarizer.Stage.Loading -> "Loading the model…"
        ChatSummarizer.Stage.Reading -> when {
            s.mode.engine == SummarySettings.Engine.Gemini -> "Gemini is reading the chat…"
            s.progress.parts > 1 -> "Reading part ${s.progress.part} of ${s.progress.parts}…"
            else -> "Reading the messages…"
        }
        ChatSummarizer.Stage.Writing -> if ((s.progress.parts) > 1) "Taking notes on part ${s.progress.part} of ${s.progress.parts}…" else "Writing…"
    }

    private fun workLabel(s: State.Working): String {
        val stage = when (s.progress?.stage) {
            null, ChatSummarizer.Stage.Loading -> "Loading model"
            ChatSummarizer.Stage.Reading -> "Reading chat"
            ChatSummarizer.Stage.Writing -> "Writing"
        }
        return "$stage · ${timeLeft(s.progress)}"
    }

    /** Progress moves on with the clock between the model's updates. */
    private fun liveProgress(p: ChatSummarizer.Progress): Float {
        val left = (p.endsAt - SystemClock.uptimeMillis()).coerceAtLeast(0)
        val total = left / (1 - p.progress).coerceAtLeast(0.01f)
        return (1 - left / total.coerceAtLeast(1f)).coerceIn(p.progress, 0.99f)
    }

    private fun timeLeft(p: ChatSummarizer.Progress?): String {
        p ?: return "starting"
        val seconds = ((p.endsAt - SystemClock.uptimeMillis()) / 1000).toInt()
        return when {
            seconds <= 2 -> "almost done"
            seconds < 60 -> "~${seconds} s left"
            seconds < 600 -> "~${seconds / 60} min ${(seconds % 60) / 10 * 10} s left".replace(" 0 s", "")
            else -> "~${seconds / 60} min left"
        }
    }

    // ---- Dialogs ----

    private fun ask() = openDialog(instructions = false)

    private fun openDialog(instructions: Boolean) {
        val name = chat ?: return
        inDialog = true
        handler.removeCallbacks(foregroundCheck)
        overlay.setCardAway(true)
        overlay.hidePill()
        ChatInputActivity.onClosed = { result ->
            handler.post {
                ChatInputActivity.onClosed = null
                inDialog = false
                overlay.setCardAway(false)
                updatePill()
                when (result) {
                    is ChatInputActivity.Result.Question -> run(ChatSummarizer.Task.Question(result.text))
                    // New instructions change the summary, so a summary already shown is redone.
                    is ChatInputActivity.Result.InstructionsSaved ->
                        if (result.changed && (state as? State.Answered)?.task == ChatSummarizer.Task.Summary) run(ChatSummarizer.Task.Summary) else render()
                    ChatInputActivity.Result.Cancelled -> render()
                }
            }
        }
        startActivity(if (instructions) ChatInputActivity.instructions(this, name) else ChatInputActivity.question(this, name))
    }

    private fun onCardClosed() {
        // Reading needs the chat to stay put, so closing the card stops it; the model keeps
        // going, and the pill shows how far it is.
        if (state is State.Reading) stop()
        showPillState()
    }

    private var lastDumpRequest: String? = null

    /**
     * Debug builds only: `adb shell setprop debug.moddeck.whatsapp_dump N` with a new N saves
     * WhatsApp's screen structure, for studying its layout. Checked while WhatsApp is open.
     */
    private fun dumpIfAsked(root: AccessibilityNodeInfo?) {
        if (!BuildConfig.DEBUG || root == null) return
        val request = SystemProps.get("debug.moddeck.whatsapp_dump")
        if (lastDumpRequest == null) lastDumpRequest = request ?: ""
        if (request.isNullOrEmpty() || request == lastDumpRequest) return
        lastDumpRequest = request
        dump(root)
    }

    /** Saves the screen's node tree. */
    private fun dump(root: AccessibilityNodeInfo) {
        val dir = File(getExternalFilesDir(null), "whatsapp").apply { mkdirs() }
        val name = "dump-" + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        File(dir, "$name.txt").writeText(ScreenReader.dump(root))
        Log.d(TAG, "dumped tree to ${dir.absolutePath}/$name.txt")
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        running = false
        AccessibilityPause.detach(this)
        reader?.cancel()
        reader = null
        ChatInputActivity.onClosed = null
        handler.removeCallbacksAndMessages(null)
        if (::summarizer.isInitialized) summarizer.close()
        if (::overlay.isInitialized) overlay.hideAll()
        super.onDestroy()
    }
}
