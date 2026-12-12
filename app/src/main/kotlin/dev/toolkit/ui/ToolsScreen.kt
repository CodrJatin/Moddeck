package dev.toolkit.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.toolkit.FeatureRegistry
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState
import dev.toolkit.features.edgepanel.EdgePanelFeature
import dev.toolkit.features.edgepanel.PanelSwitch
import dev.toolkit.ui.theme.Moddeck
import kotlinx.coroutines.delay

/**
 * The Tools tab: search, the switches that matter right now, a banner when a tool needs a
 * step, then every tool by category with its status and on/off switch.
 */
@Composable
fun ToolsScreen(refresh: Int, padding: PaddingValues, onChanged: () -> Unit, nav: Nav) {
    val context = LocalContext.current
    val c = Moddeck.colors
    val features = remember { FeatureRegistry.all.filter { it.listedInTools } }
    val needsSetup = remember(refresh) {
        features.filter { FeatureState.isEnabled(context, it) && it.missingRequirements(context).isNotEmpty() }
    }
    val onCount = remember(refresh) { features.count { FeatureState.isEnabled(context, it) } }
    val switches = remember(refresh) { EdgePanelFeature.availableSwitches(context) }
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val matches = features.filter {
        q.isEmpty() || it.title.contains(q, ignoreCase = true) || it.description.contains(q, ignoreCase = true)
    }
    var i = 4

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).riseIn("tools", 0), verticalAlignment = Alignment.CenterVertically) {
                Logo(size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text("moddeck", Modifier.weight(1f), style = Moddeck.type.title.copy(fontSize = Moddeck.type.heading.fontSize * 1.35f, letterSpacing = Moddeck.type.title.letterSpacing * 1.6f), color = c.text)
                Pill("$onCount of ${features.size} on")
            }
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp).riseIn("tools", 1),
                placeholder = { Text("Search tools", style = Moddeck.type.body) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null, Modifier.size(20.dp), tint = c.textMuted) },
                trailingIcon = if (query.isNotEmpty()) {
                    { IconButton(onClick = { query = "" }) { Icon(painterResource(R.drawable.ic_close), "Clear search", Modifier.size(18.dp), tint = c.textMuted) } }
                } else null,
                singleLine = true,
                shape = FieldShape,
                colors = fieldColors(),
                textStyle = Moddeck.type.body,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            )
        }
        if (q.isEmpty() && switches.isNotEmpty()) {
            item { SectionLabel("Right now", Modifier.riseIn("tools", 2)) }
            item {
                LazyRow(
                    Modifier.riseIn("tools", 2),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                ) {
                    items(switches, key = { it.key }) { LiveCard(it, refresh) }
                }
            }
        }
        if (q.isEmpty() && needsSetup.isNotEmpty()) {
            item {
                val first = needsSetup.first()
                val steps = first.missingRequirements(context).size
                Banner(
                    title = if (needsSetup.size == 1) "${first.title} needs ${if (steps == 1) "a step" else "$steps steps"}"
                    else "${needsSetup.size} tools need a step",
                    detail = if (needsSetup.size == 1) first.missingRequirements(context).first().title
                    else needsSetup.joinToString { it.title },
                    modifier = Modifier.padding(top = 20.dp).riseIn("tools", 3),
                    action = "Fix",
                    onAction = { nav.openTool(first.id) },
                )
            }
        }
        Feature.Category.entries.forEach { category ->
            val inCategory = matches.filter { it.category == category }
            if (inCategory.isEmpty()) return@forEach
            val n = i++
            item(key = "label:${category.name}") { SectionLabel(category.title, Modifier.riseIn("tools", n)) }
            item(key = "group:${category.name}") {
                Group(Modifier.riseIn("tools", n)) {
                    inCategory.forEachIndexed { index, feature ->
                        if (index > 0) GroupDivider(inset = 72.dp)
                        ToolRow(feature, refresh, onChanged, onOpen = { nav.openTool(feature.id) })
                    }
                }
            }
        }
        if (matches.isEmpty()) {
            item {
                EmptyState(
                    R.drawable.ic_search,
                    "No tools match “$q”",
                    "Try another word, or clear the search.",
                    Modifier.padding(top = 24.dp),
                )
            }
        }
        item {
            Row(Modifier.padding(top = 24.dp, start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_shield), null, Modifier.size(16.dp), tint = c.textMuted)
                Spacer(Modifier.width(8.dp))
                Hint("Only the model download and Gemini summaries use the internet, and only when you choose them.")
            }
        }
    }
}

/** A tool in the list: tap the left part to open its page; the switch turns it on and off. */
@Composable
private fun ToolRow(feature: Feature, refresh: Int, onChanged: () -> Unit, onOpen: () -> Unit) {
    val context = LocalContext.current
    val supported = feature.isSupported()
    val enabled = remember(refresh) { FeatureState.isEnabled(context, feature) }
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val status = remember(refresh, enabled) { if (enabled) feature.status(context) else null }
    val (text, tone) = featureStatus(feature, supported, enabled, missing.size, status)

    ListRow(
        title = feature.title,
        onClick = onOpen,
        leading = { IconTile(feature.icon, feature.hue, on = enabled && missing.isEmpty()) },
        below = { StatusText(text, tone, mono = tone == Tone.Normal && looksLikeValue(text)) },
        trailing = {
            ModSwitch(
                checked = enabled,
                enabled = supported,
                label = feature.title,
                onCheckedChange = {
                    FeatureState.setEnabled(context, feature, it)
                    onChanged()
                },
            )
        },
    )
}

/** A tool's one-line status, shared by the list and its page. */
fun featureStatus(feature: Feature, supported: Boolean, enabled: Boolean, missing: Int, status: String?): Pair<String, Tone> = when {
    !supported -> "Needs Android ${androidVersionName(feature.minSdk)} or newer" to Tone.Error
    !enabled -> "Off" to Tone.Normal
    missing > 0 -> (if (missing == 1) "Needs 1 step" else "Needs $missing steps") to Tone.Warning
    else -> (status ?: "On") to Tone.Normal
}

/** A switch for something live on the phone, like wireless debugging. Tapping it toggles. */
@Composable
private fun LiveCard(switch: PanelSwitch, refresh: Int) {
    val context = LocalContext.current
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    // Bumped after a change, and again a moment later once slow state (like a port) settles.
    var tick by remember { mutableIntStateOf(0) }
    var settled by remember { mutableIntStateOf(0) }
    val on = remember(refresh, tick, settled) { switch.isOn(context) }
    val status = remember(refresh, tick, settled) { switch.status(context) }
    LaunchedEffect(tick) {
        if (tick > 0) { delay(1_500); settled++ }
    }
    Column(
        Modifier
            .width(156.dp)
            .height(108.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(20.dp))
            .clickable(role = Role.Switch) {
                haptics.tick()
                switch.setOn(context, !on)?.let {
                    haptics.reject()
                    Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
                }
                tick++
            }
            .semantics { stateDescription = if (on) "On" else "Off" }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(switch.icon, switch.hue, on = on, size = 34.dp)
            Spacer(Modifier.weight(1f))
            Box(Modifier.padding(start = 4.dp)) { ModSwitch(on, onCheckedChange = null, modifier = Modifier) }
        }
        Spacer(Modifier.weight(1f))
        Text(switch.title, style = Moddeck.type.caption.copy(fontWeight = FontWeight.SemiBold), color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            status,
            style = if (looksLikeValue(status)) Moddeck.type.mono.copy(fontSize = Moddeck.type.caption.fontSize * 0.92f) else Moddeck.type.caption,
            color = c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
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
