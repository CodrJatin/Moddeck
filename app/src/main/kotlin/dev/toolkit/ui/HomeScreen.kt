package dev.toolkit.ui

import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.TileService
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.toolkit.BuildConfig
import dev.toolkit.FeatureRegistry
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState
import dev.toolkit.core.Requirement

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    // Bumped whenever state may have changed outside Compose (resume, toggles, setup).
    var refresh by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        refresh++
        onPauseOrDispose { }
    }

    val features = FeatureRegistry.all
    val pending = remember(refresh) {
        features
            .filter { FeatureState.isEnabled(context, it) }
            .flatMap { it.missingRequirements(context) }
            .distinct()
    }

    Scaffold { inner ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = inner.calculateTopPadding() + 24.dp,
                bottom = inner.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header() }
            if (pending.isNotEmpty()) {
                item { SectionLabel("Setup needed") }
                items(pending, key = { "requirement:${it.id}" }) { requirement ->
                    RequirementCard(requirement, onRecheck = { refresh++ })
                }
            }
            item { SectionLabel("Tools") }
            items(features, key = { "feature:${it.id}" }) { feature ->
                FeatureCard(feature, refresh, onChanged = { refresh++ })
            }
            item { Footer() }
        }
    }
}

@Composable
private fun Header() {
    Column(Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
        Text("Toolkit", style = MaterialTheme.typography.displaySmall)
        Text(
            "Small tools for this phone, in one app you control.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun RequirementCard(requirement: Requirement, onRecheck: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(requirement.title, style = MaterialTheme.typography.titleMedium)
            requirement.SetupContent(onChanged = onRecheck)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onRecheck) { Text("Check again") }
            }
        }
    }
}

@Composable
private fun FeatureCard(feature: Feature, refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val supported = feature.isSupported()
    val enabled = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val status = remember(refresh, enabled) { if (enabled) feature.status(context) else null }

    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FeatureIcon(feature.icon, active = enabled)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(feature.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        feature.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Switch(
                    checked = enabled,
                    enabled = supported,
                    onCheckedChange = {
                        FeatureState.setEnabled(context, feature, it)
                        onChanged()
                    },
                )
            }

            if (!supported) {
                Text(
                    "Needs Android ${androidVersionName(feature.minSdk)} or newer.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (enabled) {
                if (missing.isNotEmpty()) {
                    Text(
                        "Waiting for setup above.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                if (feature.hasSettings) {
                    HorizontalDivider()
                    feature.SettingsContent()
                }

                val settingsIntent = feature.systemSettingsIntent(context)
                val canAddTiles = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    feature.tiles.isNotEmpty()
                if (canAddTiles || settingsIntent != null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            feature.tiles.forEach { tile ->
                                FilledTonalButton(onClick = { requestAddTile(context, tile, feature.icon) }) {
                                    Text(if (feature.tiles.size > 1) "Add ${tileLabel(context, tile)}" else "Add tile")
                                }
                            }
                        }
                        if (settingsIntent != null) {
                            TextButton(onClick = {
                                runCatching { context.startActivity(settingsIntent) }.onFailure {
                                    Toast.makeText(context, "Couldn't open system settings", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Open system settings") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureIcon(@DrawableRes icon: Int, active: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(44.dp)
            .background(if (active) colors.primaryContainer else colors.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
        )
    }
}

@Composable
private fun Footer() {
    Text(
        "Toolkit has no internet permission. Nothing leaves this phone.\nVersion ${BuildConfig.VERSION_NAME}",
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp, start = 4.dp, end = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun tileLabel(context: Context, tile: Class<out TileService>): CharSequence {
    val pm = context.packageManager
    return runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getServiceInfo(ComponentName(context, tile), PackageManager.ComponentInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getServiceInfo(ComponentName(context, tile), 0)
        }.loadLabel(pm)
    }.getOrDefault(tile.simpleName)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun requestAddTile(context: Context, tile: Class<out TileService>, @DrawableRes icon: Int) {
    val statusBar = context.getSystemService(StatusBarManager::class.java) ?: return
    statusBar.requestAddTileService(
        ComponentName(context, tile),
        tileLabel(context, tile),
        Icon.createWithResource(context, icon),
        context.mainExecutor,
    ) { result ->
        val message = when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> "Tile added to Quick Settings"
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> "This tile is already in Quick Settings"
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
            else -> "Couldn't add it here. Add it from the Quick Settings edit screen."
        }
        message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
}

private fun androidVersionName(sdk: Int): String = when (sdk) {
    30 -> "11"
    31, 32 -> "12"
    33 -> "13"
    34 -> "14"
    35 -> "15"
    36 -> "16"
    else -> "API $sdk"
}
