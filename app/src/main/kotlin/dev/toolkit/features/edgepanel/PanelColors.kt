package dev.toolkit.features.edgepanel

import android.content.Context
import android.content.res.Configuration
import android.os.Build

/**
 * The panel's colours: the phone's own Material You palette (Android 12+), the same one the
 * app uses, in light or dark to match the system. Older phones get a fixed neutral palette.
 */
class PanelColors(
    val surface: Int,
    val surfaceHigh: Int,
    val onSurface: Int,
    val onSurfaceVariant: Int,
    val primary: Int,
    val onPrimary: Int,
    val primaryContainer: Int,
    val onPrimaryContainer: Int,
    val outline: Int,
    val error: Int,
) {
    companion object {
        fun from(context: Context): PanelColors {
            val dark = context.resources.configuration.uiMode and
                Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return if (dark) FALLBACK_DARK else FALLBACK_LIGHT
            fun c(id: Int) = context.getColor(id)
            return if (dark) PanelColors(
                surface = c(android.R.color.system_neutral1_900),
                surfaceHigh = c(android.R.color.system_neutral1_800),
                onSurface = c(android.R.color.system_neutral1_100),
                onSurfaceVariant = c(android.R.color.system_neutral2_200),
                primary = c(android.R.color.system_accent1_200),
                onPrimary = c(android.R.color.system_accent1_800),
                primaryContainer = c(android.R.color.system_accent1_700),
                onPrimaryContainer = c(android.R.color.system_accent1_100),
                outline = c(android.R.color.system_neutral2_400),
                error = 0xFFF2B8B5.toInt(),
            ) else PanelColors(
                surface = c(android.R.color.system_neutral1_50),
                surfaceHigh = c(android.R.color.system_neutral1_100),
                onSurface = c(android.R.color.system_neutral1_900),
                onSurfaceVariant = c(android.R.color.system_neutral2_700),
                primary = c(android.R.color.system_accent1_600),
                onPrimary = c(android.R.color.system_accent1_0),
                primaryContainer = c(android.R.color.system_accent1_100),
                onPrimaryContainer = c(android.R.color.system_accent1_900),
                outline = c(android.R.color.system_neutral2_500),
                error = 0xFFB3261E.toInt(),
            )
        }

        private val FALLBACK_DARK = PanelColors(
            surface = 0xFF1E1F22.toInt(), surfaceHigh = 0xFF2B2D31.toInt(),
            onSurface = 0xFFE3E3E6.toInt(), onSurfaceVariant = 0xFFC4C6CC.toInt(),
            primary = 0xFFA8C7FA.toInt(), onPrimary = 0xFF062E6F.toInt(),
            primaryContainer = 0xFF0842A0.toInt(), onPrimaryContainer = 0xFFD3E3FD.toInt(),
            outline = 0xFF8E9099.toInt(), error = 0xFFF2B8B5.toInt(),
        )
        private val FALLBACK_LIGHT = PanelColors(
            surface = 0xFFF0F1F4.toInt(), surfaceHigh = 0xFFE2E3E8.toInt(),
            onSurface = 0xFF1B1C1F.toInt(), onSurfaceVariant = 0xFF44474E.toInt(),
            primary = 0xFF0B57D0.toInt(), onPrimary = 0xFFFFFFFF.toInt(),
            primaryContainer = 0xFFD3E3FD.toInt(), onPrimaryContainer = 0xFF041E49.toInt(),
            outline = 0xFF74777F.toInt(), error = 0xFFB3261E.toInt(),
        )
    }
}
