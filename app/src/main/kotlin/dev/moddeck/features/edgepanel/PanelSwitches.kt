package dev.moddeck.features.edgepanel

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import dev.moddeck.core.system.SecureSettings

/**
 * Switches the screen timeout between the user's normal one and "never". The normal value
 * is remembered when switching to never, and put back when switching off.
 */
object StayAwake {
    private const val KEY = Settings.System.SCREEN_OFF_TIMEOUT
    private const val NEVER = Int.MAX_VALUE
    /** Anything this long counts as "never", whoever set it. */
    private const val NEVER_THRESHOLD = 24 * 60 * 60 * 1000
    private const val DEFAULT_MS = 60_000
    private const val PREF_NORMAL = "normal_screen_timeout"

    private fun current(context: Context) = SecureSettings.getSystemInt(context, KEY, DEFAULT_MS)

    fun isOn(context: Context): Boolean = current(context) >= NEVER_THRESHOLD

    fun normalTimeout(context: Context): Int =
        EdgePanelFeature.prefs(context).getInt(PREF_NORMAL, DEFAULT_MS)

    fun setOn(context: Context, on: Boolean): String? {
        if (on == isOn(context)) return null
        if (on) EdgePanelFeature.prefs(context).edit { putInt(PREF_NORMAL, current(context)) }
        val value = if (on) NEVER else normalTimeout(context)
        return if (SecureSettings.putSystemInt(context, KEY, value)) null else "Couldn't change the screen timeout"
    }

    fun status(context: Context): String =
        if (isOn(context)) "Screen stays on" else "Sleeps after ${formatDuration(current(context))}"

    private fun formatDuration(ms: Int): String {
        val s = ms / 1000
        return when {
            s < 60 -> "$s s"
            s % 60 == 0 && s < 3600 -> "${s / 60} min"
            s < 3600 -> "${s / 60} min ${s % 60} s"
            else -> "${s / 3600} h"
        }
    }
}
