package dev.moddeck.features.whatsapp

import android.content.ComponentName
import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.ui.theme.ToolHue
import android.content.Context
import androidx.compose.runtime.Composable
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.requirements.AccessibilityServiceRequirement

object WhatsAppFeature : Feature() {
    const val PACKAGE = "com.whatsapp"

    override val id = "whatsapp_unread"
    override val title = "WhatsApp summaries"
    override val description =
        "In a WhatsApp chat, scroll to where you want to start and tap Summarize: everything " +
            "from there to the newest message is summed up, by a model on the phone or by Gemini."
    override val category = Category.Helpers
    override val icon = R.drawable.ic_feature_whatsapp
    override val hue = ToolHue.Coral
    override val requirements = listOf(
        AccessibilityServiceRequirement(
            service = WhatsAppReaderService::class.java,
            title = "Turn on the WhatsApp reader",
            explanation = "The reader is an accessibility service. It only receives events " +
                "from WhatsApp, reads a chat only when you tap Summarize, and keeps nothing.",
        ),
        SummaryEngineRequirement,
    )
    override val components = listOf<Class<*>>(WhatsAppReaderService::class.java)

    override val hasSettings = true
    override val settingsInOwnCards = true

    @Composable
    override fun SettingsContent(onChanged: () -> Unit) = WhatsAppSettings(onChanged)

    override fun status(context: Context): String {
        val model = if (SummarySettings.engine(context) == SummarySettings.Engine.Gemini) {
            SummarySettings.geminiModel(context)?.let { "Gemini · $it" }
                ?: if (SummarySettings.geminiKey(context) == null) "Gemini · no key yet" else "Gemini"
        } else {
            ChatSummarizer.modelFile(context)?.let { if (it.name == ModelDownload.FILE) ModelDownload.NAME else it.name } ?: "no model yet"
        }
        return when {
            WhatsAppReaderService.running -> "Running · $model"
            ComponentName(context, WhatsAppReaderService::class.java) in AccessibilityPause.paused(context) -> "Paused"
            else -> "Not running"
        }
    }
}
