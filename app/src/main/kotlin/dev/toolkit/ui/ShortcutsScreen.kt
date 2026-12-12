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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.toolkit.FeatureRegistry
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState
import dev.toolkit.features.edgepanel.EdgePanelFeature
import dev.toolkit.features.edgepanel.EdgePanelService

/** The Shortcuts tab: Quick Settings tiles to add, and the edge panel's switches. */
@Composable
fun ShortcutsScreen(refresh: Int, padding: PaddingValues, onOpenTools: () -> Unit) {
    val context = LocalContext.current
    val tiles = remember(refresh) {
        FeatureRegistry.all.filter { FeatureState.isEnabled(context, it) }.flatMap { f -> f.tiles.map { f to it } }
    }
    val panelOn = remember(refresh) { FeatureState.isEnabled(context, EdgePanelFeature) }
    val panelReady = remember(refresh) { EdgePanelFeature.missingRequirements(context).isEmpty() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item { ScreenTitle("Shortcuts", "Reach your tools without opening the app.") }

        item { SectionLabel("Quick Settings tiles") }
        item { Group { Tiles(tiles, onOpenTools) } }

        item { SectionLabel("Edge panel") }
        item {
            Group {
                val (text, tone) = when {
                    !panelOn -> "Off · turn on Edge panel in Tools" to Tone.Neutral
                    !panelReady -> "Needs setup · see Tools" to Tone.Attention
                    EdgePanelService.running -> "Running · tap the handle on the screen edge" to Tone.Good
                    else -> "Starting…" to Tone.Neutral
                }
                Column(Modifier.padding(16.dp)) {
                    StatusText(text, tone)
                    if (panelOn) {
                        Column(Modifier.padding(top = 8.dp)) { EdgePanelFeature.PanelSettings() }
                    } else {
                        TextButton(onClick = onOpenTools, modifier = Modifier.padding(top = 4.dp)) { Text("Go to Tools") }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tiles(tiles: List<Pair<Feature, Class<out TileService>>>, onOpenTools: () -> Unit) {
    val context = LocalContext.current
    if (tiles.isEmpty()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                "No tiles yet. Tools like Developer options add one when they're on.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onOpenTools, modifier = Modifier.padding(top = 4.dp)) { Text("Go to Tools") }
        }
        return
    }
    val canRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    tiles.forEachIndexed { i, (feature, tile) ->
        if (i > 0) GroupDivider(inset = 70.dp)
        ListRow(
            title = tileLabel(context, tile).toString(),
            subtitle = "Long-press the tile to open its settings",
            leading = { IconTile(feature.icon, active = true) },
            trailing = if (canRequest) {
                { FilledTonalButton(onClick = { requestAddTile(context, tile, feature.icon) }) { Text("Add") } }
            } else null,
        )
    }
    if (!canRequest) {
        Text(
            "Add them from the Quick Settings edit screen (the pencil in the pull-down shade).",
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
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
