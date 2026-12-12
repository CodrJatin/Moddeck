package dev.toolkit.features.edgepanel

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
import dev.toolkit.R
import dev.toolkit.core.Feature
import dev.toolkit.core.FeatureState
import dev.toolkit.core.requirements.AccessibilityServiceRequirement
import dev.toolkit.core.requirements.SecureSettingsPermission
import dev.toolkit.core.ui.SwitchRow
import dev.toolkit.features.developeroptions.DeveloperOptionsFeature
import dev.toolkit.features.matiks.MatiksFeature
import dev.toolkit.features.privatedns.PrivateDns
import dev.toolkit.features.privatedns.PrivateDnsFeature
import dev.toolkit.features.wirelessdebugging.WirelessDebuggingFeature

/** One on/off row in the edge panel's tray. [setOn] returns an error message, or null. */
class PanelSwitch(
    /** Stable id, used to remember whether the row is shown. */
    val key: String,
    val title: String,
    @DrawableRes val icon: Int,
    val isOn: (Context) -> Boolean,
    val setOn: (Context, Boolean) -> String?,
    val status: (Context) -> String,
    /** If set, tapping the title does this (e.g. the next DNS server) instead of toggling. */
    val onTitle: ((Context) -> String?)? = null,
)

object EdgePanelFeature : Feature() {
    const val PREF_LEFT = "handle_left"
    const val PREF_Y = "handle_y"
    private fun hiddenKey(switch: PanelSwitch) = "hide_${switch.key}"

    override val id = "edge_panel"
    override val title = "Edge panel"
    override val description =
        "A handle on the screen edge that slides out a tray of switches over any app."
    override val icon = R.drawable.ic_feature_edge_panel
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
        if (FeatureState.isEnabled(context, DeveloperOptionsFeature)) add(
            PanelSwitch(
                "developer_options", "Developer options", R.drawable.ic_tile_developer_options,
                DeveloperOptionsFeature::isOn, DeveloperOptionsFeature::setOn,
                status = { if (DeveloperOptionsFeature.isOn(it)) "Shown" else "Hidden" },
            ),
        )
        if (FeatureState.isEnabled(context, WirelessDebuggingFeature)) add(
            PanelSwitch(
                "wireless_debugging", "Wireless debugging", R.drawable.ic_tile_wireless_debugging,
                WirelessDebuggingFeature::isOn, WirelessDebuggingFeature::setOn, WirelessDebuggingFeature::status,
            ),
        )
        if (FeatureState.isEnabled(context, PrivateDnsFeature)) add(
            PanelSwitch(
                "private_dns", "Private DNS", R.drawable.ic_private_dns,
                PrivateDns::isOn, PrivateDns::setOn, PrivateDns::status, PrivateDns::next,
            ),
        )
        add(
            PanelSwitch(
                "stay_awake", "Stay awake", R.drawable.ic_stay_awake,
                StayAwake::isOn, StayAwake::setOn, StayAwake::status,
            ),
        )
        if (FeatureState.isEnabled(context, MatiksFeature)) add(
            PanelSwitch(
                "matiks_auto_solve", "Matiks auto solve", R.drawable.ic_feature_matiks,
                MatiksFeature::isAutoSolve, { ctx, on -> MatiksFeature.setAutoSolve(ctx, on); null },
                status = { if (MatiksFeature.isAutoSolve(it)) "Solutions show right away" else "Tap Solve to show" },
            ),
        )
    }

    /** The switches the tray shows: available ones the user hasn't hidden. */
    fun switches(context: Context): List<PanelSwitch> =
        availableSwitches(context).filterNot { prefs(context).getBoolean(hiddenKey(it), false) }

    override fun status(context: Context) =
        if (EdgePanelService.running) "Running" else "Not running"

    /** The home screen's Edge panel section. */
    @Composable
    fun PanelSettings() {
        val context = LocalContext.current
        val prefs = prefs(context)
        var left by remember { mutableStateOf(prefs.getBoolean(PREF_LEFT, false)) }
        Column {
            Text(
                "Show in the panel",
                modifier = Modifier.padding(top = 4.dp, bottom = 4.dp),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            availableSwitches(context).forEach { switch ->
                var visible by remember(switch.key) { mutableStateOf(!prefs.getBoolean(hiddenKey(switch), false)) }
                SwitchRow(
                    title = switch.title,
                    subtitle = switch.status(context),
                    checked = visible,
                    onCheckedChange = {
                        visible = it
                        prefs.edit { putBoolean(hiddenKey(switch), !it) }
                    },
                )
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            SwitchRow(
                title = "Handle on the left",
                subtitle = "Otherwise it sits on the right edge. Drag it to move it up or down.",
                checked = left,
                onCheckedChange = {
                    left = it
                    prefs.edit { putBoolean(PREF_LEFT, it) }
                },
            )
            TextButton(onClick = { prefs.edit { remove(PREF_Y) } }) {
                Text("Reset handle position")
            }
        }
    }
}
