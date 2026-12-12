package dev.toolkit.features.whatsapp

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.toolkit.R
import dev.toolkit.core.Requirement
import dev.toolkit.ui.Banner
import dev.toolkit.ui.ButtonKind
import dev.toolkit.ui.FieldLabel
import dev.toolkit.ui.FieldShape
import dev.toolkit.ui.Group
import dev.toolkit.ui.GroupDivider
import dev.toolkit.ui.Hint
import dev.toolkit.ui.ListRow
import dev.toolkit.ui.ModButton
import dev.toolkit.ui.OptionCard
import dev.toolkit.ui.Pill
import dev.toolkit.ui.ProgressBar
import dev.toolkit.ui.RadioRow
import dev.toolkit.ui.SectionLabel
import dev.toolkit.ui.SwitchRow
import dev.toolkit.ui.Tone
import dev.toolkit.ui.crossFade
import dev.toolkit.ui.fadeSpec
import dev.toolkit.ui.fieldColors
import dev.toolkit.ui.rememberHaptics
import dev.toolkit.ui.theme.Moddeck
import kotlinx.coroutines.delay
import java.io.File
import kotlin.concurrent.thread

/**
 * The setup step that gives summaries something to write them: the model on the phone, or a
 * Gemini key. Its content is the engine choice with the model download or the key.
 */
object SummaryEngineRequirement : Requirement() {
    override val id = "summary_engine"
    override val title = "Get the model, or add a Gemini key"

    override fun isMet(context: Context): Boolean = when (SummarySettings.engine(context)) {
        SummarySettings.Engine.Gemini -> SummarySettings.geminiKey(context) != null
        SummarySettings.Engine.OnDevice -> {
            ModelDownload.settle(context)
            ChatSummarizer.modelFile(context) != null
        }
    }

    @Composable
    override fun SetupContent(onChanged: () -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { EngineAndSource(inCard = false, onChanged = onChanged) }
    }
}

/**
 * The WhatsApp page's settings: what writes the summaries (with the model or the key), the
 * master prompt and per-chat instructions. While the setup step is open the engine part lives
 * there instead.
 */
@Composable
fun WhatsAppSettings() {
    val context = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val ready = remember(version) { SummaryEngineRequirement.isMet(context) }
    Column {
        if (ready) {
            EngineAndSource(inCard = true, onChanged = { version++ })
            Spacer(Modifier.padding(top = 4.dp))
        }
        SectionLabel("Prompts")
        Group { Column(Modifier.padding(16.dp)) { MasterPromptSection() } }
        SectionLabel("Chat instructions")
        Group { Column(Modifier.padding(vertical = 4.dp)) { ChatInstructionsSection() } }
    }
}

@Composable
private fun EngineAndSource(inCard: Boolean, onChanged: () -> Unit) {
    val context = LocalContext.current
    var engine by remember { mutableStateOf(SummarySettings.engine(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel("Summaries are written by")
        OptionCard(
            title = "This phone",
            subtitle = "Gemma, on the phone. Private and offline, slower and simpler.",
            selected = engine == SummarySettings.Engine.OnDevice,
            badge = "Private",
            onClick = { engine = SummarySettings.Engine.OnDevice; SummarySettings.setEngine(context, engine); onChanged() },
        )
        OptionCard(
            title = "Gemini",
            subtitle = "Google's model, over the internet. Faster and much better, but the chat is sent to Google.",
            selected = engine == SummarySettings.Engine.Gemini,
            onClick = { engine = SummarySettings.Engine.Gemini; SummarySettings.setEngine(context, engine); onChanged() },
        )
    }
    if (inCard) SectionLabel(if (engine == SummarySettings.Engine.Gemini) "Gemini" else "Model")
    else Spacer(Modifier.padding(top = 6.dp))
    AnimatedContent(engine, transitionSpec = crossFade(200, 120), label = "engine") { e ->
        if (e == SummarySettings.Engine.Gemini) {
            if (inCard) Group { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { GeminiSection(onChanged) } }
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { GeminiSection(onChanged) }
        } else {
            ModelCard(onChanged)
        }
    }
}

/**
 * The model, following DESIGN.md's download pattern: what it is and its size, then progress
 * with speed and time left, then Ready. A file already on the phone can be used instead.
 */
@Composable
fun ModelCard(onChanged: () -> Unit) {
    val context = LocalContext.current
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    var state by remember { mutableStateOf(ModelDownload.state(context)) }
    var error by remember { mutableStateOf<String?>(null) }
    var wifiOnly by remember { mutableStateOf(ModelDownload.wifiOnly(context)) }
    var copying by remember { mutableStateOf<Float?>(null) }
    // Speed, from the last two readings.
    var lastBytes by remember { mutableLongStateOf(-1L) }
    var lastAt by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableDoubleStateOf(0.0) }

    val running = state is ModelDownload.State.Running
    LaunchedEffect(running) {
        while (running) {
            delay(1_000)
            val next = ModelDownload.state(context)
            if (next is ModelDownload.State.Running) {
                val now = System.currentTimeMillis()
                if (lastBytes >= 0 && next.done > lastBytes) {
                    val instant = (next.done - lastBytes) * 1000.0 / (now - lastAt).coerceAtLeast(1)
                    speed = if (speed == 0.0) instant else speed * 0.7 + instant * 0.3
                }
                if (next.waiting != null) speed = 0.0
                lastBytes = next.done; lastAt = now
            }
            if (next !is ModelDownload.State.Running) {
                if (next is ModelDownload.State.Ready) haptics.confirm() else haptics.reject()
                state = next
                onChanged()
                break
            }
            state = next
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        error = null
        copying = 0f
        ModelImport.copy(context, uri,
            onProgress = { copying = it },
            onDone = { e ->
                copying = null
                error = e
                state = ModelDownload.state(context)
                onChanged()
            },
        )
    }

    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    val file = (state as? ModelDownload.State.Ready)?.file
                    Text(
                        if (file == null || file.name == ModelDownload.FILE) ModelDownload.NAME else file.name,
                        style = Moddeck.type.heading, color = c.text,
                    )
                    Text(
                        if (file != null) Formatter.formatShortFileSize(context, file.length()) + " · on this phone"
                        else "${ModelDownload.gb(ModelDownload.SIZE)} · ${ModelDownload.SOURCE}",
                        style = Moddeck.type.mono, color = c.textMuted,
                    )
                }
                if (state is ModelDownload.State.Ready) Pill("Ready")
            }

            when (val s = state) {
                is ModelDownload.State.Ready -> Hint("Summaries run on this phone with this model. Delete it in Settings › Storage.")

                is ModelDownload.State.Running -> {
                    val p = s.done.toFloat() / s.total
                    ProgressBar(p, height = 8.dp)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${ModelDownload.gb2(s.done)} / ${ModelDownload.gb2(s.total)} GB", Modifier.weight(1f), style = Moddeck.type.mono, color = c.text)
                        Text("${(p * 100).toInt()}%", style = Moddeck.type.mono, color = c.text)
                    }
                    Hint(
                        s.waiting ?: if (speed > 0) {
                            val left = ((s.total - s.done) / speed).toLong()
                            "%.1f MB/s · about %s left".format(speed / 1e6, duration(left))
                        } else "Starting…",
                    )
                    ModButton("Cancel", onClick = {
                        ModelDownload.cancel(context)
                        state = ModelDownload.State.None
                        lastBytes = -1; speed = 0.0
                    }, kind = ButtonKind.Secondary)
                    Hint("It keeps going if you leave Moddeck; Android shows its progress in a notification.")
                }

                is ModelDownload.State.Failed -> {
                    Banner(s.reason, "What came in so far was kept where Android could.", tone = Tone.Error)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModButton("Retry", onClick = {
                            error = ModelDownload.start(context)
                            state = ModelDownload.state(context)
                        })
                        ModButton("Dismiss", onClick = { ModelDownload.dismiss(context); state = ModelDownload.State.None }, kind = ButtonKind.Text)
                    }
                }

                ModelDownload.State.None -> {
                    Hint("Gemma reads the chat and writes the summary without the internet. Downloaded once from ${ModelDownload.SOURCE}, under the Apache 2.0 licence.")
                    SwitchRow(
                        title = "Wi-Fi only",
                        subtitle = "Wait for Wi-Fi instead of using mobile data",
                        checked = wifiOnly,
                        onCheckedChange = { wifiOnly = it; ModelDownload.setWifiOnly(context, it) },
                    )
                    copying?.let { p ->
                        ProgressBar(p)
                        Hint("Copying… ${(p * 100).toInt()}%")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ModButton(
                            "Download · ${ModelDownload.gb(ModelDownload.SIZE)}",
                            icon = R.drawable.ic_download,
                            enabled = copying == null,
                            onClick = {
                                error = ModelDownload.start(context)
                                if (error != null) haptics.reject()
                                state = ModelDownload.state(context)
                            },
                        )
                        ModButton("Use a file I have", onClick = { picker.launch(arrayOf("*/*")) }, kind = ButtonKind.Text, enabled = copying == null)
                    }
                }
            }
            error?.let { Banner(it, null, tone = Tone.Error) }
        }
    }
}

private fun duration(seconds: Long): String = when {
    seconds < 60 -> "1 min"
    seconds < 3600 -> "${seconds / 60} min"
    else -> "${seconds / 3600} h ${seconds % 3600 / 60} min"
}

@Composable
private fun GeminiSection(onChanged: () -> Unit) {
    val context = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    var key by remember { mutableStateOf(SummarySettings.geminiKey(context).orEmpty()) }
    var savedKey by remember { mutableStateOf(key) }
    var model by remember { mutableStateOf(SummarySettings.geminiModel(context)) }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var checking by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var menu by remember { mutableStateOf(false) }

    // Saves the key, then lists the models it can use and picks the best unless one is chosen.
    fun check() {
        SummarySettings.setGeminiKey(context, key)
        savedKey = key.trim()
        onChanged()
        if (savedKey.isEmpty()) { models = emptyList(); message = null; return }
        checking = true
        message = null
        thread(name = "gemini-models") {
            val result = runCatching { GeminiClient(savedKey).models() }
            main.post {
                checking = false
                result.onSuccess { list ->
                    models = list
                    GeminiModels.remember(context, list)
                    if (list.isEmpty()) {
                        message = "This key works, but can't use any Gemini text model"
                    } else {
                        if (model == null || model !in list) {
                            model = list.first()
                            SummarySettings.setGeminiModel(context, model)
                        }
                        message = "Key works · ${list.size} models available"
                    }
                }.onFailure {
                    message = when (it) {
                        is java.net.UnknownHostException -> "No internet connection"
                        else -> it.message ?: "Couldn't reach Gemini"
                    }
                }
            }
        }
    }

    FieldLabel("Gemini API key")
    Hint("Get a free key at aistudio.google.com/apikey. It's stored only in Moddeck's private storage.")
    OutlinedTextField(
        value = key,
        onValueChange = { key = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("AIza…") },
        visualTransformation = PasswordVisualTransformation(),
        textStyle = Moddeck.type.mono.copy(fontSize = Moddeck.type.body.fontSize),
        shape = FieldShape,
        colors = fieldColors(),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ModButton(
            if (key.trim() != savedKey) "Save and check" else "Check key",
            onClick = { check() },
            kind = ButtonKind.Secondary,
            enabled = !checking && key.isNotBlank(),
        )
        ModButton("Get a key", kind = ButtonKind.Text, onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        })
    }
    if (checking) ProgressBar(0.6f)
    message?.let { Hint(it) }

    FieldLabel("Model", Modifier.padding(top = 8.dp))
    Box {
        ModButton(
            model ?: "Best available, picked on first use",
            onClick = { menu = true },
            kind = ButtonKind.Secondary,
            enabled = models.isNotEmpty(),
        )
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            models.forEachIndexed { i, id ->
                DropdownMenuItem(
                    text = {
                        val notes = listOfNotNull(
                            "best".takeIf { i == 0 },
                            "used up today".takeIf { GeminiModels.isOut(context, id) },
                        )
                        Text(if (notes.isEmpty()) id else "$id  (${notes.joinToString()})", style = Moddeck.type.body)
                    },
                    onClick = {
                        model = id
                        SummarySettings.setGeminiModel(context, id)
                        menu = false
                    },
                )
            }
        }
    }
    Hint(
        if (models.isEmpty()) "Check the key to see the models it can use."
        else "If this model is used up for the day or busy, Moddeck moves on by itself: Flash models " +
            "newest first, then Flash-Lite, then Gemma, which has the most free requests. The card " +
            "says which model wrote each summary.",
    )
    var reasoning by remember { mutableStateOf(SummarySettings.geminiReasoning(context)) }
    FieldLabel("Reasoning", Modifier.padding(top = 8.dp))
    SummarySettings.Reasoning.entries.forEach { r ->
        RadioRow(title = r.title, subtitle = r.subtitle, selected = reasoning == r, onClick = {
            reasoning = r
            SummarySettings.setGeminiReasoning(context, r)
        })
    }
    Hint(
        "With Gemini, the messages Moddeck reads are sent to Google. On the free tier Google may " +
            "use them to improve its models; a paid key's data isn't used that way.",
    )
}

@Composable
private fun MasterPromptSection() {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(SummarySettings.masterPrompt(context)) }
    var text by remember { mutableStateOf(saved) }
    FieldLabel("Master prompt")
    Hint("Sent after the messages of every chat. The model reads the messages, then any instructions for that chat, then this.")
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 160.dp),
        textStyle = Moddeck.type.mono,
        shape = FieldShape,
        colors = fieldColors(),
    )
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
        if (text.trim() != SummarySettings.DEFAULT_MASTER_PROMPT) {
            ModButton("Reset to default", kind = ButtonKind.Text, onClick = {
                SummarySettings.setMasterPrompt(context, null)
                text = SummarySettings.DEFAULT_MASTER_PROMPT
                saved = text
            })
        }
        ModButton(
            "Save",
            kind = ButtonKind.Text,
            enabled = text.trim() != saved.trim() && text.isNotBlank(),
            onClick = {
                SummarySettings.setMasterPrompt(context, text)
                saved = SummarySettings.masterPrompt(context)
            },
        )
    }
}

@Composable
private fun ChatInstructionsSection() {
    val context = LocalContext.current
    var all by remember { mutableStateOf(SummarySettings.allChatInstructions(context)) }
    if (all.isEmpty()) {
        Hint("None yet. Add some for a chat from the summary panel's Instructions button.", Modifier.padding(16.dp))
        return
    }
    all.entries.forEachIndexed { i, (chat, instructions) ->
        if (i > 0) GroupDivider()
        ListRow(title = chat, subtitle = instructions, trailing = {
            ModButton("Remove", kind = ButtonKind.Text, onClick = {
                SummarySettings.setChatInstructions(context, chat, null)
                all = SummarySettings.allChatInstructions(context)
            })
        })
    }
}

/** Copies a model file the user picked into [ChatSummarizer.modelDir]. */
object ModelImport {
    /**
     * Copies [uri] in the background. [onProgress] gets 0..1; [onDone] gets null on success
     * or an error message. Both are called on the main thread. Older models are deleted once
     * the new one is in place, since each takes gigabytes.
     */
    fun copy(context: Context, uri: Uri, onProgress: (Float) -> Unit, onDone: (String?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        val (name, size) = nameAndSize(context, uri)
        if (name == null || !name.endsWith(".litertlm")) {
            onDone("That isn't a .litertlm model file${name?.let { " ($it)" } ?: ""}")
            return
        }
        thread(name = "model-import") {
            val dir = ChatSummarizer.modelDir(context).apply { mkdirs() }
            val target = File(dir, name)
            val part = File(dir, "$name.part")
            val error = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(1 shl 20)
                        var copied = 0L
                        var lastShown = -1
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            copied += n
                            if (size > 0) {
                                val percent = (copied * 100 / size).toInt()
                                if (percent != lastShown) {
                                    lastShown = percent
                                    main.post { onProgress(copied.toFloat() / size) }
                                }
                            }
                        }
                    }
                }
                if (size > 0 && part.length() != size) error("Copied ${part.length()} of $size bytes")
                target.delete()
                if (!part.renameTo(target)) error("Couldn't move the copied file into place")
                dir.listFiles { f -> f != target && (f.name.endsWith(".litertlm") || f.name.endsWith(".task") || f.name.endsWith(".part")) }
                    ?.forEach { it.delete() }
            }.exceptionOrNull()
            if (error != null) part.delete()
            main.post { onDone(error?.let { "Couldn't copy the model: ${it.message}" }) }
        }
    }

    private fun nameAndSize(context: Context, uri: Uri): Pair<String?, Long> =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (!c.moveToFirst()) null else
                    c.getString(0) to (if (c.isNull(1)) -1L else c.getLong(1))
            } ?: (null to -1L)
}
