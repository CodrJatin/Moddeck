package dev.moddeck.features.edgepanel

/**
 * The edge panel's colours: black and white only, whatever the app or system theme, so it
 * sits calmly over any app (DESIGN.md › Edge panel and overlays).
 */
object PanelInk {
    const val TRAY = 0xFF050506.toInt()
    const val TRAY_FROSTED = 0xB8050506.toInt()
    const val BORDER = 0xFF24262B.toInt()
    const val BORDER_FROSTED = 0x1FFFFFFF
    const val ON = 0xFFF5F5F5.toInt()
    const val OFF_GLYPH = 0xFF6B6E73.toInt()
    const val OFF_TRACK = 0xFF2B2D31.toInt()
    const val OFF_KNOB = 0xFF8C9096.toInt()
    const val TEXT = 0xFFF5F5F5.toInt()
    const val MUTED = 0xFF8C9096.toInt()
    const val CELL = 0xFF17181B.toInt()
    const val PRESSED = 0x24FFFFFF
}
