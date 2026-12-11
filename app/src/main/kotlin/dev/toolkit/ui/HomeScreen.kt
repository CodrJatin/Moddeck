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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.toolkit.BuildConfig
import dev.toolkit.FeatureRegistry
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState
import dev.toolkit.core.Requirement
import dev.toolkit.features.edgepanel.EdgePanelFeature
import dev.toolkit.features.edgepanel.EdgePanelService

/**
 * The home screen, in sections: Setup (permissions still needed), Features (turn each on
 * or off), Quick Settings tiles, and the Edge panel.
 */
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
    val enabled = remember(refresh) { features.filter { FeatureState.isEnabled(context, it) } }
    val pending = remember(refresh) { enabled.flatMap { it.missingRequirements(context) }.distinct() }
    val tiles = remember(refresh) {
        enabled.flatMap { feature -> feature.tiles.map { feature to it } }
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
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { Header() }

            setupSection(pending, onRecheck = { refresh++ })

            item { SectionLabel("Features", "Turn tools on or off. Off ones disappear from the system.") }
            item {
                Group {
                    features.forEachIndexed { i, feature ->
                        if (i > 0) RowDivider()
                        FeatureRow(feature, refresh, onChanged = { refresh++ })
                    }
                }
            }

            item { SectionLabel("Quick Settings tiles", "Switches for the pull-down shade.") }
            item { Group { TilesContent(tiles) } }

            item { SectionLabel("Edge panel", "Switches that slide out from the screen edge.") }
            item { Group { EdgePanelContent(refresh) } }

            item { Footer() }
        }
    }
}

// ---- Layout pieces ----

@Composable
private fun Header() {
    Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)) {
        Text("Toolkit", style = MaterialTheme.typography.displaySmall)
        Text(
            "Small tools for this phone, in one app you control.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionLabel(title: String, subtitle: String? = null, badge: Int? = null) {
    Column(Modifier.padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            if (badge != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier
                        .background(MaterialTheme.colorScheme.error, CircleShape)
                        .padding(horizontal = 8.dp, vertical = 1.dp),
                ) {
                    Text(
                        badge.toString(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onError,
                    )
                }
            }
        }
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A rounded card holding a list of rows. */
@Composable
private fun Group(
    container: Color = MaterialTheme.colorScheme.surfaceContainer,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = container),
    ) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
private fun RowDivider() =
    HorizontalDivider(
        Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )

@Composable
private fun RoundIcon(@DrawableRes icon: Int, active: Boolean, size: Int = 44) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(size.dp)
            .background(if (active) colors.primaryContainer else colors.surfaceContainerHighest, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size((size * 0.5).dp),
            tint = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
        )
    }
}

// ---- Setup ----

private fun LazyListScope.setupSection(pending: List<Requirement>, onRecheck: () -> Unit) {
    if (pending.isEmpty()) {
        item {
            Group {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIcon(R.drawable.ic_check, active = true, size = 36)
                    Spacer(Modifier.width(14.dp))
                    Text("Everything's set up", style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        return
    }
    item { SectionLabel("Setup needed", "Permissions the features you turned on still need.", badge = pending.size) }
    pending.forEach { requirement ->
        item(key = "requirement:${requirement.id}") { RequirementCard(requirement, onRecheck) }
    }
}

@Composable
private fun RequirementCard(requirement: Requirement, onRecheck: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Group(container = colors.errorContainer.copy(alpha = 0.45f)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_warning),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = colors.error,
                )
                Spacer(Modifier.width(10.dp))
                Text(requirement.title, style = MaterialTheme.typography.titleMedium)
            }
            requirement.SetupContent(onChanged = onRecheck)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onRecheck) { Text("Check again") }
            }
        }
    }
}

// ---- Features ----

@Composable
private fun FeatureRow(feature: Feature, refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val supported = feature.isSupported()
    val enabled = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val status = remember(refresh, enabled) { if (enabled) feature.status(context) else null }
    val colors = MaterialTheme.colorScheme

    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(feature.icon, active = enabled && missing.isEmpty())
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(feature.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    feature.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                )
                val line = when {
                    !supported -> "Needs Android ${androidVersionName(feature.minSdk)} or newer" to colors.error
                    !enabled -> null
                    missing.isNotEmpty() -> "Needs setup, see above" to colors.error
                    status != null -> status to colors.primary
                    else -> null
                }
                if (line != null) {
                    Text(
                        line.first,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        color = line.second,
                    )
                }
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

        if (enabled) {
            if (feature.hasSettings) {
                Column(Modifier.padding(start = 60.dp)) { feature.SettingsContent() }
            }
            val settingsIntent = feature.systemSettingsIntent(context)
            if (settingsIntent != null) {
                TextButton(
                    onClick = {
                        runCatching { context.startActivity(settingsIntent) }.onFailure {
                            Toast.makeText(context, "Couldn't open system settings", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier.padding(start = 48.dp),
                ) { Text("Open system settings") }
            }
        }
    }
}

// ---- Tiles ----

@Composable
private fun TilesContent(tiles: List<Pair<Feature, Class<out TileService>>>) {
    val context = LocalContext.current
    if (tiles.isEmpty()) {
        Text(
            "No tiles yet. Turn on a feature that has one, like Developer options.",
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val canRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    tiles.forEachIndexed { i, (feature, tile) ->
        if (i > 0) RowDivider()
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RoundIcon(feature.icon, active = true, size = 40)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(tileLabel(context, tile).toString(), style = MaterialTheme.typography.bodyLarge)
                Text(
                    "Long-press it to open its settings",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (canRequest) {
                Spacer(Modifier.width(12.dp))
                FilledTonalButton(onClick = { requestAddTile(context, tile, feature.icon) }) { Text("Add") }
            }
        }
    }
    if (!canRequest) {
        Text(
            "Add them from the Quick Settings edit screen (the pencil in the pull-down shade).",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// ---- Edge panel ----

@Composable
private fun EdgePanelContent(refresh: Int) {
    val context = LocalContext.current
    val enabled = remember(refresh) { FeatureState.isEnabled(context, EdgePanelFeature) }
    val ready = remember(refresh) { EdgePanelFeature.missingRequirements(context).isEmpty() }
    val running = remember(refresh) { EdgePanelService.running }
    val colors = MaterialTheme.colorScheme

    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        val (text, color) = when {
            !enabled -> "Off. Turn on Edge panel under Features to use it." to colors.onSurfaceVariant
            !ready -> "Finish its setup at the top first." to colors.error
            running -> "Running. Tap the handle on the screen edge." to colors.primary
            else -> "Starting…" to colors.onSurfaceVariant
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
        if (enabled) {
            Spacer(Modifier.size(8.dp))
            EdgePanelFeature.PanelSettings()
        }
    }
}

@Composable
private fun Footer() {
    Text(
        "Toolkit has no internet permission. Nothing leaves this phone.\nVersion ${BuildConfig.VERSION_NAME}",
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp, start = 4.dp, end = 4.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

// ---- Helpers ----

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
