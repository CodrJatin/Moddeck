package dev.moddeck.features.matiks

import android.content.ComponentName
import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.ui.theme.ToolHue
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.requirements.AccessibilityServiceRequirement

object MatiksFeature : Feature() {
    const val PACKAGE = "com.matiks.app"

    override val id = "matiks"
    override val title = "Matiks solver"
    override val description =
        "Shows puzzle solutions as an overlay on top of Matiks. Supports: Pipes, Tango, Wend, Flow, Queens, Sudoku, Zip, Patches, Flip."
    override val category = Category.Helpers
    override val icon = R.drawable.ic_feature_matiks
    override val hue = ToolHue.Pink
    override val requirements = listOf(
        AccessibilityServiceRequirement(
            service = MatiksAccessibilityService::class.java,
            title = "Turn on the Matiks solver",
            explanation = "The reader is an accessibility service. It only receives events " +
                "from the Matiks app and can't see other apps.",
        ),
    )
    override val components = listOf<Class<*>>(MatiksAccessibilityService::class.java)

    private const val PREF_AUTO_SOLVE = "auto_solve"
    private fun solverPrefs(context: Context) = context.getSharedPreferences("matiks", Context.MODE_PRIVATE)

    /** Show solutions as soon as they're found; otherwise only after Solve is tapped. */
    fun isAutoSolve(context: Context) = solverPrefs(context).getBoolean(PREF_AUTO_SOLVE, true)

    fun setAutoSolve(context: Context, on: Boolean) =
        solverPrefs(context).edit { putBoolean(PREF_AUTO_SOLVE, on) }

    /** Calls [onChange] whenever auto solve changes. Keep the returned listener referenced. */
    fun onAutoSolveChanged(context: Context, onChange: (Boolean) -> Unit) =
        SharedPreferences.OnSharedPreferenceChangeListener { prefs, key ->
            if (key == PREF_AUTO_SOLVE) onChange(prefs.getBoolean(PREF_AUTO_SOLVE, true))
        }.also { solverPrefs(context).registerOnSharedPreferenceChangeListener(it) }

    override fun status(context: Context) = when {
        MatiksAccessibilityService.running -> "Running · open Matiks to see the overlay"
        ComponentName(context, MatiksAccessibilityService::class.java) in AccessibilityPause.paused(context) -> "Paused"
        else -> "Not running"
    }
}
