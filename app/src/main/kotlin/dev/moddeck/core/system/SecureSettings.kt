package dev.moddeck.core.system

import android.content.Context
import android.net.Uri
import android.provider.Settings
import android.util.Log

/**
 * Reads and writes `Settings.Global`. Writing needs WRITE_SECURE_SETTINGS
 * (see [dev.moddeck.core.requirements.SecureSettingsPermission]).
 */
object SecureSettings {
    /** Hidden Settings.Global key for wireless debugging (Android 11+). */
    const val ADB_WIFI_ENABLED = "adb_wifi_enabled"

    fun getGlobalInt(context: Context, key: String, default: Int = 0): Int =
        Settings.Global.getInt(context.contentResolver, key, default)

    /** Returns false if the write was refused (usually: permission not granted). */
    fun putGlobalInt(context: Context, key: String, value: Int): Boolean = try {
        Settings.Global.putInt(context.contentResolver, key, value)
    } catch (e: SecurityException) {
        Log.w("SecureSettings", "Not allowed to write $key", e)
        false
    }

    fun globalUri(key: String): Uri = Settings.Global.getUriFor(key)

    fun getGlobalString(context: Context, key: String): String? =
        Settings.Global.getString(context.contentResolver, key)

    /** Returns false if the write was refused (usually: permission not granted). */
    fun putGlobalString(context: Context, key: String, value: String): Boolean = try {
        Settings.Global.putString(context.contentResolver, key, value)
    } catch (e: SecurityException) {
        Log.w("SecureSettings", "Not allowed to write $key", e)
        false
    }

    fun getSystemInt(context: Context, key: String, default: Int): Int =
        Settings.System.getInt(context.contentResolver, key, default)

    /**
     * Writes `Settings.System`. Normally that needs the "Modify system settings" permission,
     * but Android lets apps holding WRITE_SECURE_SETTINGS write it too.
     */
    fun putSystemInt(context: Context, key: String, value: Int): Boolean = try {
        Settings.System.putInt(context.contentResolver, key, value)
    } catch (e: SecurityException) {
        Log.w("SecureSettings", "Not allowed to write $key", e)
        false
    } catch (e: IllegalArgumentException) {
        Log.w("SecureSettings", "Not allowed to write $key", e)
        false
    }

    fun getSecureString(context: Context, key: String): String? =
        Settings.Secure.getString(context.contentResolver, key)

    /** Returns false if the write was refused (usually: permission not granted). */
    fun putSecureString(context: Context, key: String, value: String): Boolean = try {
        Settings.Secure.putString(context.contentResolver, key, value)
    } catch (e: SecurityException) {
        Log.w("SecureSettings", "Not allowed to write $key", e)
        false
    }
}
