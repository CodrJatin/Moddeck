package dev.moddeck.ui

import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.moddeck.R
import dev.moddeck.core.pause.AccessibilityPause
import dev.moddeck.core.pause.AccessibilityTileService
import dev.moddeck.core.tile.TileState

/**
 * Accessibility permission, on the Tools tab: one switch for all of Moddeck's accessibility
 * services. Google Pay and banking apps refuse to pay while they're on, so the user turns them
 * off to pay and back on after. See [AccessibilityPause].
 */
@Composable
fun AccessibilityCard(refresh: Int, onChanged: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val paused = remember(refresh) { AccessibilityPause.paused(context) }
    val running = remember(refresh) { AccessibilityPause.running(context) }
    val direct = remember(refresh) { AccessibilityPause.canResumeDirectly(context) }
    val canRequest = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    var version by remember { mutableIntStateOf(0) }
    val tileAdded = remember(refresh, version) { TileState.isAdded(context, AccessibilityTileService::class.java) }
    val on = running.isNotEmpty()

    Group(modifier) {
        val status = when {
            on -> "On · ${count(running.size)}"
            paused.isNotEmpty() -> "Off · ${count(paused.size)} paused"
            else -> "No services set up yet"
        }
        ListRow(
            title = "Accessibility permission",
            leading = { IconTile(R.drawable.ic_accessibility, on = on) },
            below = { StatusText(status) },
            trailing = {
                ModSwitch(
                    on,
                    label = "Accessibility permission",
                    enabled = on || paused.isNotEmpty(),
                    onCheckedChange = { turnOn ->
                        setAccessibility(context, turnOn)
                        onChanged()
                    },
                )
            },
        )
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Hint(
                "Google Pay and many banking apps won't pay while Moddeck's accessibility services are on. " +
                    "Turn this off, pay, then turn it back on. If the app still refuses, close it and open it again.",
            )
            if (!direct) {
                Hint("Without permission to change system settings, turning it back on opens Accessibility settings, where you switch them on yourself.")
            }
        }
        GroupDivider(inset = 72.dp)
        ListRow(
            title = "Quick Settings tile",
            subtitle = if (tileAdded) "Switch it from the shade, right before you pay" else "Switch it from the shade without opening Moddeck",
            leading = { IconTile(R.drawable.ic_accessibility, on = tileAdded) },
            trailing = when {
                tileAdded -> { { Pill("Added") } }
                canRequest -> { { ModButton("Add tile", onClick = { requestAddTile(context, AccessibilityTileService::class.java, R.drawable.ic_accessibility) { version++ } }, kind = ButtonKind.Secondary) } }
                else -> null
            },
        )
    }
}

/** Turns Moddeck's services on or off, sending the user to Accessibility settings when it can't turn them on itself. */
private fun setAccessibility(context: Context, on: Boolean) {
    if (!on) {
        if (!AccessibilityPause.pause(context)) {
            Toast.makeText(context, "Couldn't turn them off. Use Accessibility settings.", Toast.LENGTH_SHORT).show()
        }
    } else if (!AccessibilityPause.resume(context)) {
        Toast.makeText(context, "Turn Moddeck's services back on here", Toast.LENGTH_LONG).show()
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }
}

private fun count(n: Int) = if (n == 1) "1 service" else "$n services"
