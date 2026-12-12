package dev.toolkit.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState

/**
 * One tool's page: what it does and its on/off switch, the setup it still needs, its own
 * settings, and a way to the related system screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeatureScreen(feature: Feature, refresh: Int, onChanged: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val supported = feature.isSupported()
    val enabled = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val status = remember(refresh, enabled) { if (enabled) feature.status(context) else null }
    val settingsIntent = remember(refresh) { feature.systemSettingsIntent(context) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(feature.title, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(painterResource(R.drawable.ic_back), contentDescription = "Back") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                // Make room for the keyboard ourselves, so the window doesn't pan while typing.
                .consumeWindowInsets(inner)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(inner)
                .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        ) {
            // What it is, and the switch.
            Group {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconTile(feature.icon, active = enabled && missing.isEmpty(), size = 48.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (enabled) "On" else "Off", style = MaterialTheme.typography.titleMedium)
                            val (text, tone) = when {
                                !supported -> "Needs Android ${androidVersionName(feature.minSdk)} or newer" to Tone.Attention
                                !enabled -> "Turn it on to use it" to Tone.Neutral
                                missing.isNotEmpty() -> "Finish the setup below" to Tone.Attention
                                else -> (status ?: "Ready") to Tone.Good
                            }
                            StatusText(text, tone, Modifier.padding(top = 2.dp))
                        }
                        Switch(
                            checked = enabled,
                            enabled = supported,
                            onCheckedChange = {
                                FeatureState.setEnabled(context, feature, it)
                                onChanged()
                            },
                        )
                    }
                    Text(feature.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (enabled && missing.isNotEmpty()) {
                SectionLabel("Setup", trailing = {
                    TextButton(onClick = onChanged) { Text("Check again") }
                })
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    missing.forEachIndexed { i, requirement ->
                        Group {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    StepNumber(i + 1)
                                    Spacer(Modifier.width(12.dp))
                                    Text(requirement.title, style = MaterialTheme.typography.titleMedium)
                                }
                                requirement.SetupContent(onChanged = onChanged)
                            }
                        }
                    }
                }
            }

            if (enabled && feature.hasSettings) {
                SectionLabel("Settings")
                Group {
                    Column(Modifier.padding(16.dp)) { feature.SettingsContent() }
                }
            }

            if (enabled && settingsIntent != null) {
                SectionLabel("System")
                Group {
                    ListRow(
                        title = "Open system settings",
                        subtitle = "The Android screen this tool works with",
                        onClick = {
                            runCatching { context.startActivity(settingsIntent) }.onFailure {
                                Toast.makeText(context, "Couldn't open system settings", Toast.LENGTH_SHORT).show()
                            }
                        },
                        trailing = {
                            Icon(
                                painterResource(R.drawable.ic_open_external),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StepNumber(n: Int) {
    Box(
        Modifier.size(24.dp).background(MaterialTheme.colorScheme.errorContainer, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(n.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onErrorContainer)
    }
}
