package dev.moddeck.features.whatsapp

import android.content.Context
import androidx.core.content.edit

/**
 * How summaries are made: which engine writes them (the model on the phone, or Gemini over
 * the internet), the master prompt for every chat, which you can edit, and optional extra
 * instructions for single chats, keyed by the chat's name as WhatsApp shows it.
 */
object SummarySettings {
    private const val KEY_MASTER = "master_prompt"
    private const val CHAT_PREFIX = "chat:"
    private const val KEY_ENGINE = "engine"
    private const val KEY_GEMINI_KEY = "gemini_key"
    private const val KEY_GEMINI_MODEL = "gemini_model"
    private const val KEY_GEMINI_REASONING = "gemini_reasoning"

    /**
     * How much Gemini thinks before it writes. [Full] leaves it to the model; [Light] and
     * [Off] answer sooner, at some cost on long or tangled chats.
     */
    enum class Reasoning(val title: String, val subtitle: String) {
        Full("Full", "The model thinks as long as it likes. Slowest, most careful."),
        Light("Light", "A short think first. Faster."),
        Off("Off", "Writes straight away. Fastest."),
    }

    fun geminiReasoning(context: Context): Reasoning =
        prefs(context).getString(KEY_GEMINI_REASONING, null)?.let { v -> Reasoning.entries.firstOrNull { it.name == v } } ?: Reasoning.Light

    fun setGeminiReasoning(context: Context, reasoning: Reasoning) = prefs(context).edit { putString(KEY_GEMINI_REASONING, reasoning.name) }

    /** What writes the summaries. Gemini until the user picks on-device. */
    enum class Engine { OnDevice, Gemini }

    fun engine(context: Context): Engine =
        if (prefs(context).getString(KEY_ENGINE, null) == "local") Engine.OnDevice else Engine.Gemini

    fun setEngine(context: Context, engine: Engine) = prefs(context).edit {
        putString(KEY_ENGINE, if (engine == Engine.Gemini) "gemini" else "local")
    }

    /** The Gemini API key, kept in the app's private storage (excluded from backups). */
    fun geminiKey(context: Context): String? = prefs(context).getString(KEY_GEMINI_KEY, null)?.takeIf { it.isNotBlank() }

    fun setGeminiKey(context: Context, key: String?) = prefs(context).edit {
        if (key.isNullOrBlank()) remove(KEY_GEMINI_KEY) else putString(KEY_GEMINI_KEY, key.trim())
    }

    /** The Gemini model to use, e.g. "gemini-2.5-pro"; null until one is picked. */
    fun geminiModel(context: Context): String? = prefs(context).getString(KEY_GEMINI_MODEL, null)

    fun setGeminiModel(context: Context, model: String?) = prefs(context).edit {
        if (model.isNullOrBlank()) remove(KEY_GEMINI_MODEL) else putString(KEY_GEMINI_MODEL, model)
    }

    val DEFAULT_MASTER_PROMPT = """
Summarise the chat above for me.
Start with one sentence on what the conversation is mainly about.
Then use bullet points to cover every topic in the order it came up: what was said and who said it, decisions made, plans, and any dates, times, places, links or numbers shared. Use people's names.
Give each topic one bullet that brings together everything said about it, instead of one bullet per message, and leave out greetings, reactions and small talk.
End with a line starting "For you:" listing anything someone asked me or that needs my reply, or "For you: nothing".
Write in English, even when the messages are in Hindi or Hinglish. Be specific: name the actual thing discussed instead of writing "they discussed plans". Don't quote messages word for word, and only use what is in the chat. Write plain text, without bold or headings.
""".trim()

    private fun prefs(context: Context) = WhatsAppFeature.prefs(context)

    fun masterPrompt(context: Context): String =
        prefs(context).getString(KEY_MASTER, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_MASTER_PROMPT

    fun isMasterPromptEdited(context: Context) = prefs(context).contains(KEY_MASTER)

    /** Saves [text] as the master prompt; blank or null goes back to the default. */
    fun setMasterPrompt(context: Context, text: String?) = prefs(context).edit {
        if (text.isNullOrBlank() || text.trim() == DEFAULT_MASTER_PROMPT) remove(KEY_MASTER) else putString(KEY_MASTER, text.trim())
    }

    fun chatInstructions(context: Context, chat: String): String? =
        prefs(context).getString(CHAT_PREFIX + chat, null)?.takeIf { it.isNotBlank() }

    /** Saves instructions for [chat]; blank or null removes them. */
    fun setChatInstructions(context: Context, chat: String, text: String?) = prefs(context).edit {
        if (text.isNullOrBlank()) remove(CHAT_PREFIX + chat) else putString(CHAT_PREFIX + chat, text.trim())
    }

    /** Every chat with instructions, by name. */
    fun allChatInstructions(context: Context): Map<String, String> =
        prefs(context).all.filterKeys { it.startsWith(CHAT_PREFIX) }
            .mapNotNull { (k, v) -> (v as? String)?.let { k.removePrefix(CHAT_PREFIX) to it } }
            .toMap(sortedMapOf(String.CASE_INSENSITIVE_ORDER))
}
