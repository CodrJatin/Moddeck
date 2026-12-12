package dev.toolkit.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.toolkit.FeatureRegistry
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState

/**
 * The Tools tab: what still needs setting up, then every tool by category, each with its
 * status and an on/off switch. Tapping a tool opens its page.
 */
@Composable
fun ToolsScreen(refresh: Int, padding: PaddingValues, onChanged: () -> Unit, onOpen: (Feature) -> Unit) {
    val context = LocalContext.current
    val features = FeatureRegistry.all
    // Tools that are on but can't work yet, with what they're missing.
    val needsSetup = remember(refresh) {
        features.filter { FeatureState.isEnabled(context, it) && it.missingRequirements(context).isNotEmpty() }
    }
    val onCount = remember(refresh) { features.count { FeatureState.isEnabled(context, it) } }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item {
            ScreenTitle("Toolkit", "$onCount of ${features.size} tools on")
        }
        if (needsSetup.isNotEmpty()) {
            item { SectionLabel("Needs setup") }
            item {
                Group(container = MaterialTheme.colorScheme.errorContainer) {
                    needsSetup.forEachIndexed { i, feature ->
                        if (i > 0) GroupDivider()
                        ListRow(
                            title = feature.title,
                            subtitle = feature.missingRequirements(context).joinToString { it.title },
                            onClick = { onOpen(feature) },
                            leading = {
                                Icon(
                                    painterResource(R.drawable.ic_warning),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(22.dp),
                                )
                            },
                            trailing = { Chevron() },
                        )
                    }
                }
            }
        }
        Feature.Category.entries.forEach { category ->
            val inCategory = features.filter { it.category == category }
            if (inCategory.isEmpty()) return@forEach
            item(key = "label:${category.name}") { SectionLabel(category.title) }
            item(key = "group:${category.name}") {
                Group {
                    inCategory.forEachIndexed { i, feature ->
                        if (i > 0) GroupDivider(inset = 70.dp)
                        ToolRow(feature, refresh, onChanged, onOpen)
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(top = 20.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(8.dp))
                Text(
                    "Nothing leaves this phone unless you choose Gemini for summaries.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ToolRow(feature: Feature, refresh: Int, onChanged: () -> Unit, onOpen: (Feature) -> Unit) {
    val context = LocalContext.current
    val supported = feature.isSupported()
    val enabled = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val status = remember(refresh, enabled) { if (enabled) feature.status(context) else null }

    ListRow(
        title = feature.title,
        onClick = { onOpen(feature) },
        leading = { IconTile(feature.icon, active = enabled && missing.isEmpty()) },
        below = {
            val (text, tone) = when {
                !supported -> "Needs Android ${androidVersionName(feature.minSdk)} or newer" to Tone.Attention
                !enabled -> "Off" to Tone.Neutral
                missing.isNotEmpty() -> "Needs setup" to Tone.Attention
                else -> (status ?: "On") to Tone.Good
            }
            StatusText(text, tone, Modifier.padding(top = 2.dp))
        },
        trailing = {
            Switch(
                checked = enabled,
                enabled = supported,
                onCheckedChange = {
                    FeatureState.setEnabled(context, feature, it)
                    onChanged()
                },
            )
        },
    )
}

fun androidVersionName(sdk: Int): String = when (sdk) {
    30 -> "11"
    31, 32 -> "12"
    33 -> "13"
    34 -> "14"
    35 -> "15"
    36 -> "16"
    else -> "API $sdk"
}
