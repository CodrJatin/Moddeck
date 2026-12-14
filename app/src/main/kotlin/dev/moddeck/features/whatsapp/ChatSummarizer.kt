package dev.moddeck.features.whatsapp

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import com.google.ai.edge.litertlm.Backend
import dev.moddeck.core.system.SystemProps
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import kotlin.math.sqrt

/**
 * Summarises chats, or answers questions about them, with a model that runs on the phone,
 * through LiteRT-LM, or with Gemini over the internet when that's chosen in the app's
 * settings ([SummarySettings.engine]).
 *
 * The on-device model is a `.litertlm` file in the app's `models` folder, chosen in the app's
 * settings. Made for Gemma 4 E2B (`gemma-4-E2B-it.litertlm`,
 * about 1.7 GB of memory on the CPU). It's loaded on first use and unloaded after a few idle
 * minutes.
 *
 * A chat that doesn't fit the context set here is done in parts: notes on each part, then
 * the answer from the notes. How long a job will take is estimated from [Speed], which
 * learns this phone's speed from past runs.
 */
class ChatSummarizer(private val context: Context) {
    companion object {
        private const val TAG = "ModdeckWhatsApp"
        /** Context for prompt and answer together. The model takes up to 32k; more costs memory. */
        private const val CONTEXT_TOKENS = 8192
        private const val ANSWER_TOKENS = 1200
        private const val PROMPT_TOKENS = 700
        /**
         * LiteRT-LM can't count tokens from Kotlin, so text is measured in characters.
         * Hinglish and names run to about 3 characters a token with Gemma's tokenizer.
         */
        private const val CHARS_PER_TOKEN = 3
        private const val IDLE_UNLOAD_MS = 3 * 60_000L
        /** How long to wait before asking a busy Gemini model again, per retry. */
        private val BUSY_RETRY_MS = listOf(2_000L, 5_000L)
        /** An answer is cut off past this, in case the model rambles. */
        private const val MAX_ANSWER_CHARS = 4_000

        fun modelDir(context: Context) = File(context.getExternalFilesDir(null), "models")

        /** The newest `.litertlm` file in [modelDir], if any. */
        fun modelFile(context: Context): File? =
            modelDir(context).listFiles { f -> f.isFile && f.name.endsWith(".litertlm") }?.maxByOrNull { it.lastModified() }
    }

    /** What does a job: the phone's model, or Gemini at some reasoning level. */
    data class Mode(val engine: SummarySettings.Engine, val reasoning: SummarySettings.Reasoning) {
        companion object {
            /** The one chosen in Moddeck's settings. */
            fun default(context: Context) = Mode(SummarySettings.engine(context), SummarySettings.geminiReasoning(context))
        }
    }

    sealed interface Task {
        data object Summary : Task
        data class Question(val question: String) : Task
    }

    enum class Stage { Loading, Reading, Writing }

    /**
     * Where a job is. [endsAt] is when it should be done, in [SystemClock.uptimeMillis] time,
     * and [progress] how far along it is, 0..1; both are estimates.
     */
    data class Progress(val stage: Stage, val endsAt: Long, val progress: Float, val part: Int = 1, val parts: Int = 1)

    interface Listener {
        fun onProgress(progress: Progress)
        /** The answer so far; it grows as the model writes. */
        fun onPartial(text: String)
        /** The whole answer, and the name of the model that wrote it. */
        fun onDone(text: String, model: String)
        fun onError(message: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor()
    private val speed = Speed(context, "whatsapp_model_speed", defaultRead = 400f, defaultWrite = 18f)
    /** Gemini's speed: mostly the time it thinks before writing, learnt like the phone's. */
    private val geminiSpeed = Speed(context, "whatsapp_gemini_speed", defaultRead = 400f, defaultWrite = 150f)
    @Volatile private var gemini: GeminiClient? = null
    private var engine: Engine? = null
    private var loadedFrom: File? = null
    @Volatile private var conversation: Conversation? = null
    @Volatile private var run = 0

    // A job that finishes after [close] still posts this; the worker is shut down by then.
    private val unload = Runnable { if (!worker.isShutdown) worker.execute { closeModel() } }

    /**
     * Does [task] for [messages] from the chat called [chat], in [mode]. Replaces any job in
     * progress.
     */
    fun start(chat: String?, messages: List<ChatMessage>, task: Task, mode: Mode, listener: Listener) {
        val id = ++run
        cancelCurrent()
        main.removeCallbacks(unload)
        worker.execute {
            fun live() = id == run
            if (mode.engine == SummarySettings.Engine.Gemini) {
                withGemini(chat, messages, task, mode.reasoning, listener, ::live)
                return@execute
            }
            try {
                ModelDownload.settle(context)
                val file = modelFile(context)
                if (file == null) {
                    main.post { if (live()) listener.onError("No model yet. Download it on Moddeck's WhatsApp summaries page.") }
                    return@execute
                }
                val chatText = ChatText.forModel(messages)
                val chatNote = chat?.let { SummarySettings.chatInstructions(context, it) }
                val budget = (CONTEXT_TOKENS - ANSWER_TOKENS - PROMPT_TOKENS) * CHARS_PER_TOKEN
                val parts = split(chatText.lines(), budget)
                val plan = Plan(speed, task, needsLoad = !(engine != null && loadedFrom == file), parts.map { it.length })
                Log.d(TAG, "${task.javaClass.simpleName}: ${messages.size} messages, ${chatText.length} chars in ${parts.size} part(s), about ${plan.totalMs / 1000}s")
                val tracker = Tracker(plan) { p -> main.post { if (live()) listener.onProgress(p) } }

                tracker.loading()
                val model = loadModel(file)
                tracker.loaded()

                val text = if (parts.size == 1) parts[0] else {
                    parts.mapIndexed { k, part ->
                        if (!live()) return@execute
                        tracker.reading(k)
                        generate(model, Prompts.part(chat, part, k + 1, parts.size, chatNote, task)) { tracker.writing(k, it.length) }
                    }.joinToString("\n")
                }
                if (!live()) return@execute
                val last = parts.size
                tracker.reading(last.takeIf { parts.size > 1 } ?: 0)
                val prompt = if (parts.size == 1) Prompts.full(context, chat, text, chatNote, task) else Prompts.combine(context, chat, text, chatNote, task)
                val answer = generate(model, prompt) { partial ->
                    tracker.writing(if (parts.size > 1) last else 0, partial.length)
                    main.post { if (live()) listener.onPartial(PlainText.from(partial)) }
                }
                if (parts.size == 1) speed.learnAnswer(task, chatText.length, answer.length)
                main.post { if (live()) listener.onDone(PlainText.from(answer), "This phone") }
            } catch (e: Throwable) {
                Log.e(TAG, "model failed", e)
                main.post { if (live()) listener.onError("Failed: ${e.message ?: e.javaClass.simpleName}") }
            } finally {
                if (!worker.isShutdown) main.postDelayed(unload, IDLE_UNLOAD_MS)
            }
        }
    }

    /** Stops a job in progress; its listener hears nothing more. */
    fun cancel() {
        run++
        cancelCurrent()
    }

    fun close() {
        cancel()
        main.removeCallbacks(unload)
        worker.execute { closeModel() }
        worker.shutdown()
    }

    /**
     * Debug builds only, after `adb shell setprop debug.moddeck.gemini_compare 1`: times every
     * reasoning level on the newest 100 and the newest 50 of [messages] (sizes there are
     * enough messages for), with the same prompt per size, and saves each answer with its
     * timings to `files/whatsapp/compare-<size>-<level>.txt`. Runs after the card's answer.
     */
    private fun compareReasoning(
        client: GeminiClient, model: String, chat: String?, messages: List<ChatMessage>, task: Task, live: () -> Boolean,
    ) {
        if (!dev.moddeck.BuildConfig.DEBUG || SystemProps.get("debug.moddeck.gemini_compare") != "1") return
        val dir = File(context.getExternalFilesDir(null), "whatsapp").apply { mkdirs() }
        val chatNote = chat?.let { SummarySettings.chatInstructions(context, it) }
        for (size in listOf(100, 50).filter { it <= messages.size }) {
            val chatText = ChatText.forModel(messages.takeLast(size))
            val prompt = Prompts.full(context, chat, chatText, chatNote, task)
            for (level in SummarySettings.Reasoning.entries) {
                if (!live()) return
                val started = SystemClock.uptimeMillis()
                var firstAt = 0L
                val text = runCatching {
                    client.generate(model, prompt, level) { if (firstAt == 0L) firstAt = SystemClock.uptimeMillis() }
                }.getOrElse { "Failed: ${it.message}" }
                val end = SystemClock.uptimeMillis()
                val think = if (firstAt > 0) firstAt - started else -1
                val line = "$size messages (${chatText.length} chars) · $model · ${level.name} (sent ${client.lastThinking}) · " +
                    "first words after ${think}ms · total ${end - started}ms · ${text.length} chars"
                File(dir, "compare-$size-${level.name}.txt").writeText("$line\n\n${PlainText.from(text)}\n")
                Log.d(TAG, "timing: $line")
            }
        }
    }

    private fun cancelCurrent() {
        conversation?.let { runCatching { it.cancelProcess() } }
        gemini?.cancel()
    }

    /**
     * Does [task] with Gemini: the whole chat in one request, since Gemini's context holds
     * far longer chats than the phone's model. Picks the best model the key can use the
     * first time, and keeps it.
     */
    private fun withGemini(
        chat: String?, messages: List<ChatMessage>, task: Task, reasoning: SummarySettings.Reasoning,
        listener: Listener, live: () -> Boolean,
    ) {
        val key = SummarySettings.geminiKey(context)
        if (key == null) {
            main.post { if (live()) listener.onError("No Gemini API key yet. Add one in Moddeck's WhatsApp summaries page.") }
            return
        }
        val client = GeminiClient(key)
        gemini = client
        try {
            val chatText = ChatText.forModel(messages)
            val chatNote = chat?.let { SummarySettings.chatInstructions(context, it) }
            val prompt = Prompts.full(context, chat, chatText, chatNote, task)
            val plan = Plan(geminiSpeed, task, needsLoad = false, listOf(chatText.length))
            val tracker = Tracker(plan) { p -> main.post { if (live()) listener.onProgress(p) } }
            tracker.reading(0)
            val available = GeminiModels.available(context, client)
            val chosen = SummarySettings.geminiModel(context) ?: GeminiClient.best(available)?.also {
                SummarySettings.setGeminiModel(context, it)
            }
            val chain = GeminiModels.chain(chosen, available)
            if (chain.isEmpty()) error("This key can't use any Gemini model")
            if (!live()) return
            Log.d(TAG, "${task.javaClass.simpleName}: ${messages.size} messages, ${chatText.length} chars, chain ${chain.joinToString()}")
            val started = SystemClock.uptimeMillis()
            var firstAt = 0L
            val onPartial: (String) -> Unit = { partial ->
                if (firstAt == 0L) firstAt = SystemClock.uptimeMillis()
                tracker.writing(0, partial.length)
                main.post { if (live()) listener.onPartial(PlainText.from(partial)) }
            }
            // Down the chain until a model answers: past ones used up for the day, busy, or
            // over their per-minute limit. Other errors stop it.
            var used: String? = null
            var answer = ""
            var lastError: GeminiClient.ApiException? = null
            chain@ for (model in chain) {
                if (GeminiModels.isOut(context, model)) continue
                // A model that says it's busy usually isn't for long: ask it again a couple
                // of times, a little later each time, before moving on.
                for (wait in listOf(0L) + BUSY_RETRY_MS) {
                    if (wait > 0) {
                        Log.d(TAG, "$model is busy, asking again in ${wait}ms")
                        Thread.sleep(wait)
                    }
                    if (!live()) return
                    try {
                        answer = client.generate(model, prompt, reasoning, onPartial)
                        used = model
                        break@chain
                    } catch (e: GeminiClient.ApiException) {
                        if (GeminiModels.isFinal(e) || firstAt != 0L) throw e
                        lastError = e
                        if (!GeminiModels.isBusy(e)) break
                    }
                }
                lastError?.let { GeminiModels.noteFailure(context, model, it) }
                Log.d(TAG, "$model: ${lastError?.code}, trying the next model")
            }
            if (!live()) return
            if (used == null) throw GeminiClient.ApiException(
                if (lastError == null || lastError.code == 429) "Every Gemini model on this key is used up for today. They're back at ${GeminiModels.resetTime()}."
                else "Gemini is busy right now. Try again in a minute.",
            )
            val end = SystemClock.uptimeMillis()
            if (firstAt > 0) geminiSpeed.learnRun(prompt.length, firstAt - started, answer.length, end - firstAt)
            geminiSpeed.learnAnswer(task, chatText.length, answer.length)
            Log.d(TAG, "$used, reasoning ${reasoning.name} (${client.lastThinking}): first words after ${firstAt - started}ms, ${answer.length} chars in ${end - firstAt}ms")
            main.post { if (live()) listener.onDone(PlainText.from(answer), GeminiModels.name(used)) }
            compareReasoning(client, used, chat, messages, task, live)
        } catch (e: Throwable) {
            Log.e(TAG, "Gemini failed", e)
            val message = when (e) {
                is GeminiClient.ApiException -> e.message
                is java.net.UnknownHostException -> "No internet connection"
                is java.net.SocketTimeoutException -> "Gemini took too long to answer"
                else -> "Failed: ${e.message ?: e.javaClass.simpleName}"
            }
            main.post { if (live()) listener.onError(message ?: "Gemini failed") }
        } finally {
            gemini = null
        }
    }

    /**
     * Loads [file], on the GPU where that works: it reads prompts much faster than the CPU.
     * If the GPU fails, the CPU is used, and remembered so the GPU isn't tried again.
     */
    private fun loadModel(file: File): Engine {
        engine?.let { if (loadedFrom == file) return it }
        closeModel()
        val prefs = context.getSharedPreferences("whatsapp_model_speed", Context.MODE_PRIVATE)
        val tryGpu = !prefs.getBoolean("gpu_failed", false)
        if (tryGpu) {
            runCatching { return start(file, Backend.GPU(), "GPU") }.onFailure {
                Log.w(TAG, "GPU load failed, using the CPU", it)
                prefs.edit { putBoolean("gpu_failed", true) }
            }
        }
        return start(file, Backend.CPU(), "CPU")
    }

    private fun start(file: File, backend: Backend, name: String): Engine {
        val started = SystemClock.uptimeMillis()
        val config = EngineConfig(
            modelPath = file.absolutePath,
            backend = backend,
            maxNumTokens = CONTEXT_TOKENS,
            // Lets the second load reuse work from the first.
            cacheDir = context.cacheDir.path,
        )
        return Engine(config).also {
            it.initialize()
            engine = it
            loadedFrom = file
            val ms = SystemClock.uptimeMillis() - started
            speed.learnLoad(ms)
            Log.d(TAG, "loaded ${file.name} on the $name in ${ms}ms")
        }
    }

    private fun closeModel() {
        engine?.let { runCatching { it.close() } }
        engine = null
        loadedFrom = null
    }

    /** Groups lines into parts of at most [budget] characters; a single overlong line is cut. */
    private fun split(lines: List<String>, budget: Int): List<String> {
        val parts = mutableListOf<String>()
        val current = StringBuilder()
        for (raw in lines) {
            val line = if (raw.length > budget) raw.take(budget - 2) + " …" else raw
            if (current.length + line.length + 1 > budget && current.isNotEmpty()) {
                parts += current.toString()
                current.clear()
            }
            current.append(line).append('\n')
        }
        if (current.isNotEmpty()) parts += current.toString()
        return parts.ifEmpty { listOf("") }
    }

    private fun textOf(message: Message): String =
        message.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }

    /** Asks [prompt] in a fresh conversation and waits for the whole answer. */
    private fun generate(model: Engine, prompt: String, onPartial: (String) -> Unit): String {
        val config = ConversationConfig(
            samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.3, seed = 0),
            maxOutputToken = ANSWER_TOKENS,
        )
        val started = SystemClock.uptimeMillis()
        var firstAt = 0L
        model.createConversation(config).use { c ->
            conversation = c
            try {
                val text = StringBuilder()
                val done = CountDownLatch(1)
                var failure: Throwable? = null
                var capped = false
                c.sendMessageAsync(prompt, object : MessageCallback {
                    override fun onMessage(message: Message) {
                        if (capped) return
                        if (firstAt == 0L) firstAt = SystemClock.uptimeMillis()
                        text.append(textOf(message))
                        onPartial(text.toString())
                        if (text.length > MAX_ANSWER_CHARS) {
                            capped = true
                            runCatching { c.cancelProcess() }
                        }
                    }

                    override fun onDone() = done.countDown()

                    override fun onError(throwable: Throwable) {
                        if (!capped) failure = throwable
                        done.countDown()
                    }
                })
                done.await()
                failure?.let { throw it }
                val end = SystemClock.uptimeMillis()
                if (firstAt > 0) speed.learnRun(prompt.length, firstAt - started, text.length, end - firstAt)
                Log.d(TAG, "read ${prompt.length} chars in ${firstAt - started}ms, wrote ${text.length} chars in ${end - firstAt}ms" + if (capped) " (capped)" else "")
                return text.toString()
            } finally {
                conversation = null
            }
        }
    }
}

/**
 * How fast this phone runs the model, learnt from past runs: how long a load takes, how
 * fast the model reads a prompt and writes an answer, and how long answers turn out. Each
 * run is averaged in with the ones before, so the estimate follows the most recent runs.
 * Until there's a run, the defaults given are used (for the phone, measured on a Galaxy A16).
 */
class Speed(context: Context, file: String, private val defaultRead: Float, private val defaultWrite: Float) {
    private val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)

    private fun get(key: String, default: Float) = prefs.getFloat(key, default)
    private fun learn(key: String, value: Float) {
        if (!value.isFinite() || value <= 0f) return
        val old = prefs.getFloat(key, Float.NaN)
        prefs.edit { putFloat(key, if (old.isNaN()) value else (old + value) / 2) }
    }

    val loadMs get() = get("load_ms", 10_000f)
    /** Prompt characters read per second. */
    val readRate get() = get("read_rate", defaultRead)
    /** Answer characters written per second. */
    val writeRate get() = get("write_rate", defaultWrite)

    /** Answers grow with the square root of the chat's length; this is the factor, per kind of task. */
    fun answerFactor(task: ChatSummarizer.Task) =
        if (task is ChatSummarizer.Task.Question) get("answer_q2", 8f) else get("answer_s2", 18f)

    fun expectedAnswer(task: ChatSummarizer.Task, inputChars: Int): Int =
        (answerFactor(task) * sqrt(inputChars.toFloat().coerceAtLeast(1f))).toInt().coerceIn(150, 4_000)

    fun learnLoad(ms: Long) = learn("load_ms", ms.toFloat())

    fun learnRun(promptChars: Int, readMs: Long, answerChars: Int, writeMs: Long) {
        if (readMs > 200) learn("read_rate", promptChars * 1000f / readMs)
        if (writeMs > 1_000 && answerChars > 50) learn("write_rate", answerChars * 1000f / writeMs)
    }

    fun learnAnswer(task: ChatSummarizer.Task, inputChars: Int, answerChars: Int) {
        val key = if (task is ChatSummarizer.Task.Question) "answer_q2" else "answer_s2"
        learn(key, answerChars / sqrt(inputChars.toFloat().coerceAtLeast(1f)))
    }
}

/** The steps of one job and how long each should take, in milliseconds. */
private class Plan(speed: Speed, task: ChatSummarizer.Task, needsLoad: Boolean, partChars: List<Int>) {
    private val promptOverhead = 900
    val loadMs = if (needsLoad) speed.loadMs.toLong() else 0L
    val readRate = speed.readRate
    val writeRate = speed.writeRate
    /** Per step (each part's notes, then the answer): characters read and expected to be written. */
    val steps: List<Pair<Int, Int>> = if (partChars.size == 1) {
        listOf(partChars[0] + promptOverhead to speed.expectedAnswer(task, partChars[0]))
    } else {
        val notes = partChars.map { (it / 8).coerceIn(300, 1_200) }
        partChars.indices.map { partChars[it] + promptOverhead to notes[it] } +
            (notes.sum() + promptOverhead to speed.expectedAnswer(task, partChars.sum()))
    }

    fun readMs(step: Int) = (steps[step].first * 1000f / readRate).toLong()
    fun writeMs(step: Int, written: Int = 0) = ((steps[step].second - written).coerceAtLeast(0) * 1000f / writeRate).toLong()
    fun stepMs(step: Int) = readMs(step) + writeMs(step)
    val totalMs get() = loadMs + steps.indices.sumOf { stepMs(it) }
}

/** Turns where a job is into [ChatSummarizer.Progress] updates with a time left. */
private class Tracker(private val plan: Plan, private val report: (ChatSummarizer.Progress) -> Unit) {
    private val started = SystemClock.uptimeMillis()
    private val parts = plan.steps.size.let { if (it == 1) 1 else it - 1 }

    private fun send(stage: ChatSummarizer.Stage, step: Int, leftMs: Long) {
        val now = SystemClock.uptimeMillis()
        val elapsed = now - started
        val progress = elapsed.toFloat() / (elapsed + leftMs).coerceAtLeast(1)
        report(ChatSummarizer.Progress(stage, now + leftMs, progress.coerceIn(0f, 0.99f), (step + 1).coerceAtMost(parts), parts))
    }

    private fun after(step: Int) = (step + 1 until plan.steps.size).sumOf { plan.stepMs(it) }

    fun loading() = send(ChatSummarizer.Stage.Loading, 0, plan.totalMs)
    fun loaded() = Unit
    fun reading(step: Int) = send(ChatSummarizer.Stage.Reading, step, plan.stepMs(step) + after(step))

    private var lastSent = 0L
    fun writing(step: Int, written: Int) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSent < 500) return
        lastSent = now
        send(ChatSummarizer.Stage.Writing, step, plan.writeMs(step, written) + after(step))
    }
}

/**
 * What the model is given: the messages first, then any instructions for this chat, then the
 * master prompt ([SummarySettings]) or the question. Instructions come last because models
 * follow best what they read last.
 */
object Prompts {
    private fun where(chat: String?) = if (chat != null) "the WhatsApp chat \"$chat\"" else "a WhatsApp chat"

    private const val LAYOUT = """Each line is: number, the time where the chat picks up after a gap, sender, then the message. "(reply to 3)" means it replies to message 3; "(reply to Name: "…")" quotes an older message it replies to. Lines in [brackets] give the day. "You" is me."""

    private fun note(chatNote: String?) = if (chatNote != null) "Instructions for this chat: $chatNote\n" else ""

    private fun ask(context: Context, task: ChatSummarizer.Task) = when (task) {
        ChatSummarizer.Task.Summary -> SummarySettings.masterPrompt(context) +
            "\nDon't mention message numbers."
        is ChatSummarizer.Task.Question -> """
Answer my question about the chat: ${task.question}
Answer in English, briefly, using only what is in the chat, and say who said what when it matters. If the chat doesn't say, answer "The chat doesn't say." Don't mention message numbers. Write plain text.""".trim()
    }

    fun full(context: Context, chat: String?, messages: String, chatNote: String?, task: ChatSummarizer.Task) = """
Messages from ${where(chat)}, oldest first. $LAYOUT
---
$messages
---
${note(chatNote)}${ask(context, task)}""".trim()

    /** For chats too long for one go: notes on each part, used for the answer afterwards. */
    fun part(chat: String?, messages: String, index: Int, total: Int, chatNote: String?, task: ChatSummarizer.Task) = """
Part $index of $total of the messages from ${where(chat)}, oldest first. $LAYOUT
---
$messages
---
${note(chatNote)}Write short notes on the messages above, one line per topic: what was decided, planned, asked or shared, by whom, with dates, times and numbers, and anything asked of me. Skip small talk.${if (task is ChatSummarizer.Task.Question) " Include everything about: ${task.question}" else ""} Write in English. Don't quote messages word for word or mention message numbers.""".trim()

    fun combine(context: Context, chat: String?, notes: String, chatNote: String?, task: ChatSummarizer.Task) = """
Notes on the messages from ${where(chat)}, in order. "You" is me.
---
$notes
---
${note(chatNote)}${ask(context, task)}""".trim()
}

/** Turns the model's markdown into plain text for the panel, which can't show formatting. */
object PlainText {
    private val BOLD = Regex("""\*\*(.+?)\*\*|__(.+?)__""")
    private val BULLET = Regex("""^([ \t]*)[*\-+][ \t]+""", RegexOption.MULTILINE)
    private val HEADING = Regex("""^#{1,6}\s+""", RegexOption.MULTILINE)
    private val BLANKS = Regex("""\n{3,}""")

    fun from(markdown: String): String = markdown
        .replace(BOLD) { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        .replace(HEADING, "")
        .replace(BULLET) { m -> if (m.groupValues[1].length >= 2) "    ◦ " else "• " }
        .replace("**", "")
        .replace(BLANKS, "\n\n")
        .trim()
}
