package dev.toolkit.features.matiks

import android.content.Context
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.requirements.AccessibilityServiceRequirement

object MatiksFeature : Feature() {
    const val PACKAGE = "com.matiks.app"

    override val id = "matiks"
    override val title = "Matiks solver"
    override val description =
        "Shows puzzle solutions as an overlay on top of Matiks. Supports: Pipes, Tango, Wend, Flow, Queens, Sudoku, Zip, Patches, Flip."
    override val icon = R.drawable.ic_feature_matiks
    override val requirements = listOf(
        AccessibilityServiceRequirement(
            service = MatiksAccessibilityService::class.java,
            title = "Turn on the Matiks solver",
            explanation = "The reader is an accessibility service. It only receives events " +
                "from the Matiks app and can't see other apps.",
        ),
    )
    override val components = listOf<Class<*>>(MatiksAccessibilityService::class.java)

    override fun status(context: Context) =
        if (MatiksAccessibilityService.running) "Running · open Matiks to see the overlay" else "Not running"
}
