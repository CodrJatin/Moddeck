package dev.toolkit.features.edgepanel

import android.content.Context
import android.provider.Settings
import androidx.core.content.edit
import dev.toolkit.core.system.SecureSettings

/**
 * Private DNS (Settings > Network > Private DNS). On uses the hostname already saved in
 * the system's Private DNS screen, or "Automatic" if none was ever entered.
 */
object PrivateDns {
    // Hidden Settings.Global keys (Android 9+).
    private const val MODE = "private_dns_mode"
    private const val SPECIFIER = "private_dns_specifier"
    private const val MODE_OFF = "off"
    private const val MODE_AUTOMATIC = "opportunistic"
    private const val MODE_HOSTNAME = "hostname"

    /** The provider hostname, if one was ever set (the system keeps it while off). */
    fun hostname(context: Context): String? =
        SecureSettings.getGlobalString(context, SPECIFIER)?.trim()?.takeIf { it.isNotEmpty() }

    /** An unset mode means the system default, which is Automatic. */
    fun isOn(context: Context): Boolean =
        SecureSettings.getGlobalString(context, MODE) != MODE_OFF

    fun setOn(context: Context, on: Boolean): String? {
        val mode = when {
            !on -> MODE_OFF
            hostname(context) != null -> MODE_HOSTNAME
            else -> MODE_AUTOMATIC
        }
        return if (SecureSettings.putGlobalString(context, MODE, mode)) null else "Couldn't change Private DNS"
    }

    fun status(context: Context): String {
        val mode = SecureSettings.getGlobalString(context, MODE)
        return when {
            mode == MODE_OFF -> "Off"
            mode == MODE_HOSTNAME -> hostname(context) ?: "On"
            else -> "Automatic"
        }
    }
}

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
