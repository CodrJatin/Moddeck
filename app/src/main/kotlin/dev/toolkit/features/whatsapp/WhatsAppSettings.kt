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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.io.File
import kotlin.concurrent.thread

/** Where the recommended model is published (Apache 2.0, no sign-in needed). */
private const val MODEL_PAGE = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm"
private const val MODEL_FILE = "gemma-4-E2B-it.litertlm"

/**
 * The WhatsApp section's options: what writes the summaries (the model on the phone, with its
 * file, or Gemini, with its key and model), the master prompt and per-chat instructions.
 */
@Composable
fun WhatsAppSettings() {
    val context = LocalContext.current
    var engine by remember { mutableStateOf(SummarySettings.engine(context)) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label("Summaries are written by")
        EngineOption(
            title = "This phone",
            subtitle = "Gemma, on the phone. Private and offline, slower and simpler.",
            selected = engine == SummarySettings.Engine.OnDevice,
        ) { engine = SummarySettings.Engine.OnDevice; SummarySettings.setEngine(context, engine) }
        EngineOption(
            title = "Gemini",
            subtitle = "Google's model, over the internet. Faster and much better, but the chat is sent to Google.",
            selected = engine == SummarySettings.Engine.Gemini,
        ) { engine = SummarySettings.Engine.Gemini; SummarySettings.setEngine(context, engine) }
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        if (engine == SummarySettings.Engine.Gemini) GeminiSection() else ModelSection()
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        MasterPromptSection()
        HorizontalDivider(Modifier.padding(vertical = 4.dp))
        ChatInstructionsSection()
    }
}

@Composable
private fun Label(text: String) = Text(
    text,
    style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun Hint(text: String) = Text(
    text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
private fun EngineOption(title: String, subtitle: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Hint(subtitle)
        }
    }
}

@Composable
private fun GeminiSection() {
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

    Label("Gemini API key")
    Hint("Get a free key at aistudio.google.com/apikey. It's stored only in Toolkit's private storage.")
    OutlinedTextField(
        value = key,
        onValueChange = { key = it },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        placeholder = { Text("AIza…") },
        visualTransformation = PasswordVisualTransformation(),
        textStyle = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.Center) {
        OutlinedButton(enabled = !checking && key.isNotBlank(), onClick = { check() }) {
            Text(if (key.trim() != savedKey) "Save and check" else "Check key")
        }
        TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Get a key") }
    }
    if (checking) LinearProgressIndicator(Modifier.fillMaxWidth())
    message?.let { Hint(it) }

    Label("Model")
    Box {
        OutlinedButton(
            enabled = models.isNotEmpty(),
            onClick = { menu = true },
        ) { Text(model ?: "Best available, picked on first use") }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            models.forEachIndexed { i, id ->
                DropdownMenuItem(
                    text = {
                        val notes = listOfNotNull(
                            "best".takeIf { i == 0 },
                            "used up today".takeIf { GeminiModels.isOut(context, id) },
                        )
                        Text(if (notes.isEmpty()) id else "$id  (${notes.joinToString()})")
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
        else "If this model is used up for the day or busy, Toolkit moves on by itself: Flash models " +
            "newest first, then Flash-Lite, then Gemma, which has the most free requests. The card " +
            "says which model wrote each summary.",
    )
    var reasoning by remember { mutableStateOf(SummarySettings.geminiReasoning(context)) }
    Label("Reasoning")
    SummarySettings.Reasoning.entries.forEach { r ->
        EngineOption(title = r.title, subtitle = r.subtitle, selected = reasoning == r) {
            reasoning = r
            SummarySettings.setGeminiReasoning(context, r)
        }
    }
    Hint(
        "With Gemini, the messages Toolkit reads are sent to Google. On the free tier Google may " +
            "use them to improve its models; a paid key's data isn't used that way.",
    )
}

@Composable
private fun ModelSection() {
    val context = LocalContext.current
    fun describe() = ChatSummarizer.modelFile(context)
        ?.let { "${it.name} · ${Formatter.formatShortFileSize(context, it.length())}" } ?: "No model yet"
    var current by remember { mutableStateOf(describe()) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        message = null
        progress = 0f
        ModelImport.copy(context, uri,
            onProgress = { progress = it },
            onDone = { error ->
                progress = null
                message = error ?: "Model ready"
                current = describe()
            },
        )
    }

    Label("Model")
    Text(current, style = MaterialTheme.typography.bodyMedium)
    Hint(
        "Download $MODEL_FILE (2.6 GB) with your browser, then choose it here. Toolkit copies it " +
            "into its own folder; you can delete the download afterwards.",
    )
    progress?.let { p ->
        LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
        Hint("Copying… ${(p * 100).toInt()}%")
    }
    message?.let { Hint(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            enabled = progress == null,
            onClick = { picker.launch(arrayOf("*/*")) },
        ) { Text("Choose model file") }
        TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(MODEL_PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }) { Text("Open download page") }
    }
}

@Composable
private fun MasterPromptSection() {
    val context = LocalContext.current
    var saved by remember { mutableStateOf(SummarySettings.masterPrompt(context)) }
    var text by remember { mutableStateOf(saved) }
    Label("Master prompt")
    Hint("Sent after the messages of every chat. The model reads the messages, then any instructions for that chat, then this.")
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp),
        textStyle = MaterialTheme.typography.bodySmall,
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        if (text.trim() != SummarySettings.DEFAULT_MASTER_PROMPT) {
            TextButton(onClick = {
                SummarySettings.setMasterPrompt(context, null)
                text = SummarySettings.DEFAULT_MASTER_PROMPT
                saved = text
            }) { Text("Reset to default") }
        }
        TextButton(
            enabled = text.trim() != saved.trim() && text.isNotBlank(),
            onClick = {
                SummarySettings.setMasterPrompt(context, text)
                saved = SummarySettings.masterPrompt(context)
            },
        ) { Text("Save") }
    }
}

@Composable
private fun ChatInstructionsSection() {
    val context = LocalContext.current
    var all by remember { mutableStateOf(SummarySettings.allChatInstructions(context)) }
    Label("Chat instructions")
    if (all.isEmpty()) {
        Hint("None yet. Add some for a chat from the summary panel's Instructions button.")
        return
    }
    all.forEach { (chat, instructions) ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(chat, style = MaterialTheme.typography.bodyLarge)
                Hint(instructions)
            }
            TextButton(onClick = {
                SummarySettings.setChatInstructions(context, chat, null)
                all = SummarySettings.allChatInstructions(context)
            }) { Text("Remove") }
        }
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
