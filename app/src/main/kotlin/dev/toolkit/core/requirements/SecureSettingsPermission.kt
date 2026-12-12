package dev.toolkit.core.requirements

import dev.toolkit.ui.theme.Moddeck
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.toolkit.core.Requirement
import dev.toolkit.core.ui.CommandBlock

/**
 * WRITE_SECURE_SETTINGS lets the app change system settings such as Developer options.
 * Android only allows granting it over ADB. It is granted once and kept across reboots
 * and updates; uninstalling the app revokes it.
 */
object SecureSettingsPermission : Requirement() {
    override val id = "write_secure_settings"
    override val title = "Allow Moddeck to change system settings"

    override fun isMet(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
            PackageManager.PERMISSION_GRANTED

    fun grantCommand(context: Context): String =
        "adb shell pm grant ${context.packageName} ${Manifest.permission.WRITE_SECURE_SETTINGS}"

    @Composable
    override fun SetupContent(onChanged: () -> Unit) {
        val context = LocalContext.current
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Android only lets you grant this permission from a computer, and only once. " +
                    "It stays after reboots and app updates.",
                style = Moddeck.type.body,
                color = Moddeck.colors.textBody,
            )
            Text(
                "Turn on USB debugging, connect this phone to a computer and run:",
                style = Moddeck.type.body,
                color = Moddeck.colors.textBody,
            )
            CommandBlock(grantCommand(context))
        }
    }
}
