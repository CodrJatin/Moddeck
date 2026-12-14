package dev.moddeck.ui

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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moddeck.FeatureRegistry
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.FeatureState
import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.core.tile.TileState
import dev.moddeck.features.edgepanel.EdgePanelFeature
import dev.moddeck.features.edgepanel.EdgePanelService
import dev.moddeck.features.edgepanel.PanelConfig

/** The Quick access tab: the edge panel and Quick Settings tiles, the ways to reach tools without opening the app. */
@Composable
fun QuickScreen(refresh: Int, padding: PaddingValues, onChanged: () -> Unit, nav: Nav) {
    val context = LocalContext.current
    val tiles = remember(refresh) {
        FeatureRegistry.all.filter { FeatureState.isEnabled(context, it) }.flatMap { f -> f.tiles.map { f to it } }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item { Column(Modifier.riseIn("quick", 0)) { TabHeader("Quick access", "Reach your tools without opening the app.") } }
        item { SectionLabel("Edge panel", Modifier.riseIn("quick", 1)) }
        item { EdgePanelCard(refresh, onChanged, nav, Modifier.riseIn("quick", 1)) }
        item { SectionLabel("Quick Settings tiles", Modifier.riseIn("quick", 2)) }
        item { Group(Modifier.riseIn("quick", 2)) { Tiles(tiles, refresh, nav) } }
    }
}

@Composable
private fun EdgePanelCard(refresh: Int, onChanged: () -> Unit, nav: Nav, modifier: Modifier) {
    val context = LocalContext.current
    val feature = EdgePanelFeature
    val on = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val config = remember(refresh) { PanelConfig.read(context) }
    val paused = remember(refresh) { ComponentName(context, EdgePanelService::class.java) in AccessibilityPause.paused(context) }
    val all = remember(refresh) { feature.availableSwitches(context) }
    val shown = config.shown(all)
    val items = remember(refresh) { shown.map { PreviewItem(it, it.isOn(context), it.status(context)) } }
    var open by remember { mutableStateOf(true) }

    Column(modifier) {
        Group {
            val status = when {
                !on -> "Off"
                missing.isNotEmpty() -> if (missing.size == 1) "Needs 1 step" else "Needs ${missing.size} steps"
                paused -> "Paused"
                EdgePanelService.running -> "Running · ${shown.size} ${if (shown.size == 1) "item" else "items"}"
                else -> "Starting…"
            }
            ListRow(
                title = "Edge panel",
                leading = { IconTile(feature.icon, feature.hue, on = on && missing.isEmpty()) },
                below = { StatusText(status, if (on && missing.isNotEmpty()) Tone.Warning else Tone.Normal) },
                trailing = {
                    ModSwitch(on, label = "Edge panel", onCheckedChange = {
                        FeatureState.setEnabled(context, feature, it)
                        onChanged()
                    })
                },
            )
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
                PanelPreview(
                    config, items, open = open && on,
                    height = 200.dp,
                    onHandle = { open = !open },
                    modifier = Modifier.padding(top = 4.dp),
                )
                FlowRow(
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Pill("${config.layout.label} · ${config.size.label}")
                    Pill(if (config.left) "Left edge" else "Right edge")
                    Pill("${shown.size} of ${all.size} shown")
                }
                ModButton("Customize panel", onClick = nav.openStudio, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            }
        }
        if (on && missing.isNotEmpty()) {
            SectionLabel("Setup", trailing = { ModButton("Check again", onClick = onChanged, kind = ButtonKind.Text) })
            SetupSteps(feature.requirements, refresh, onChanged)
        }
    }
}

@Composable
private fun Tiles(tiles: List<Pair<Feature, Class<out TileService>>>, refresh: Int, nav: Nav) {
    val context = LocalContext.current
    if (tiles.isEmpty()) {
        EmptyState(
            R.drawable.ic_nav_quick,
            "No tiles yet",
            "Tools like Developer options add one when they're on.",
        )
        ModButton("Go to Tools", onClick = { nav.openTab(Tab.Tools) }, kind = ButtonKind.Text, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        return
    }
    val canRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // Bumped when a request says the tile was added.
    var version by remember { mutableIntStateOf(0) }
    tiles.forEachIndexed { i, (feature, tile) ->
        if (i > 0) GroupDivider(inset = 72.dp)
        val added = remember(refresh, version) { TileState.isAdded(context, tile) }
        ListRow(
            title = tileLabel(context, tile).toString(),
            subtitle = if (added) "In Quick Settings · long-press it for its settings" else "Not in Quick Settings yet",
            leading = { IconTile(feature.icon, feature.hue, on = added) },
            trailing = when {
                added -> { { Pill("Added") } }
                canRequest -> { { ModButton("Add tile", onClick = { requestAddTile(context, tile, feature.icon) { version++ } }, kind = ButtonKind.Secondary) } }
                else -> null
            },
        )
    }
    if (!canRequest) {
        Hint(
            "Add them from the Quick Settings edit screen (the pencil in the pull-down shade).",
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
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
internal fun requestAddTile(context: Context, tile: Class<out TileService>, @DrawableRes icon: Int, onAdded: () -> Unit) {
    val statusBar = context.getSystemService(StatusBarManager::class.java) ?: return
    statusBar.requestAddTileService(
        ComponentName(context, tile),
        tileLabel(context, tile),
        Icon.createWithResource(context, icon),
        context.mainExecutor,
    ) { result ->
        val message = when (result) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED,
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> {
                TileState.setAdded(context, tile, true)
                onAdded()
                if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED) null else "This tile is already in Quick Settings"
            }
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> null
            else -> "Couldn't add it here. Add it from the Quick Settings edit screen."
        }
        message?.let { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
}
