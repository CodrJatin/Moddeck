package dev.moddeck.features.edgepanel

import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.ui.theme.ToolHue
import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.core.content.edit
import dev.moddeck.R
import dev.moddeck.core.Feature
import dev.moddeck.core.FeatureState
import dev.moddeck.core.requirements.AccessibilityServiceRequirement
import dev.moddeck.core.requirements.SecureSettingsPermission
import dev.moddeck.ui.SwitchRow
import dev.moddeck.features.developeroptions.DeveloperOptionsFeature
import dev.moddeck.features.matiks.MatiksFeature
import dev.moddeck.features.privatedns.PrivateDns
import dev.moddeck.features.privatedns.PrivateDnsFeature
import dev.moddeck.features.wirelessdebugging.WirelessDebuggingFeature

/** One on/off row in the edge panel's tray. [setOn] returns an error message, or null. */
class PanelSwitch(
    /** Stable id, used to remember whether the row is shown. */
    val key: String,
    val title: String,
    @DrawableRes val icon: Int,
    /** The hue of the tool it belongs to, for the app's own screens. The panel itself is monochrome. */
    val hue: ToolHue,
    val isOn: (Context) -> Boolean,
    val setOn: (Context, Boolean) -> String?,
    val status: (Context) -> String,
    /** If set, tapping the title does this (e.g. the next DNS server) instead of toggling. */
    val onTitle: ((Context) -> String?)? = null,
    /** The feature this switch belongs to, if any. */
    val featureId: String? = null,
) {
    /** A one-word name for the grid and rail layouts. */
    val shortTitle: String get() = when (key) {
        "developer_options" -> "Dev"
        "wireless_debugging" -> "ADB"
        "private_dns" -> "DNS"
        "stay_awake" -> "Awake"
        "matiks_auto_solve" -> "Matiks"
        EdgePanelFeature.ACCESSIBILITY -> "Access"
        else -> title.substringBefore(' ')
    }
}

object EdgePanelFeature : Feature() {
    const val PREF_LEFT = "handle_left"
    const val PREF_Y = "handle_y"
    /** The accessibility permission switch's key. It starts at the top of the tray. */
    const val ACCESSIBILITY = "accessibility"

    override val id = "edge_panel"
    override val title = "Edge panel"
    override val description =
        "A handle on the screen edge that slides out a tray of switches over any app."
    override val icon = R.drawable.ic_feature_edge_panel
    override val hue = ToolHue.Teal
    override val listedInTools = false
    override val requirements = listOf(
        SecureSettingsPermission,
        AccessibilityServiceRequirement(
            service = EdgePanelService::class.java,
            title = "Turn on the edge panel",
            explanation = "The panel is an accessibility service so it can draw over other apps. " +
                "It can't see what's on screen and receives no events from other apps.",
        ),
    )
    override val components = listOf<Class<*>>(EdgePanelService::class.java)

    /** Every switch the panel can offer. Ones for features that are switched off are left out. */
    fun availableSwitches(context: Context): List<PanelSwitch> = buildList {
        // Turning this off also turns off the panel itself (it's one of the services), so it
        // only ever switches off from here; it comes back on from the app or its tile.
        add(
            PanelSwitch(
                ACCESSIBILITY, "Accessibility permission", R.drawable.ic_accessibility, ToolHue.Orchid,
                isOn = { AccessibilityPause.running(it).isNotEmpty() },
                setOn = { ctx, on ->
                    when {
                        !on -> if (AccessibilityPause.pause(ctx)) null else "Couldn't turn them off"
                        AccessibilityPause.resume(ctx) -> null
                        else -> "Turn them back on in Moddeck"
                    }
                },
                status = {
                    val n = AccessibilityPause.running(it).size
                    if (n == 0) "Off" else "On · $n ${if (n == 1) "service" else "services"}"
                },
            ),
        )
        if (FeatureState.isEnabled(context, DeveloperOptionsFeature)) add(
            PanelSwitch(
                "developer_options", "Developer options", R.drawable.ic_tile_developer_options, ToolHue.Lime,
                DeveloperOptionsFeature::isOn, DeveloperOptionsFeature::setOn,
                status = { if (DeveloperOptionsFeature.isOn(it)) "Shown" else "Hidden" },
                featureId = DeveloperOptionsFeature.id,
            ),
        )
        if (FeatureState.isEnabled(context, WirelessDebuggingFeature)) add(
            PanelSwitch(
                "wireless_debugging", "Wireless debugging", R.drawable.ic_tile_wireless_debugging, ToolHue.Cyan,
                WirelessDebuggingFeature::isOn, WirelessDebuggingFeature::setOn, WirelessDebuggingFeature::status,
                featureId = WirelessDebuggingFeature.id,
            ),
        )
        if (FeatureState.isEnabled(context, PrivateDnsFeature)) add(
            PanelSwitch(
                "private_dns", "Private DNS", R.drawable.ic_private_dns, ToolHue.Violet,
                PrivateDns::isOn, PrivateDns::setOn, PrivateDns::status, PrivateDns::next,
                featureId = PrivateDnsFeature.id,
            ),
        )
        add(
            PanelSwitch(
                "stay_awake", "Stay awake", R.drawable.ic_stay_awake, ToolHue.Sand,
                StayAwake::isOn, StayAwake::setOn, StayAwake::status,
            ),
        )
        if (FeatureState.isEnabled(context, MatiksFeature)) add(
            PanelSwitch(
                "matiks_auto_solve", "Matiks auto solve", R.drawable.ic_feature_matiks, ToolHue.Pink,
                MatiksFeature::isAutoSolve, { ctx, on -> MatiksFeature.setAutoSolve(ctx, on); null },
                status = { if (MatiksFeature.isAutoSolve(it)) "Solutions show right away" else "Tap Solve to show" },
                featureId = MatiksFeature.id,
            ),
        )
    }

    /** The switches the tray shows: available ones the user hasn't hidden, in their order. */
    fun switches(context: Context): List<PanelSwitch> = PanelConfig.read(context).shown(availableSwitches(context))

    override fun status(context: Context) =
        if (EdgePanelService.running) "Running" else "Not running"
}
