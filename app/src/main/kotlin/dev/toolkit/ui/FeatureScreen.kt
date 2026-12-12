package dev.toolkit.ui

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState
import dev.toolkit.core.Requirement
import dev.toolkit.core.tile.TileState
import dev.toolkit.features.edgepanel.EdgePanelFeature
import dev.toolkit.features.edgepanel.PanelConfig
import dev.toolkit.ui.theme.Moddeck

/**
 * One tool's page, always in the same order (DESIGN.md): hero, the live card (what the tool
 * controls, or its status), setup steps, the tool's own settings, its shortcuts, then
 * "Use this tool".
 */
@Composable
fun FeatureScreen(feature: Feature, refresh: Int, onChanged: () -> Unit, nav: Nav) {
    val context = LocalContext.current
    val c = Moddeck.colors
    val supported = feature.isSupported()
    val enabled = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val status = remember(refresh, enabled) { if (enabled) feature.status(context) else null }
    val settingsIntent = remember(refresh) { feature.systemSettingsIntent(context) }
    val screen = "tool:${feature.id}"

    Column(Modifier.fillMaxSize().background(c.ground)) {
        PageBar(onBack = nav.back) {
            if (enabled && settingsIntent != null) {
                IconButton(onClick = {
                    runCatching { context.startActivity(settingsIntent) }.onFailure {
                        Toast.makeText(context, "Couldn't open system settings", Toast.LENGTH_SHORT).show()
                    }
                }) {
                    Icon(painterResource(R.drawable.ic_open_external), "Open the Android setting", Modifier.size(20.dp), tint = c.textBody)
                }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                // Make room for the keyboard ourselves, so the window doesn't pan while typing.
                .consumeWindowInsets(WindowInsets.statusBars)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
        ) {
            // Hero.
            Column(Modifier.riseIn(screen, 0)) {
                HeroIcon(feature.icon, feature.hue, Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                Text(feature.title, style = Moddeck.type.display, color = c.text)
                Spacer(Modifier.height(6.dp))
                Text(feature.description, style = Moddeck.type.body, color = c.textBody)
            }

            // What the tool controls, live: its switch (Developer options, Private DNS…) or its status.
            if (enabled || !supported) {
                Group(Modifier.padding(top = 22.dp).riseIn(screen, 1)) { LiveStatus(feature, supported, missing.size, status, refresh, onChanged) }
            }

            if (enabled && missing.isNotEmpty()) {
                SectionLabel("Setup", Modifier.riseIn(screen, 2), trailing = {
                    ModButton("Check again", onClick = onChanged, kind = ButtonKind.Text)
                })
                SetupSteps(feature.requirements, refresh, onChanged, Modifier.riseIn(screen, 2))
            }

            if (enabled && feature.hasSettings) {
                SectionLabel("Settings", Modifier.riseIn(screen, 3))
                if (feature.settingsInOwnCards) {
                    Box(Modifier.riseIn(screen, 3)) { feature.SettingsContent(onChanged) }
                } else {
                    Group(Modifier.riseIn(screen, 3)) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { feature.SettingsContent(onChanged) }
                    }
                }
            }

            if (enabled) Shortcuts(feature, refresh, nav, Modifier.riseIn(screen, 4))

            // Whether Moddeck offers the tool at all: last, so it's never mistaken for the tool's own switch.
            if (supported) {
                SectionLabel("Tool", Modifier.riseIn(screen, 5))
                Group(Modifier.riseIn(screen, 5)) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        SwitchRow(
                            title = "Use this tool",
                            subtitle = if (enabled) "Off takes away its tile, its edge panel switch and anything it runs in the background. Its settings are kept."
                            else "Turn on to get its tile, edge panel switch and settings back.",
                            checked = enabled,
                            onCheckedChange = {
                                FeatureState.setEnabled(context, feature, it)
                                onChanged()
                            },
                        )
                    }
                }
            }
        }
    }
}

/**
 * The top card of a tool's page: the switch for what the tool controls, with its live state
 * ("Developer options · Shown"), or for tools without one, just how it's doing.
 */
@Composable
private fun LiveStatus(feature: Feature, supported: Boolean, missing: Int, status: String?, refresh: Int, onChanged: () -> Unit) {
    val context = LocalContext.current
    val switch = remember(refresh) { if (supported && missing == 0) liveSwitch(context, feature) else null }
    var tick by remember { mutableIntStateOf(0) }
    var settled by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { if (tick > 0) { delay(1_500); settled++ } }
    val on = remember(refresh, tick, settled) { switch?.isOn?.invoke(context) }
    val live = remember(refresh, tick, settled) { switch?.status?.invoke(context) ?: status }
    val (text, tone) = featureStatus(feature, supported, enabled = true, missing, live)
    ListRow(
        title = switch?.title ?: "Status",
        below = { StatusText(text, tone, mono = tone == Tone.Normal && looksLikeValue(text)) },
        trailing = if (switch != null && on != null) {
            {
                ModSwitch(on, label = switch.title, onCheckedChange = {
                    switch.setOn(context, it)?.let { e -> Toast.makeText(context, e, Toast.LENGTH_SHORT).show() }
                    tick++
                    onChanged()
                })
            }
        } else null,
    )
}

/** Back on the left, optional actions on the right. */
@Composable
fun PageBar(onBack: () -> Unit, actions: @Composable () -> Unit = {}) {
    val c = Moddeck.colors
    Row(
        Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), "Back", Modifier.size(22.dp), tint = c.text)
        }
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/**
 * A tool's setup as numbered steps with a line between them: done steps show an accent
 * check, the first unfinished one is open with its instructions.
 */
@Composable
fun SetupSteps(requirements: List<Requirement>, refresh: Int, onChanged: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val c = Moddeck.colors
    val met = remember(refresh) { requirements.map { it.isMet(context) } }
    val current = met.indexOfFirst { !it }
    Group(modifier.animateContentSize(fadeSpec())) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${met.count { it }} of ${met.size} done", Modifier.weight(1f), style = Moddeck.type.caption, color = c.textMuted)
            }
            ProgressBar(met.count { it }.toFloat() / met.size.coerceAtLeast(1), Modifier.padding(top = 8.dp, bottom = 14.dp))
            requirements.forEachIndexed { i, requirement ->
                Row {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        StepMarker(i + 1, done = met[i], current = i == current)
                        if (i < requirements.lastIndex) {
                            Box(Modifier.width(2.dp).height(if (i == current) 0.dp else 18.dp).background(c.line))
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f).padding(top = 2.dp, bottom = 12.dp)) {
                        Text(
                            requirement.title,
                            style = Moddeck.type.body.copy(fontWeight = FontWeight.SemiBold),
                            color = if (met[i]) c.textMuted else c.text,
                        )
                        if (i == current) {
                            Spacer(Modifier.height(8.dp))
                            requirement.SetupContent(onChanged = onChanged)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepMarker(n: Int, done: Boolean, current: Boolean) {
    val c = Moddeck.colors
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (done) c.accent else Color.Transparent)
            .border(2.dp, if (done) c.accent else if (current) c.warning else c.control, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (done) Icon(painterResource(R.drawable.ic_check), "Done", Modifier.size(14.dp), tint = Color.White)
        else Text(n.toString(), style = Moddeck.type.caption.copy(fontWeight = FontWeight.SemiBold), color = if (current) c.warning else c.textMuted)
    }
}

/** Where else the tool lives: its Quick Settings tile and its edge panel entry. */
@Composable
private fun Shortcuts(feature: Feature, refresh: Int, nav: Nav, modifier: Modifier) {
    val context = LocalContext.current
    val panelSwitch = remember(refresh) { EdgePanelFeature.availableSwitches(context).firstOrNull { it.featureId == feature.id } }
    if (feature.tiles.isEmpty() && panelSwitch == null) return
    val openQuick = { nav.openTab(Tab.Quick) }
    Column(modifier) {
        SectionLabel("Shortcuts")
        Group {
            feature.tiles.forEachIndexed { i, tile ->
                if (i > 0) GroupDivider()
                val added = remember(refresh) { TileState.isAdded(context, tile) }
                ListRow(
                    title = "Quick Settings tile",
                    subtitle = if (added) "Added" else "Not added yet",
                    onClick = openQuick,
                    trailing = { Chevron() },
                )
            }
            if (panelSwitch != null) {
                if (feature.tiles.isNotEmpty()) GroupDivider()
                val where = remember(refresh) {
                    val config = PanelConfig.read(context)
                    val panelOn = FeatureState.isEnabled(context, EdgePanelFeature)
                    val shown = config.shown(EdgePanelFeature.availableSwitches(context))
                    val position = shown.indexOfFirst { it.key == panelSwitch.key }
                    when {
                        !panelOn -> "Edge panel is off"
                        position < 0 -> "Hidden"
                        else -> "Shown · ${ordinal(position + 1)} item"
                    }
                }
                ListRow(title = "Edge panel", subtitle = where, onClick = openQuick, trailing = { Chevron() })
            }
        }
    }
}

private fun ordinal(n: Int): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1 -> "st"
    n % 10 == 2 -> "nd"
    n % 10 == 3 -> "rd"
    else -> "th"
}
