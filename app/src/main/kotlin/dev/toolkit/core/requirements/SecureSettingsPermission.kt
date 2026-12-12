package dev.toolkit.core.requirements

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.toolkit.core.Requirement
import dev.toolkit.core.adb.PairingNotification
import dev.toolkit.core.adb.SelfGrant
import dev.toolkit.core.ui.CommandBlock
import dev.toolkit.ui.Banner
import dev.toolkit.ui.ButtonKind
import dev.toolkit.ui.Hint
import dev.toolkit.ui.ModButton
import dev.toolkit.ui.ProgressBar
import dev.toolkit.ui.Tone
import dev.toolkit.ui.crossFade
import dev.toolkit.ui.rememberHaptics
import dev.toolkit.ui.theme.Moddeck
import androidx.compose.animation.AnimatedContent
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * WRITE_SECURE_SETTINGS lets the app change system settings such as Developer options.
 * Android only allows granting it over ADB. Moddeck can do that itself through the phone's
 * own Wireless debugging (see [SelfGrant]), or the user can run the command from a computer.
 * It is granted once and kept across reboots and updates; uninstalling the app revokes it.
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
        val state by SelfGrant.state.collectAsStateWithLifecycle()
        var showComputer by rememberSaveable { mutableStateOf(false) }
        val haptics = rememberHaptics()

        val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Without the notification there's nowhere to type the code; start anyway so the
            // steps show, and the warning below explains what's missing.
            SelfGrant.start(context)
        }

        LaunchedEffect(state) {
            when (state) {
                SelfGrant.State.Done -> { haptics.confirm(); onChanged() }
                is SelfGrant.State.Failed -> haptics.reject()
                else -> Unit
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "Android only gives this permission through ADB, once. Moddeck can do it on this " +
                    "phone over Wireless debugging, without a computer. It stays after reboots " +
                    "and app updates.",
                style = Moddeck.type.body,
                color = Moddeck.colors.textBody,
            )
            AnimatedContent(state, transitionSpec = crossFade(), contentKey = { it::class }, label = "selfGrant") { s ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (s) {
                        SelfGrant.State.Idle, SelfGrant.State.Done, is SelfGrant.State.Failed -> {
                            if (s is SelfGrant.State.Failed) {
                                Banner(
                                    title = s.problem.title,
                                    detail = listOfNotNull(s.problem.detail, s.extra).joinToString(" "),
                                    tone = Tone.Error,
                                )
                            }
                            ModButton(
                                if (s is SelfGrant.State.Failed) "Try again" else "Set up on this phone",
                                onClick = {
                                    if (PairingNotification.canAsk(context)) {
                                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        SelfGrant.start(context)
                                    }
                                },
                            )
                        }
                        SelfGrant.State.WaitingForCode -> WaitingSteps(context)
                        is SelfGrant.State.Working -> {
                            Text(s.step.label, style = Moddeck.type.caption, color = Moddeck.colors.textMuted)
                            ProgressBar((s.step.ordinal + 1f) / (SelfGrant.Step.entries.size + 1))
                        }
                    }
                }
            }
            ModButton(
                if (showComputer) "Hide the computer method" else "Use a computer instead",
                onClick = { showComputer = !showComputer },
                kind = ButtonKind.Text,
            )
            if (showComputer) {
                Text(
                    "Turn on USB debugging, connect this phone to a computer with ADB and run:",
                    style = Moddeck.type.body,
                    color = Moddeck.colors.textBody,
                )
                CommandBlock(grantCommand(context))
            }
        }
    }

    @Composable
    private fun WaitingSteps(context: Context) {
        if (!PairingNotification.canPost(context)) {
            Banner(
                title = "Notifications are off for Moddeck",
                detail = "You type the pairing code into a notification. Allow notifications, or use a computer.",
                tone = Tone.Warning,
                action = "Allow",
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
            )
        }
        val devOptionsOn = SelfGrant.areDeveloperOptionsOn(context)
        val steps = buildList {
            if (!devOptionsOn) add("Turn on Developer options: in About phone, tap Build number 7 times.")
            add("In Developer options, turn on Wireless debugging. Stay on Wi-Fi.")
            add("Tap Wireless debugging, then \"Pair device with pairing code\". Keep that dialog open.")
            add("Pull down the notifications and tap Enter code on Moddeck's notification. Type the 6 digits.")
        }
        steps.forEachIndexed { i, step -> SubStep(i + 1, step) }
        if (SelfGrant.isXiaomi()) {
            Hint("On Xiaomi phones, also turn on \"USB debugging (Security settings)\" in Developer options.")
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ModButton(
                if (devOptionsOn) "Open Wireless debugging" else "Open About phone",
                onClick = { openSettings(context, devOptionsOn) },
                kind = ButtonKind.Secondary,
            )
            ModButton("Stop", onClick = { SelfGrant.cancel(context) }, kind = ButtonKind.Text)
        }
    }

    @Composable
    private fun SubStep(n: Int, text: String) {
        Row {
            Text(
                "$n.",
                Modifier.width(20.dp),
                style = Moddeck.type.body.copy(fontWeight = FontWeight.SemiBold),
                color = Moddeck.colors.textMuted,
            )
            Text(text, Modifier.padding(start = 4.dp), style = Moddeck.type.body, color = Moddeck.colors.textBody)
        }
    }

    private fun openSettings(context: Context, devOptionsOn: Boolean) {
        val intent = if (devOptionsOn) {
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
                // Scrolls to and highlights the Wireless debugging row on most phones.
                .putExtra(":settings:fragment_args_key", "toggle_adb_wireless")
        } else {
            Intent(Settings.ACTION_DEVICE_INFO_SETTINGS)
        }
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }
}
