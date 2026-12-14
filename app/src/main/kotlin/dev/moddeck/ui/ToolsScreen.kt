package dev.moddeck.ui

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import dev.moddeck.FeatureRegistry
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.FeatureState
import dev.moddeck.features.edgepanel.EdgePanelFeature
import dev.moddeck.features.edgepanel.PanelSwitch
import dev.moddeck.ui.theme.Moddeck
import kotlinx.coroutines.delay

/** Search shows up only once the list is long enough to need it. */
private const val SEARCH_FROM = 9

/**
 * The Tools tab: a banner when a tool needs a step, then every tool by category. A row's switch
 * is the thing the tool controls (Developer options shown, Private DNS on), never the tool
 * itself; tools without such a thing show their status and open their page. The accessibility
 * permission switch comes before the tools, and tools switched off on their page sit together at the end.
 */
@Composable
fun ToolsScreen(refresh: Int, padding: PaddingValues, onChanged: () -> Unit, nav: Nav) {
    val context = LocalContext.current
    val c = Moddeck.colors
    val listed = remember { FeatureRegistry.all.filter { it.listedInTools } }
    val enabled = remember(refresh) { listed.filter { FeatureState.isEnabled(context, it) } }
    // The edge panel lives in Quick access, but its setup belongs in the banner too.
    val needsSetup = remember(refresh) {
        FeatureRegistry.all.filter { FeatureState.isEnabled(context, it) && it.missingRequirements(context).isNotEmpty() }
    }
    var query by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    fun matches(f: Feature) = q.isEmpty() || f.title.contains(q, ignoreCase = true) || f.description.contains(q, ignoreCase = true)
    val shown = enabled.filter(::matches)
    val off = listed.filter { it !in enabled && matches(it) }
    var i = 3

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding.page()) {
        item {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).riseIn("tools", 0), verticalAlignment = Alignment.CenterVertically) {
                Logo(size = 34.dp)
                Spacer(Modifier.width(10.dp))
                Text("moddeck", Modifier.weight(1f), style = Moddeck.type.title.copy(fontSize = Moddeck.type.heading.fontSize * 1.35f, letterSpacing = Moddeck.type.title.letterSpacing * 1.6f), color = c.text)
            }
        }
        if (listed.size >= SEARCH_FROM) item {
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
        if (q.isEmpty() && needsSetup.isNotEmpty()) {
            item {
                val first = needsSetup.first()
                val steps = first.missingRequirements(context)
                Banner(
                    title = if (needsSetup.size == 1) "${first.title} needs ${if (steps.size == 1) "a step" else "${steps.size} steps"}"
                    else "${needsSetup.size} tools need a step",
                    detail = if (needsSetup.size == 1) steps.first().title else needsSetup.joinToString { it.title },
                    modifier = Modifier.padding(top = 20.dp).riseIn("tools", 2),
                    action = "Fix",
                    onAction = { open(first, nav) },
                )
            }
        } else if (q.isEmpty()) {
            item {
                AllClear(enabled, onOpen = { open(it, nav) }, modifier = Modifier.padding(top = 20.dp).riseIn("tools", 2))
            }
        }
        if (q.isEmpty()) {
            val n = i++
            item(key = "label:accessibility") { SectionLabel("Accessibility", Modifier.riseIn("tools", n)) }
            item(key = "group:accessibility") { AccessibilityCard(refresh, onChanged, Modifier.riseIn("tools", n)) }
        }
        Feature.Category.entries.forEach { category ->
            val inCategory = shown.filter { it.category == category }
            if (inCategory.isEmpty()) return@forEach
            val n = i++
            item(key = "label:${category.name}") {
                SectionLabel(category.title, Modifier.riseIn("tools", n)) { Count(inCategory.size) }
            }
            item(key = "group:${category.name}") {
                Group(Modifier.riseIn("tools", n)) {
                    inCategory.forEachIndexed { index, feature ->
                        if (index > 0) GroupDivider(inset = 72.dp)
                        ToolRow(feature, refresh, onOpen = { open(feature, nav) })
                    }
                }
            }
        }
        if (off.isNotEmpty()) {
            val n = i++
            item(key = "label:off") { SectionLabel("Turned off", Modifier.riseIn("tools", n)) { Count(off.size) } }
            item(key = "group:off") {
                Group(Modifier.riseIn("tools", n)) {
                    off.forEachIndexed { index, feature ->
                        if (index > 0) GroupDivider(inset = 72.dp)
                        ListRow(
                            title = feature.title,
                            onClick = { open(feature, nav) },
                            leading = { IconTile(feature.icon) },
                            below = {
                                if (feature.isSupported()) StatusText("Off · open to turn it on")
                                else StatusText("Needs Android ${androidVersionName(feature.minSdk)} or newer", Tone.Error)
                            },
                            trailing = { Chevron() },
                        )
                    }
                }
            }
        }
        if (shown.isEmpty() && off.isEmpty()) {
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

/** How many tools the all-clear card shows before folding the rest into "+N". */
private const val CHIPS = 6

/**
 * Shown in the banner's place when nothing needs a step: a green check, how many tools are
 * on, and their icons (in their hues) as shortcuts to their pages.
 */
@Composable
private fun AllClear(on: List<Feature>, onOpen: (Feature) -> Unit, modifier: Modifier = Modifier) {
    val c = Moddeck.colors
    val shape = RoundedCornerShape(22.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.surface)
            .background(Brush.verticalGradient(listOf(c.success.copy(alpha = 0.12f), c.success.copy(alpha = 0.03f))))
            .border(1.dp, c.success.copy(alpha = 0.32f), shape)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.success.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(22.dp), tint = c.success) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("All set", style = Moddeck.type.heading, color = c.text)
                Hint(
                    when (on.size) {
                        0 -> "Nothing needs fixing · no tools on yet"
                        1 -> "Nothing needs fixing · 1 tool on"
                        else -> "Nothing needs fixing · ${on.size} tools on"
                    },
                )
            }
        }
        if (on.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                on.take(CHIPS).forEach { feature ->
                    IconTile(
                        feature.icon, feature.hue, on = true, size = 36.dp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(11.dp))
                            .clickable(onClickLabel = "Open ${feature.title}") { onOpen(feature) }
                            .semantics { contentDescription = feature.title },
                    )
                }
                if (on.size > CHIPS) Pill("+${on.size - CHIPS}")
            }
        }
    }
}

/** The number of tools in a section, beside its label. */
@Composable
private fun Count(n: Int) = Text(n.toString(), style = Moddeck.type.mono, color = Moddeck.colors.textMuted)

/** A tool's page, or Quick access for the edge panel, which has no page of its own. */
private fun open(feature: Feature, nav: Nav) =
    if (feature.listedInTools) nav.openTool(feature.id) else nav.openTab(Tab.Quick)

/** The switch for what [feature] controls on the phone, if it has one and it's on. */
fun liveSwitch(context: Context, feature: Feature): PanelSwitch? =
    feature.switchKey?.let { key -> EdgePanelFeature.availableSwitches(context).firstOrNull { it.key == key } }

/**
 * A tool that's on. Tapping the row opens its page. The switch, when the tool has one and is
 * set up, changes what it controls; otherwise the row shows its status and a chevron.
 */
@Composable
private fun ToolRow(feature: Feature, refresh: Int, onOpen: () -> Unit) {
    val context = LocalContext.current
    val missing = remember(refresh) { feature.missingRequirements(context) }
    val switch = remember(refresh) { liveSwitch(context, feature).takeIf { missing.isEmpty() } }
    // Bumped after a change, and again a moment later once slow state (like a port) settles.
    var tick by remember { mutableIntStateOf(0) }
    var settled by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick) { if (tick > 0) { delay(1_500); settled++ } }
    val on = remember(refresh, tick, settled) { switch?.isOn?.invoke(context) }
    val status = remember(refresh, tick, settled) {
        when {
            missing.isNotEmpty() -> null
            switch != null -> switch.status(context)
            else -> feature.status(context)
        }
    }
    val (text, tone) = featureStatus(feature, feature.isSupported(), enabled = true, missing.size, status)

    ListRow(
        title = feature.title,
        onClick = onOpen,
        leading = { IconTile(feature.icon, feature.hue, on = missing.isEmpty() && on != false) },
        below = { StatusText(text, tone, mono = tone == Tone.Normal && looksLikeValue(text)) },
        trailing = {
            if (switch != null && on != null) {
                ModSwitch(
                    checked = on,
                    label = feature.title,
                    onCheckedChange = {
                        switch.setOn(context, it)?.let { error -> Toast.makeText(context, error, Toast.LENGTH_SHORT).show() }
                        tick++
                    },
                )
            } else {
                Chevron()
            }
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

fun androidVersionName(sdk: Int): String = when (sdk) {
    30 -> "11"
    31, 32 -> "12"
    33 -> "13"
    34 -> "14"
    35 -> "15"
    36 -> "16"
    else -> "API $sdk"
}
