package dev.moddeck.features.whatsapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.ColorUtils

/**
 * A small dialog over WhatsApp, opened from the card: either one chat's extra instructions
 * for the model ("Ravi is the class rep", "only tell me about deadlines"), or a question to
 * ask about the messages read. The card comes back when it closes.
 */
class ChatInputActivity : ComponentActivity() {
    sealed interface Result {
        data object Cancelled : Result
        data class InstructionsSaved(val changed: Boolean) : Result
        data class Question(val text: String) : Result
    }

    companion object {
        private const val EXTRA_CHAT = "chat"
        private const val EXTRA_QUESTION = "question"

        /** Called once when the dialog closes. */
        @Volatile
        var onClosed: ((Result) -> Unit)? = null

        private fun intent(context: Context, chat: String, question: Boolean) =
            Intent(context, ChatInputActivity::class.java)
                .putExtra(EXTRA_CHAT, chat)
                .putExtra(EXTRA_QUESTION, question)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_HISTORY)

        fun instructions(context: Context, chat: String) = intent(context, chat, question = false)
        fun question(context: Context, chat: String) = intent(context, chat, question = true)
    }

    private var result: Result = Result.Cancelled

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val chat = intent.getStringExtra(EXTRA_CHAT) ?: return finish()
        val asking = intent.getBooleanExtra(EXTRA_QUESTION, false)
        val saved = if (asking) "" else SummarySettings.chatInstructions(this, chat).orEmpty()
        // Coloured like WhatsApp's chat theme, as the overlay is.
        val p = ChatTheme.saved(this)
        val light = ColorUtils.calculateLuminance(p.card) > 0.45
        val colors = (if (light) lightColorScheme() else darkColorScheme()).copy(
            primary = Color(p.accent), onPrimary = Color(p.onAccent),
            surface = Color(p.card), onSurface = Color(p.text), onSurfaceVariant = Color(p.muted),
            surfaceVariant = Color(p.surface), outline = Color(p.edge), secondaryContainer = Color(p.chip),
        )
        setContent {
            MaterialTheme(colorScheme = colors) {
                var text by remember { mutableStateOf(saved) }
                val focus = remember { FocusRequester() }
                LaunchedEffect(Unit) { focus.requestFocus() }
                Surface(shape = MaterialTheme.shapes.extraLarge, color = Color(p.card), contentColor = Color(p.text)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(if (asking) "Ask about $chat" else "Instructions for $chat", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (asking) "Answered from the messages just read."
                            else "Sent with every summary and question for this chat, before the master prompt.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        OutlinedTextField(
                            value = text,
                            onValueChange = { text = it },
                            modifier = Modifier.fillMaxWidth().heightIn(min = if (asking) 0.dp else 140.dp).focusRequester(focus),
                            placeholder = {
                                Text(if (asking) "e.g. When is the practical exam?" else "e.g. Only tell me about deadlines and anything the teachers said.")
                            },
                            singleLine = asking,
                            keyboardOptions = if (asking) KeyboardOptions(imeAction = ImeAction.Send) else KeyboardOptions.Default,
                            keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank()) ask(text) }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = Color(p.surface), unfocusedContainerColor = Color(p.surface),
                                focusedBorderColor = Color(p.accent), unfocusedBorderColor = Color(p.edge),
                                cursorColor = Color(p.accent), focusedTextColor = Color(p.text), unfocusedTextColor = Color(p.text),
                                focusedPlaceholderColor = Color(p.muted), unfocusedPlaceholderColor = Color(p.muted),
                            ),
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End)) {
                            val quiet = ButtonDefaults.textButtonColors(contentColor = Color(p.text))
                            if (!asking && saved.isNotEmpty()) TextButton(onClick = { save(chat, null) }, colors = quiet) { Text("Remove") }
                            TextButton(onClick = { finish() }, colors = quiet) { Text("Cancel") }
                            Button(
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(p.accent), contentColor = Color(p.onAccent),
                                    disabledContainerColor = Color(p.chip), disabledContentColor = Color(p.muted),
                                ),
                                enabled = text.isNotBlank() || !asking,
                                onClick = { if (asking) ask(text) else save(chat, text) },
                            ) { Text(if (asking) "Ask" else "Save") }
                        }
                    }
                }
            }
        }
    }

    private fun ask(text: String) {
        result = Result.Question(text.trim())
        finish()
    }

    private fun save(chat: String, text: String?) {
        val changed = SummarySettings.chatInstructions(this, chat).orEmpty() != text?.trim().orEmpty()
        SummarySettings.setChatInstructions(this, chat, text)
        result = Result.InstructionsSaved(changed)
        finish()
    }

    override fun onDestroy() {
        if (isFinishing) onClosed?.invoke(result)
        super.onDestroy()
    }
}
