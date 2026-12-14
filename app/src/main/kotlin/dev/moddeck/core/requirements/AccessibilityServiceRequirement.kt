package dev.moddeck.core.requirements

import dev.moddeck.ui.ButtonKind
import dev.moddeck.ui.Hint
import dev.moddeck.ui.ModButton
import dev.moddeck.ui.theme.Moddeck
import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moddeck.core.Requirement
import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.core.system.SecureSettings

/**
 * One of this app's accessibility services must be switched on.
 *
 * If Moddeck already holds WRITE_SECURE_SETTINGS it can switch the service on itself,
 * which also avoids Android's "restricted setting" block for sideloaded apps.
 */
class AccessibilityServiceRequirement(
    private val service: Class<out AccessibilityService>,
    override val title: String,
    private val explanation: String,
) : Requirement() {
    override val id = "accessibility:${service.name}"

    override fun equals(other: Any?) = other is AccessibilityServiceRequirement && other.id == id
    override fun hashCode() = id.hashCode()

    private fun component(context: Context) = ComponentName(context, service)

    private fun enabledServices(context: Context): List<ComponentName> =
        SecureSettings.getSecureString(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')
            ?.mapNotNull { ComponentName.unflattenFromString(it) }
            .orEmpty()

    /** A paused service counts as set up: it's off on purpose. */
    override fun isMet(context: Context): Boolean =
        component(context) in enabledServices(context) || component(context) in AccessibilityPause.paused(context)

    /** Switches the service on by writing the system setting. Needs WRITE_SECURE_SETTINGS. */
    fun enableDirectly(context: Context): Boolean {
        val all = (enabledServices(context) + component(context)).distinct()
        val ok = SecureSettings.putSecureString(
            context,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            all.joinToString(":") { it.flattenToString() },
        )
        if (ok) SecureSettings.putSecureString(context, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        return ok
    }

    @Composable
    override fun SetupContent(onChanged: () -> Unit) {
        val context = LocalContext.current
        val canWrite = SecureSettingsPermission.isMet(context)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(explanation, style = Moddeck.type.body, color = Moddeck.colors.textBody)
            if (!canWrite) {
                Hint(
                    "If Android says the setting is restricted: open Moddeck's App info, " +
                        "tap ⋮ and choose \"Allow restricted settings\".",
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canWrite) {
                    ModButton("Turn on", onClick = {
                        if (!enableDirectly(context)) {
                            Toast.makeText(context, "Couldn't turn it on", Toast.LENGTH_SHORT).show()
                        }
                        onChanged()
                    })
                }
                ModButton(
                    "Accessibility settings",
                    onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) },
                    kind = if (canWrite) ButtonKind.Text else ButtonKind.Secondary,
                )
            }
        }
    }
}
