package dev.toolkit.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.toolkit.R
import dev.toolkit.ui.theme.AppSettings
import dev.toolkit.ui.theme.Moddeck
import dev.toolkit.ui.theme.ToolHue
import kotlinx.coroutines.delay

/*
 * Moddeck's shared components. DESIGN.md says when to use each; features build their pages
 * from these rather than from raw Material components.
 */

// ---- Motion and haptics ----

/** A spring for things you touch, shortened or removed by the Motion setting. */
@Composable
fun <T> touchSpec(): FiniteAnimationSpec<T> = when (Moddeck.motion) {
    AppSettings.Motion.Full -> spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
    AppSettings.Motion.Calm -> tween(150)
    AppSettings.Motion.Off -> snap()
}

/** A fade for things that appear, shortened or removed by the Motion setting. */
@Composable
fun <T> fadeSpec(full: Int = 220): FiniteAnimationSpec<T> = when (Moddeck.motion) {
    AppSettings.Motion.Full -> tween(full)
    AppSettings.Motion.Calm -> tween(150)
    AppSettings.Motion.Off -> snap()
}

/** A cross-fade for swapping content, following the Motion setting. */
@Composable
fun <S> crossFade(inMs: Int = 200, outMs: Int = 120): AnimatedContentTransitionScope<S>.() -> ContentTransform {
    val motion = Moddeck.motion
    return {
        when (motion) {
            AppSettings.Motion.Full -> fadeIn(tween(inMs)) togetherWith fadeOut(tween(outMs))
            AppSettings.Motion.Calm -> fadeIn(tween(150)) togetherWith fadeOut(tween(150))
            AppSettings.Motion.Off -> fadeIn(snap()) togetherWith fadeOut(snap())
        }
    }
}

/** Haptics that follow the Settings switch. */
class Haptics(private val perform: (HapticFeedbackType) -> Unit, private val on: Boolean) {
    fun tick() { if (on) perform(HapticFeedbackType.ToggleOn) }
    fun confirm() { if (on) perform(HapticFeedbackType.Confirm) }
    fun reject() { if (on) perform(HapticFeedbackType.Reject) }
}

@Composable
fun rememberHaptics(): Haptics {
    val feedback = LocalHapticFeedback.current
    val on = Moddeck.haptics
    return remember(feedback, on) { Haptics({ feedback.performHapticFeedback(it) }, on) }
}

/** Screens whose entrance has played in this run of the app; it plays once per screen. */
private val entered = mutableSetOf<String>()

/** Rises 12 dp and fades in on a screen's first visit, [index] steps of 60 ms late. */
@Composable
fun Modifier.riseIn(screen: String, index: Int): Modifier {
    val motion = Moddeck.motion
    val play = remember { motion != AppSettings.Motion.Off && screen !in entered }
    val progress = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) {
        entered += screen
        if (play) {
            delay(index.coerceAtMost(8) * 60L)
            progress.animateTo(1f, if (motion == AppSettings.Motion.Full) tween(550) else tween(150))
        }
    }
    val rise = with(LocalDensity.current) { 12.dp.toPx() }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1 - progress.value) * rise
    }
}

/** Shrinks a little while pressed. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by androidx.compose.animation.core.animateFloatAsState(if (pressed) 0.97f else 1f, touchSpec(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

// ---- Layout ----

/** The page margin and the room the bars take. */
fun PaddingValues.page(): PaddingValues = PaddingValues(
    start = 20.dp,
    end = 20.dp,
    top = calculateTopPadding() + 12.dp,
    bottom = calculateBottomPadding() + 28.dp,
)

/** A tab's title row: big title, optional line under it, and something on the right. */
@Composable
fun TabHeader(title: String, subtitle: String? = null, trailing: (@Composable () -> Unit)? = null) {
    val c = Moddeck.colors
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Moddeck.type.title, color = c.text)
            if (subtitle != null) Text(subtitle, Modifier.padding(top = 4.dp), style = Moddeck.type.body, color = c.textMuted)
        }
        trailing?.invoke()
    }
}

/** A small uppercase label above a group. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 28.dp, bottom = 10.dp).heightIn(min = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text.uppercase(), Modifier.weight(1f), style = Moddeck.type.label, color = Moddeck.colors.textMuted)
        trailing?.invoke()
    }
}

/** A card: `surface` with a 1 dp `line` border. Holds rows split by [GroupDivider]. */
@Composable
fun Group(
    modifier: Modifier = Modifier,
    border: Color = Moddeck.colors.line,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = Moddeck.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(c.surface)
            .border(1.dp, border, RoundedCornerShape(22.dp)),
        content = content,
    )
}

@Composable
fun GroupDivider(inset: Dp = 16.dp) =
    HorizontalDivider(Modifier.padding(start = inset), thickness = 1.dp, color = Moddeck.colors.divider)

// ---- Icons ----

/**
 * A feature's icon on a `raised` tile. While it's on, the glyph takes the tool's hue and the
 * tile a 12% wash of it.
 */
@Composable
fun IconTile(@DrawableRes icon: Int, hue: ToolHue? = null, on: Boolean = false, size: Dp = 42.dp, modifier: Modifier = Modifier) {
    val c = Moddeck.colors
    val lit = on && hue != null
    val tint by animateColorAsState(
        if (lit) hue!!.color(c.dark) else if (on) c.text else c.textMuted, fadeSpec(), label = "glyph",
    )
    val wash by animateColorAsState(
        if (lit) hue!!.color(c.dark).copy(alpha = 0.12f).compositeOver(c.raised) else c.raised, fadeSpec(), label = "tile",
    )
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.31f)).background(wash),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(size * 0.52f), tint = tint)
    }
}

/** A tool page's hero: its glyph in its hue on a 14% tint of the hue. */
@Composable
fun HeroIcon(@DrawableRes icon: Int, hue: ToolHue, modifier: Modifier = Modifier) {
    val color = hue.color(Moddeck.colors.dark)
    Box(
        modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), null, Modifier.size(32.dp), tint = color)
    }
}

@Composable
fun Chevron() = Icon(
    painterResource(R.drawable.ic_chevron_right), null,
    Modifier.size(18.dp), tint = Moddeck.colors.textMuted,
)

// ---- Text ----

/** What a status line means. */
enum class Tone { Normal, Warning, Error }

/** A tool's one-line status: muted, or with a warning icon and colour when it needs something. */
@Composable
fun StatusText(text: String, tone: Tone = Tone.Normal, modifier: Modifier = Modifier, mono: Boolean = false) {
    val c = Moddeck.colors
    val color = when (tone) {
        Tone.Normal -> c.textMuted
        Tone.Warning -> c.warning
        Tone.Error -> c.errorText
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (tone != Tone.Normal) {
            Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(14.dp), tint = color)
            Spacer(Modifier.width(5.dp))
        }
        Text(
            text,
            style = if (mono) Moddeck.type.mono else Moddeck.type.caption,
            color = color, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

/** True for status values that are machine values (addresses, hostnames), shown in mono. */
fun looksLikeValue(text: String): Boolean =
    Regex("""\d+\.\d+\.\d+\.\d+|:\d{2,5}\b|\b[a-z0-9-]+\.[a-z]{2,}\b""").containsMatchIn(text)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = Moddeck.type.caption, color = Moddeck.colors.textMuted)

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = Moddeck.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = Moddeck.colors.textBody)

// ---- Rows ----

/**
 * A row in a [Group]: optional leading slot, a title with an optional subtitle or [below]
 * slot, and a trailing slot. The row is clickable when [onClick] is set; a trailing switch
 * stays its own target.
 */
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val c = Moddeck.colors
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = Moddeck.type.heading.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium), color = c.text)
            if (subtitle != null) Text(subtitle, style = Moddeck.type.caption, color = c.textMuted)
            below?.invoke()
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

/** A row with a title, an optional line under it and a switch; the whole row toggles. */
@Composable
fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberHaptics()
    Row(
        modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = { haptics.tick(); onCheckedChange(it) })
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = Moddeck.type.body, color = Moddeck.colors.text)
            if (subtitle != null) Hint(subtitle)
        }
        Spacer(Modifier.width(12.dp))
        ModSwitch(checked, onCheckedChange = null)
    }
}

// ---- Controls ----

/**
 * The monochrome switch: on is a `text` track with a `ground` knob, off a `control` track
 * with a muted knob. Pass null for [onCheckedChange] when the row around it toggles.
 */
@Composable
fun ModSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    label: String? = null,
) {
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    val track by animateColorAsState(if (checked) c.text else c.control, fadeSpec(160), label = "track")
    val knob by animateColorAsState(if (checked) c.ground else c.textMuted, fadeSpec(160), label = "knob")
    val x by animateDpAsState(if (checked) 23.dp else 3.dp, touchSpec(), label = "x")
    val knobSize by animateDpAsState(if (checked) 22.dp else 18.dp, touchSpec(), label = "size")
    Box(
        modifier
            .then(
                if (onCheckedChange != null) Modifier
                    .size(56.dp, 44.dp)
                    .toggleable(checked, enabled = enabled, role = Role.Switch) { haptics.tick(); onCheckedChange(it) }
                    .let { if (label != null) it.semantics { contentDescription = label } else it }
                else Modifier,
            )
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(48.dp, 28.dp).clip(CircleShape).background(track)) {
            Box(
                Modifier
                    .offset { IntOffset((x + (22.dp - knobSize) / 2).roundToPx(), (3.dp + (22.dp - knobSize) / 2).roundToPx()) }
                    .size(knobSize)
                    .clip(CircleShape)
                    .background(knob),
            )
        }
    }
}

enum class ButtonKind { Primary, Secondary, Text, Destructive }

/** Buttons are verbs. One [ButtonKind.Primary] per screen. */
@Composable
fun ModButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.Primary,
    enabled: Boolean = true,
    @DrawableRes icon: Int? = null,
) {
    val c = Moddeck.colors
    val interaction = remember { MutableInteractionSource() }
    val (bg, fg, border) = when (kind) {
        ButtonKind.Primary -> Triple(c.text, c.ground, null)
        ButtonKind.Secondary -> Triple(Color.Transparent, c.text, BorderStroke(1.dp, c.control))
        ButtonKind.Text -> Triple(Color.Transparent, c.accentText, null)
        ButtonKind.Destructive -> Triple(Color.Transparent, c.errorText, BorderStroke(1.dp, c.error.copy(alpha = 0.5f)))
    }
    Row(
        modifier
            .pressScale(interaction)
            .heightIn(min = 44.dp)
            .clip(CircleShape)
            .background(bg)
            .let { if (border != null) it.border(border, CircleShape) else it }
            .clickable(interaction, indication = androidx.compose.material3.ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .padding(horizontal = if (kind == ButtonKind.Text) 12.dp else 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), null, Modifier.size(18.dp), tint = fg)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = Moddeck.type.button, color = fg, maxLines = 1)
    }
}

/** 2–4 short options; the selected one sits on a `control` pill that slides. */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    val index = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(c.surface)
            .border(1.dp, c.line, RoundedCornerShape(14.dp))
            .padding(4.dp),
    ) {
        val w = maxWidth / options.size
        val x by animateDpAsState(w * index, touchSpec(), label = "segment")
        Box(Modifier.offset { IntOffset(x.roundToPx(), 0) }.width(w).fillMaxHeight().clip(RoundedCornerShape(10.dp)).background(c.control))
        Row(Modifier.fillMaxWidth()) {
            options.forEach { option ->
                val on = option == selected
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .selectable(on, role = Role.RadioButton) { haptics.tick(); onSelect(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(option), style = Moddeck.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold),
                        color = if (on) c.text else c.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/** For 2–3 big choices. Selected has an accent border and tint. */
@Composable
fun OptionCard(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null,
) {
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    val border by animateColorAsState(if (selected) c.accent else c.line, fadeSpec(), label = "border")
    val bg by animateColorAsState(if (selected) c.accentTint else c.surface, fadeSpec(), label = "bg")
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(16.dp))
            .selectable(selected, role = Role.RadioButton) { haptics.tick(); onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        RadioDot(selected, Modifier.padding(top = 1.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f, fill = false), style = Moddeck.type.heading, color = c.text)
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Pill(badge)
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(subtitle, style = Moddeck.type.caption, color = c.textMuted)
        }
    }
}

/** A radio row; the selected one gets an accent ring and an `accentTint` background. */
@Composable
fun RadioRow(title: String, subtitle: String?, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    val c = Moddeck.colors
    val haptics = rememberHaptics()
    val bg by animateColorAsState(if (selected) c.accentTint else Color.Transparent, fadeSpec(), label = "bg")
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .selectable(selected, role = Role.RadioButton) { haptics.tick(); onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioDot(selected)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Moddeck.type.body, color = c.text)
            if (subtitle != null) Hint(subtitle)
        }
        trailing?.invoke()
    }
}

@Composable
private fun RadioDot(selected: Boolean, modifier: Modifier = Modifier) {
    val c = Moddeck.colors
    val fill by animateColorAsState(if (selected) c.accent else Color.Transparent, fadeSpec(160), label = "radio")
    Box(
        modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(fill)
            .border(2.dp, if (selected) c.accent else c.control, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(painterResource(R.drawable.ic_check), null, Modifier.size(13.dp), tint = Color.White)
    }
}

/** A small neutral pill: "Ready", "Added", "4 of 5 shown". */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = Moddeck.colors.textBody) {
    Text(
        text,
        modifier.clip(CircleShape).background(Moddeck.colors.raised).padding(horizontal = 10.dp, vertical = 4.dp),
        style = Moddeck.type.caption.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.Medium),
        color = color, maxLines = 1,
    )
}

/** Accent fill, white thumb. The value sits in mono to the right of the label. */
@Composable
fun ModSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    onDone: () -> Unit = {},
) {
    val c = Moddeck.colors
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FieldLabel(label, Modifier.weight(1f))
            Text(valueText, style = Moddeck.type.mono, color = c.text)
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onDone,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = c.text,
                activeTrackColor = c.accent,
                inactiveTrackColor = c.raised,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

/** An accent progress bar. */
@Composable
fun ProgressBar(progress: Float, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val c = Moddeck.colors
    val p by androidx.compose.animation.core.animateFloatAsState(progress.coerceIn(0f, 1f), fadeSpec(300), label = "progress")
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(c.raised)) {
        Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(CircleShape).background(c.accent))
    }
}

/** A warning or error with one action. */
@Composable
fun Banner(
    title: String,
    detail: String?,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Warning,
    action: String? = null,
    onAction: () -> Unit = {},
) {
    val c = Moddeck.colors
    val color = if (tone == Tone.Error) c.error else c.warning
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(color.copy(alpha = 0.08f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .let { if (action != null) it.clickable(onClick = onAction) else it }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_warning), null, Modifier.size(20.dp), tint = if (tone == Tone.Error) c.errorText else c.warning)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = Moddeck.type.body.copy(fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold), color = c.text)
            if (detail != null) Hint(detail)
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            Text(action, style = Moddeck.type.button, color = c.accentText)
        }
    }
}

/** Says what's missing and what to do about it. */
@Composable
fun EmptyState(@DrawableRes icon: Int, title: String, detail: String, modifier: Modifier = Modifier) {
    val c = Moddeck.colors
    Column(modifier.fillMaxWidth().padding(vertical = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(c.surface).border(1.dp, c.line, RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(painterResource(icon), null, Modifier.size(24.dp), tint = c.textMuted) }
        Spacer(Modifier.height(12.dp))
        Text(title, style = Moddeck.type.heading, color = c.text, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(detail, Modifier.widthIn(max = 280.dp), style = Moddeck.type.caption, color = c.textMuted, textAlign = TextAlign.Center)
    }
}

/** Colours for text fields: `surface` fill, `line` border, accent when focused. */
@Composable
fun fieldColors(): TextFieldColors {
    val c = Moddeck.colors
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = c.surface,
        unfocusedContainerColor = c.surface,
        focusedBorderColor = c.accent,
        unfocusedBorderColor = c.line,
        cursorColor = c.accent,
        focusedTextColor = c.text,
        unfocusedTextColor = c.text,
        focusedPlaceholderColor = c.textOff,
        unfocusedPlaceholderColor = c.textOff,
    )
}

val FieldShape = RoundedCornerShape(14.dp)
