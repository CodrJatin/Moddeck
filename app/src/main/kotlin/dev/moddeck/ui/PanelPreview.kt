package dev.moddeck.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moddeck.features.edgepanel.PanelConfig
import dev.moddeck.features.edgepanel.PanelSwitch
import dev.moddeck.ui.theme.BodyFont

/** The edge panel's black-and-white tokens (DESIGN.md › Edge panel and overlays). */
object PanelInk {
    val tray = Color(0xFF050506)
    val border = Color(0xFF24262B)
    val on = Color(0xFFF5F5F5)
    val offGlyph = Color(0xFF6B6E73)
    val offTrack = Color(0xFF2B2D31)
    val offKnob = Color(0xFF8C9096)
    val text = Color(0xFFF5F5F5)
    val muted = Color(0xFF8C9096)
    val cell = Color(0xFF17181B)
}

/** One switch as the preview shows it. */
data class PreviewItem(val switch: PanelSwitch, val on: Boolean, val status: String)

/**
 * A scaled-down picture of the edge panel over a pretend app, drawn from [config] exactly as
 * the real panel reads it. Tapping a row calls [onToggle] when it's set.
 */
@Composable
fun PanelPreview(
    config: PanelConfig,
    items: List<PreviewItem>,
    open: Boolean,
    modifier: Modifier = Modifier,
    height: Dp = 250.dp,
    onToggle: ((PanelSwitch) -> Unit)? = null,
    onHandle: (() -> Unit)? = null,
) {
    val k = height.value / 400f  // The stage is a phone screen about 400 dp tall, scaled down.
    val s = config.size.scale
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF0E1014))
            .border(1.dp, Color(0xFF1F242B), RoundedCornerShape(22.dp)),
    ) {
        // A pretend app underneath.
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.width(110.dp).height(10.dp).clip(CircleShape).background(Color(0xFF1E242C)))
            repeat(4) { i ->
                Box(
                    Modifier
                        .padding(start = if (i % 2 == 1) 60.dp else 0.dp)
                        .width(if (i % 2 == 1) 150.dp else 190.dp)
                        .height(30.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF161B21)),
                )
            }
        }
        val scrim by animateFloatAsState(if (open) 0.45f else 0f, fadeSpec(), label = "scrim")
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha = scrim)))

        val stageW = maxWidth
        val stageH = maxHeight
        // Handle.
        val len = (config.handleLength * k * 1.6f).dp
        val thick = (config.handleThickness * k * 1.4f).coerceAtLeast(3f).dp
        val handleTop = ((stageH - len) * config.y.coerceIn(0f, 1f))
        val handleX = if (config.left) 3.dp else stageW - thick - 3.dp
        val hy by animateDpAsState(handleTop, touchSpec(), label = "hy")
        val hx by animateDpAsState(handleX, touchSpec(), label = "hx")
        val handleAlpha by animateFloatAsState(if (open) 0f else config.handleOpacity, fadeSpec(), label = "ha")
        Box(
            Modifier
                .offset { IntOffset((hx - 10.dp).roundToPx(), hy.roundToPx()) }
                .size(thick + 20.dp, len)
                .let { if (onHandle != null) it.clickable(onClick = onHandle) else it },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(thick, len)
                    .graphicsLayer { alpha = handleAlpha }
                    .clip(CircleShape)
                    .background(Color(config.handleColor.argb))
                    .let {
                        if (config.handleColor == PanelConfig.HandleColor.Black) it.border(1.dp, Color.White.copy(alpha = 0.75f), CircleShape) else it
                    },
            )
        }

        // Tray.
        val trayProgress by animateFloatAsState(if (open) 1f else 0f, touchSpec(), label = "tray")
        val trayWidth = when (config.layout) {
            PanelConfig.Layout.List -> (192 * s).dp
            PanelConfig.Layout.Grid -> ((if (config.columns == 3) 64 else 76) * config.columns * s + 12).dp
            PanelConfig.Layout.Rail -> (54 * s).dp
        }.coerceAtMost(stageW - 40.dp)
        val estimatedH = estimateTrayHeight(config, items.size)
        val trayTop = (hy + len / 2 - estimatedH / 2).coerceIn(10.dp, (stageH - estimatedH - 10.dp).coerceAtLeast(10.dp))
        val trayX = if (config.left) 12.dp else stageW - trayWidth - 12.dp
        val frosted = config.material == PanelConfig.Material.Frosted
        Column(
            Modifier
                .offset(x = trayX, y = trayTop)
                .width(trayWidth)
                .graphicsLayer {
                    alpha = trayProgress.coerceIn(0f, 1f)
                    val sc = 0.88f + 0.12f * trayProgress
                    scaleX = sc; scaleY = sc
                    translationX = (1 - trayProgress) * 26.dp.toPx() * if (config.left) -1 else 1
                    transformOrigin = TransformOrigin(if (config.left) 0f else 1f, 0.5f)
                }
                .clip(RoundedCornerShape(18.dp))
                .background(if (frosted) PanelInk.tray.copy(alpha = 0.72f) else PanelInk.tray)
                .border(1.dp, if (frosted) Color.White.copy(alpha = 0.12f) else PanelInk.border, RoundedCornerShape(18.dp))
                .padding(6.dp),
        ) {
            if (config.layout != PanelConfig.Layout.Rail) {
                Row(Modifier.padding(start = 6.dp, end = 4.dp, top = 2.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Logo(size = 14.dp, mono = true)
                    Spacer(Modifier.width(6.dp))
                    Text("moddeck", Modifier.weight(1f), style = ink(11f, FontWeight.SemiBold), color = PanelInk.text)
                }
            }
            if (items.isEmpty()) {
                Text("Nothing to show", Modifier.padding(8.dp), style = ink(11f), color = PanelInk.muted)
            }
            when (config.layout) {
                PanelConfig.Layout.List -> items.forEach { ListItem(it, config, onToggle) }
                PanelConfig.Layout.Grid -> items.chunked(config.columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        row.forEach { GridItem(it, config, Modifier.weight(1f), onToggle) }
                        repeat(config.columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                PanelConfig.Layout.Rail -> items.forEach { RailItem(it, config, onToggle) }
            }
        }
    }
}

private fun estimateTrayHeight(config: PanelConfig, n: Int): Dp {
    val s = config.size.scale
    return when (config.layout) {
        PanelConfig.Layout.List -> (30 + n * (if (config.statusLine) 40 else 32) * s + 12).dp
        PanelConfig.Layout.Grid -> (30 + ((n + config.columns - 1) / config.columns) * 60 * s + 12).dp
        PanelConfig.Layout.Rail -> (n * 46 * s + 12).dp
    }
}

private fun ink(size: Float, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = BodyFont, fontSize = size.sp, lineHeight = (size + 4).sp, fontWeight = weight)

@Composable
private fun ListItem(item: PreviewItem, config: PanelConfig, onToggle: ((PanelSwitch) -> Unit)?) {
    val s = config.size.scale
    Row(
        Modifier
            .fillMaxWidth()
            .height(((if (config.statusLine) 40 else 32) * s).dp)
            .clip(RoundedCornerShape(11.dp))
            .let { if (onToggle != null) it.clickable(role = Role.Switch) { onToggle(item.switch) } else it }
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(item.switch.icon), null, Modifier.size((17 * s).dp), tint = if (item.on) PanelInk.on else PanelInk.offGlyph)
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(item.switch.title, style = ink(11.5f * s, FontWeight.Medium), color = PanelInk.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (config.statusLine) {
                Text(item.status, style = ink(9.5f * s), color = PanelInk.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.width(6.dp))
        MiniToggle(item.on, s)
    }
}

@Composable
private fun MiniToggle(on: Boolean, s: Float) {
    val x by animateDpAsState(if (on) (11 * s).dp else 2.dp, touchSpec(), label = "mini")
    Box(
        Modifier
            .size((26 * s).dp, (15 * s).dp)
            .clip(CircleShape)
            .background(if (on) PanelInk.on else PanelInk.offTrack),
    ) {
        Box(
            Modifier
                .offset { IntOffset(x.roundToPx(), ((15 * s - 11 * s) / 2).dp.roundToPx()) }
                .size((11 * s).dp)
                .clip(CircleShape)
                .background(if (on) PanelInk.tray else PanelInk.offKnob),
        )
    }
}

@Composable
private fun GridItem(item: PreviewItem, config: PanelConfig, modifier: Modifier, onToggle: ((PanelSwitch) -> Unit)?) {
    val s = config.size.scale
    Column(
        modifier
            .height((56 * s).dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (item.on) PanelInk.on else PanelInk.cell)
            .let { if (onToggle != null) it.clickable(role = Role.Switch) { onToggle(item.switch) } else it },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(item.switch.icon), item.switch.title, Modifier.size((18 * s).dp), tint = if (item.on) PanelInk.tray else PanelInk.offKnob)
        Spacer(Modifier.height(3.dp))
        Text(item.switch.shortTitle, style = ink(10f * s, FontWeight.Medium), color = if (item.on) PanelInk.tray else PanelInk.muted, maxLines = 1)
    }
}

@Composable
private fun RailItem(item: PreviewItem, config: PanelConfig, onToggle: ((PanelSwitch) -> Unit)?) {
    val d = (40 * config.size.scale).dp
    Box(
        Modifier
            .padding(vertical = 3.dp)
            .size(d)
            .clip(CircleShape)
            .background(if (item.on) PanelInk.on else PanelInk.cell)
            .let { if (onToggle != null) it.clickable(role = Role.Switch) { onToggle(item.switch) } else it },
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(item.switch.icon), item.switch.title, Modifier.size(d * 0.45f), tint = if (item.on) PanelInk.tray else PanelInk.offKnob)
    }
}
