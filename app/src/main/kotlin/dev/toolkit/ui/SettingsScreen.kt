package dev.toolkit.ui

import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.toolkit.BuildConfig
import dev.toolkit.FeatureRegistry
import dev.toolkit.features.whatsapp.ChatSummarizer
import dev.toolkit.features.whatsapp.ModelDownload
import dev.toolkit.features.whatsapp.WhatsAppFeature
import dev.toolkit.ui.theme.AppSettings
import dev.toolkit.ui.theme.Moddeck

/** The Settings tab: how the app looks and moves, storage, what goes online, permissions, about. */
@Composable
fun SettingsScreen(refresh: Int, padding: PaddingValues, onChanged: () -> Unit, nav: Nav) {
    val context = LocalContext.current
    val c = Moddeck.colors

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item { Column(Modifier.riseIn("settings", 0)) { TabHeader("Settings") } }

        item {
            Group(Modifier.padding(top = 16.dp).riseIn("settings", 0)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo(size = 44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("moddeck", style = Moddeck.type.title.copy(fontSize = Moddeck.type.heading.fontSize * 1.3f), color = c.text)
                        Text(
                            "Version ${BuildConfig.VERSION_NAME} · ${if (BuildConfig.DEBUG) "debug" else "release"}",
                            style = Moddeck.type.mono, color = c.textMuted,
                        )
                    }
                }
            }
        }

        item { SectionLabel("Appearance", Modifier.riseIn("settings", 1)) }
        item {
            Group(Modifier.riseIn("settings", 1)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FieldLabel("Theme")
                    Segmented(
                        AppSettings.ThemeMode.entries, AppSettings.theme(context), { it.label },
                        onSelect = { AppSettings.setTheme(context, it) },
                    )
                    FieldLabel("Motion", Modifier.padding(top = 8.dp))
                    val motion = AppSettings.motion(context)
                    Segmented(
                        AppSettings.Motion.entries, motion, { it.label },
                        onSelect = { AppSettings.setMotion(context, it) },
                    )
                    Hint(
                        when (motion) {
                            AppSettings.Motion.Full -> "Springs and fades, as designed."
                            AppSettings.Motion.Calm -> "Short fades only."
                            AppSettings.Motion.Off -> "Nothing moves. Android's “Remove animations” does this too."
                        },
                    )
                    SwitchRow(
                        title = "Haptics",
                        subtitle = "A light tick on every switch",
                        checked = AppSettings.haptics(context),
                        onCheckedChange = { AppSettings.setHaptics(context, it) },
                    )
                }
            }
        }

        item { SectionLabel("Storage", Modifier.riseIn("settings", 2)) }
        item { Group(Modifier.riseIn("settings", 2)) { Storage(refresh, onChanged, nav) } }

        item { SectionLabel("What goes online", Modifier.riseIn("settings", 3)) }
        item {
            Group(Modifier.riseIn("settings", 3)) {
                ListRow("Model download", subtitle = "Only when you tap Download · from ${ModelDownload.SOURCE}")
                GroupDivider()
                ListRow("Gemini summaries", subtitle = "Only if you choose Gemini · the chat being summed up goes to Google")
                GroupDivider()
                ListRow("Everything else", subtitle = "Stays on this phone. Nothing is tracked or reported.")
            }
        }

        item { SectionLabel("Permissions", Modifier.riseIn("settings", 4)) }
        item {
            Group(Modifier.riseIn("settings", 4)) {
                FeatureRegistry.all.forEachIndexed { i, feature ->
                    if (i > 0) GroupDivider(inset = 72.dp)
                    ListRow(
                        title = feature.title,
                        subtitle = feature.requirements.joinToString(" · ") { it.title }.ifEmpty { "No special permissions" },
                        leading = { IconTile(feature.icon) },
                        onClick = { if (feature.listedInTools) nav.openTool(feature.id) else nav.openTab(Tab.Quick) },
                        trailing = { Chevron() },
                    )
                }
            }
        }
        item {
            Hint(
                "Each permission belongs to one tool, and a tool that's off is removed from the system.",
                Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp),
            )
        }
    }
}

/** What Moddeck keeps on the phone: the model, with a way to delete it. */
@Composable
private fun Storage(refresh: Int, onChanged: () -> Unit, nav: Nav) {
    val context = LocalContext.current
    val c = Moddeck.colors
    var version by remember { mutableIntStateOf(0) }
    val state = remember(refresh, version) { ModelDownload.state(context) }
    val free = remember(refresh, version) { ChatSummarizer.modelDir(context).apply { mkdirs() }.usableSpace }
    var confirming by remember { mutableStateOf(false) }

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val size = (state as? ModelDownload.State.Ready)?.file?.length() ?: 0L
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Models", Modifier.weight(1f), style = Moddeck.type.body, color = c.text)
            Text(Formatter.formatShortFileSize(context, size), style = Moddeck.type.mono, color = c.text)
        }
        ProgressBar(if (size + free > 0) size.toFloat() / (size + free) else 0f)
        Text("${Formatter.formatShortFileSize(context, free)} free on this phone", style = Moddeck.type.mono, color = c.textMuted)
        Spacer(Modifier.height(2.dp))
        AnimatedContent(state to confirming, transitionSpec = crossFade(200, 120), label = "storage") { (s, confirm) ->
            when (s) {
                is ModelDownload.State.Ready -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (s.file.name == ModelDownload.FILE) ModelDownload.NAME else s.file.name, style = Moddeck.type.body, color = c.text)
                            Text(Formatter.formatShortFileSize(context, s.file.length()) + " · for WhatsApp summaries", style = Moddeck.type.caption, color = c.textMuted)
                        }
                        if (!confirm) ModButton("Delete", onClick = { confirming = true }, kind = ButtonKind.Destructive)
                    }
                    if (confirm) {
                        Hint("Delete the model? On-device summaries stop working until you download it again.")
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ModButton("Keep", onClick = { confirming = false }, kind = ButtonKind.Secondary)
                            ModButton("Delete", kind = ButtonKind.Destructive, onClick = {
                                ChatSummarizer.modelDir(context).listFiles()?.forEach { it.delete() }
                                confirming = false
                                version++
                                onChanged()
                            })
                        }
                    }
                }
                is ModelDownload.State.Running -> Hint("Downloading ${ModelDownload.NAME}: ${(s.done * 100 / s.total.coerceAtLeast(1))}% so far.")
                else -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("No models downloaded", Modifier.weight(1f), style = Moddeck.type.body, color = c.textMuted)
                    ModButton("Get Gemma", onClick = { nav.openTool(WhatsAppFeature.id) }, kind = ButtonKind.Text)
                }
            }
        }
    }
}
