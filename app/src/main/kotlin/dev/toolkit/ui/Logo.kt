package dev.toolkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.toolkit.ui.theme.Moddeck

/**
 * The Moddeck mark: two stacked cards, the front one carrying the edge-panel handle. Cobalt
 * squircle in the app; [mono] draws it black and white for the edge panel and overlays.
 */
@Composable
fun Logo(size: Dp = 34.dp, modifier: Modifier = Modifier, mono: Boolean = false) {
    val accent = Moddeck.colors.accent
    Canvas(modifier.size(size)) {
        val k = this.size.width / 34f
        val bg = if (mono) Color(0xFFF5F5F5) else accent
        val card = if (mono) Color(0xFF050506) else Color.White
        drawRoundRect(bg, cornerRadius = CornerRadius(10f * k))
        card(7.5f, 7f, k, card.copy(alpha = 0.35f))
        card(11.5f, 10.5f, k, card)
        drawRoundRect(bg, Offset(21.6f * k, 14.5f * k), Size(2.6f * k, 9f * k), CornerRadius(1.3f * k))
    }
}

private fun DrawScope.card(x: Float, y: Float, k: Float, color: Color) =
    drawRoundRect(color, Offset(x * k, y * k), Size(15f * k, 17f * k), CornerRadius(4f * k))
