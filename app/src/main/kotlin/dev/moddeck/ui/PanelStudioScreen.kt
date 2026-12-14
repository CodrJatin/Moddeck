package dev.moddeck.ui

import android.content.ComponentName
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.R
import dev.moddeck.core.FeatureState
import dev.moddeck.features.edgepanel.EdgePanelFeature
import dev.moddeck.features.edgepanel.EdgePanelService
import dev.moddeck.features.edgepanel.PanelConfig
import dev.moddeck.ui.theme.Moddeck
import kotlin.math.roundToInt

private enum class StudioTab(val label: String) { Layout("Layout"), Handle("Handle"), Items("Items"), Behavior("Behavior") }

/**
 * The edge panel studio: a live preview on top, and everything about the panel below.
 * Every change is saved at once and the real panel follows it.
 */
@Composable
fun PanelStudioScreen(refresh: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    val c = Moddeck.colors
    var config by remember { mutableStateOf(PanelConfig.read(context)) }
    val save: (PanelConfig) -> Unit = { config = it; PanelConfig.write(context, it) }
    val all = remember(refresh) { EdgePanelFeature.availableSwitches(context) }
    // The preview's switches are pretend: tapping them doesn't change the phone.
    val pretend = remember(refresh) { mutableStateMapOf<String, Boolean>().apply { all.forEach { put(it.key, it.isOn(context)) } } }
    val statuses = remember(refresh) { all.associate { it.key to it.status(context) } }
    var open by remember { mutableStateOf(true) }
    var tab by rememberSaveable { mutableStateOf(StudioTab.Layout) }
    val panelOn = remember(refresh) { FeatureState.isEnabled(context, EdgePanelFeature) }
    // Turning off Accessibility permission takes the panel away too, since it's one of the services.
    val paused = remember(refresh) {
        ComponentName(context, EdgePanelService::class.java) in AccessibilityPause.paused(context)
    }
    val shown = config.shown(all)

    Column(Modifier.fillMaxSize().background(c.ground)) {
        PageBar(onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        ) {
            Text("Edge panel studio", style = Moddeck.type.display, color = c.text, modifier = Modifier.riseIn("studio", 0))
            Text(
                when {
                    !panelOn -> "The panel is off. Turn it on in Quick access to see changes on screen."
                    paused -> "Accessibility permission is off, so the panel is too. Turn it back on in the Tools tab."
                    EdgePanelService.running -> "Running · ${shown.size} ${if (shown.size == 1) "item" else "items"}. Changes show on screen straight away."
                    else -> "Finish its setup in Quick access to see it on screen."
                },
                Modifier.padding(top = 6.dp).riseIn("studio", 0),
                style = Moddeck.type.body, color = c.textMuted,
            )
            PanelPreview(
                config,
                shown.map { PreviewItem(it, pretend[it.key] == true, statuses[it.key].orEmpty()) },
                open = open,
                modifier = Modifier.padding(top = 18.dp).riseIn("studio", 1),
                onToggle = { pretend[it.key] = pretend[it.key] != true },
                onHandle = { open = !open },
            )
            Hint(
                if (open) "Tap a switch to try it, or the handle to close the tray. This preview doesn't change the phone."
                else "Tap the handle to open the tray.",
                Modifier.padding(top = 8.dp, start = 4.dp),
            )

            StudioTabs(tab, onSelect = { tab = it }, modifier = Modifier.padding(top = 20.dp).riseIn("studio", 2))
            AnimatedContent(tab, transitionSpec = crossFade(200, 100), label = "studio") { t ->
                Column(Modifier.padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    when (t) {
                        StudioTab.Layout -> LayoutTab(config, save)
                        StudioTab.Handle -> HandleTab(config, onLive = { config = it }, save = save)
                        StudioTab.Items -> ItemsTab(config, all, statuses, save)
                        StudioTab.Behavior -> BehaviorTab(config, save)
                    }
                }
            }
        }
    }
}

/** White indicator, dark label: the studio's own tabs, monochrome like the panel. */
@Composable
private fun StudioTabs(selected: StudioTab, onSelect: (StudioTab) -> Unit, modifier: Modifier = Modifier) {
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(16.dp))
            .padding(4.dp),
    ) {
        val w = maxWidth / StudioTab.entries.size
        val x by animateDpAsState(w * selected.ordinal, touchSpec(), label = "tab")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(w).fillMaxHeight().clip(RoundedCornerShape(12.dp)).background(c.text))
        Row(Modifier.fillMaxSize()) {
            StudioTab.entries.forEach { t ->
                val on = t == selected
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp))
                        .selectable(on, role = Role.Tab) { if (!on) haptics.tick(); onSelect(t) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(t.label, style = Moddeck.type.caption.copy(fontWeight = FontWeight.SemiBold), color = if (on) c.ground else c.textMuted)
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldLabel(label)
        content()
    }
}

@Composable
private fun LayoutTab(config: PanelConfig, save: (PanelConfig) -> Unit) {
    Field("Tray style") {
        Segmented(PanelConfig.Layout.entries, config.layout, { it.label }, { save(config.copy(layout = it)) })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(3f)) {
            Field("Size") { Segmented(PanelConfig.Size.entries, config.size, { it.label }, { save(config.copy(size = it)) }) }
        }
        Box(Modifier.weight(2f)) {
            Field("Grid columns") {
                Segmented(listOf(2, 3), config.columns, { it.toString() }, { save(config.copy(columns = it)) })
            }
        }
    }
    Field("Material") {
        Segmented(PanelConfig.Material.entries, config.material, { it.label }, { save(config.copy(material = it)) })
    }
    Hint("Frosted blurs the screen behind the tray on Android 12 and newer.")
    Group {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SwitchRow(
                "Status line", "Live values under each name, in the List style",
                config.statusLine, { save(config.copy(statusLine = it)) },
            )
        }
    }
}

@Composable
private fun HandleTab(config: PanelConfig, onLive: (PanelConfig) -> Unit, save: (PanelConfig) -> Unit) {
    val c = Moddeck.colors
    Field("Edge") {
        Segmented(listOf(true, false), config.left, { if (it) "Left" else "Right" }, { save(config.copy(left = it)) })
    }
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ModSlider("Length", config.handleLength.toFloat(), 40f..140f, "${config.handleLength} dp",
                onChange = { onLive(config.copy(handleLength = it.roundToInt())) }, onDone = { save(config) })
            ModSlider("Thickness", config.handleThickness.toFloat(), 3f..14f, "${config.handleThickness} dp",
                onChange = { onLive(config.copy(handleThickness = it.roundToInt())) }, onDone = { save(config) })
            ModSlider("Opacity", config.handleOpacity * 100, 20f..100f, "${(config.handleOpacity * 100).roundToInt()}%",
                onChange = { onLive(config.copy(handleOpacity = it.roundToInt() / 100f)) }, onDone = { save(config) })
            ModSlider("Height on screen", config.y * 100, 0f..100f, "${(config.y * 100).roundToInt()}%",
                onChange = { onLive(config.copy(y = it.roundToInt() / 100f)) }, onDone = { save(config) })
        }
    }
    Field("Handle colour") {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            PanelConfig.HandleColor.entries.forEach { h ->
                val on = h == config.handleColor
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .border(2.dp, if (on) c.text else c.control, CircleShape)
                        .selectable(on, role = Role.RadioButton) { save(config.copy(handleColor = h)) }
                        .semantics { contentDescription = h.label },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).background(Color(h.argb))
                            .let { if (h == PanelConfig.HandleColor.Black) it.border(1.dp, Color(0xFF5D6570), CircleShape) else it },
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            ModButton("Reset handle", onClick = { save(PanelConfig.resetHandle(config)) }, kind = ButtonKind.Text)
        }
    }
    Hint("You can also drag the handle up and down on the screen edge.")
}

@Composable
private fun ItemsTab(
    config: PanelConfig,
    all: List<dev.moddeck.features.edgepanel.PanelSwitch>,
    statuses: Map<String, String>,
    save: (PanelConfig) -> Unit,
) {
    val c = Moddeck.colors
    val ordered = config.ordered(all)
    val shown = config.shown(all)
    if (ordered.isEmpty()) {
        EmptyState(R.drawable.ic_feature_edge_panel, "Nothing to show yet", "Turn on tools like Developer options and their switches appear here.")
        return
    }
    Group {
        ordered.forEachIndexed { i, s ->
            if (i > 0) GroupDivider(inset = 16.dp)
            val visible = s.key !in config.hidden
            fun move(by: Int) {
                val keys = ordered.map { it.key }.toMutableList()
                val j = i + by
                if (j !in keys.indices) return
                keys[i] = keys[j].also { keys[j] = keys[i] }
                save(config.copy(order = keys))
            }
            Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column {
                    IconButton(onClick = { move(-1) }, enabled = i > 0, modifier = Modifier.size(32.dp)) {
                        Icon(painterResource(R.drawable.ic_arrow_up), "Move ${s.title} up", Modifier.size(16.dp), tint = if (i > 0) c.textBody else c.textOff)
                    }
                    IconButton(onClick = { move(1) }, enabled = i < ordered.lastIndex, modifier = Modifier.size(32.dp)) {
                        Icon(painterResource(R.drawable.ic_arrow_down), "Move ${s.title} down", Modifier.size(16.dp), tint = if (i < ordered.lastIndex) c.textBody else c.textOff)
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconTile(s.icon, on = visible, size = 38.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.title, style = Moddeck.type.body.copy(fontWeight = FontWeight.Medium), color = if (visible) c.text else c.textMuted)
                    Text(
                        if (visible) "Position ${shown.indexOf(s) + 1} · ${statuses[s.key].orEmpty()}" else "Hidden",
                        style = Moddeck.type.caption, color = c.textMuted, maxLines = 1,
                    )
                }
                ModSwitch(visible, label = "Show ${s.title}", onCheckedChange = {
                    save(config.copy(hidden = if (it) config.hidden - s.key else config.hidden + s.key))
                })
            }
        }
    }
    Hint("Switches for tools that are off don't show. Tapping Private DNS's name in the panel moves to the next starred server.")
}

@Composable
private fun BehaviorTab(config: PanelConfig, save: (PanelConfig) -> Unit) {
    Field("Open the tray with") {
        Segmented(PanelConfig.OpenWith.entries, config.openWith, { it.label }, { save(config.copy(openWith = it)) })
    }
    Field("Long-press the handle to") {
        Segmented(PanelConfig.LongPress.entries, config.longPress, { it.label }, { save(config.copy(longPress = it)) })
    }
    Group {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
            SwitchRow("Close after a switch", "The tray slides away once you flip something", config.autoClose, { save(config.copy(autoClose = it)) })
        }
    }
    Hint("Haptics follow the switch in Settings.")
}
