package dev.moddeck.core.pause

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.core.content.edit
import dev.moddeck.FeatureRegistry
import dev.moddeck.core.requirements.SecureSettingsPermission
import dev.moddeck.core.system.SecureSettings
import java.util.Collections
import java.util.WeakHashMap

/**
 * Turns all of Moddeck's accessibility services off and back on in one go.
 *
 * Google Pay and many banking apps refuse to pay while an app installed outside the Play Store
 * has an accessibility service on, so the user pauses Moddeck before paying and resumes after.
 * The services that were on are remembered, so resuming brings back only those.
 *
 * With WRITE_SECURE_SETTINGS both directions write the system setting. Without it, pausing asks
 * each running service to switch itself off, and resuming has to go through Accessibility settings,
 * because Android doesn't let an app turn its own accessibility service on.
 */
object AccessibilityPause {
    private const val KEY = "paused"

    private fun prefs(context: Context) = context.getSharedPreferences("accessibility_pause", Context.MODE_PRIVATE)

    /** Changes to this refresh anything showing the pause. */
    val settingUri: Uri get() = Settings.Secure.getUriFor(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)

    private val live: MutableSet<AccessibilityService> = Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))

    /** Every Moddeck accessibility service calls this from onServiceConnected, so a pause can reach it. */
    fun attach(service: AccessibilityService) { live += service }

    /** And this from onDestroy. */
    fun detach(service: AccessibilityService) { live -= service }

    /** Every accessibility service Moddeck declares, whether its tool is on or not. */
    fun services(context: Context): List<ComponentName> =
        FeatureRegistry.all.flatMap { it.components }
            .filter { AccessibilityService::class.java.isAssignableFrom(it) }
            .distinct()
            .map { ComponentName(context, it) }

    private fun enabled(context: Context): List<ComponentName> =
        SecureSettings.getSecureString(context, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')
            ?.mapNotNull { ComponentName.unflattenFromString(it) }
            .orEmpty()

    /** Moddeck's services that are on right now. */
    fun running(context: Context): List<ComponentName> {
        val on = enabled(context)
        return services(context).filter { it in on }
    }

    /**
     * The services the last pause turned off that are still off. Empty when nothing is paused;
     * a pause ends by itself once the user has turned them all back on, however they did it.
     */
    fun paused(context: Context): Set<ComponentName> {
        val saved = prefs(context).getStringSet(KEY, null).orEmpty()
        if (saved.isEmpty()) return emptySet()
        val on = enabled(context)
        val off = saved.mapNotNull { ComponentName.unflattenFromString(it) }.filterNot { it in on }.toSet()
        if (off.isEmpty()) prefs(context).edit { remove(KEY) }
        return off
    }

    fun isPaused(context: Context): Boolean = paused(context).isNotEmpty()

    /** Whether [resume] can turn the services back on without the user's help. */
    fun canResumeDirectly(context: Context): Boolean = SecureSettingsPermission.isMet(context)

    /** Turns off every Moddeck service that's on. Returns false if Android refused. */
    fun pause(context: Context): Boolean {
        val on = running(context)
        if (on.isEmpty()) return true
        // Add to an earlier pause rather than replace it, so a second pause can't forget services.
        val saved = prefs(context).getStringSet(KEY, null).orEmpty() + on.map { it.flattenToString() }
        prefs(context).edit { putStringSet(KEY, saved) }
        if (SecureSettingsPermission.isMet(context)) {
            val rest = enabled(context).filterNot { it in on }
            return SecureSettings.putSecureString(
                context,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
                rest.joinToString(":") { it.flattenToString() },
            )
        }
        synchronized(live) { live.toList() }.forEach { it.disableSelf() }
        return running(context).isEmpty()
    }

    /**
     * Turns the paused services back on. Returns false when it can't (no WRITE_SECURE_SETTINGS,
     * or Android refused); the caller then sends the user to Accessibility settings.
     */
    fun resume(context: Context): Boolean {
        val off = paused(context)
        if (off.isEmpty()) return true
        if (!SecureSettingsPermission.isMet(context)) return false
        val all = (enabled(context) + off).distinct()
        val ok = SecureSettings.putSecureString(
            context,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            all.joinToString(":") { it.flattenToString() },
        )
        if (!ok) return false
        SecureSettings.putSecureString(context, Settings.Secure.ACCESSIBILITY_ENABLED, "1")
        prefs(context).edit { remove(KEY) }
        return true
    }

    /**
     * 1.0.1 and older kept their code under dev.toolkit, so Android remembers their services by
     * those names and no longer finds them. Rewrites the names, once, when Moddeck is allowed to.
     */
    fun migrateOldNames(context: Context) {
        if (!SecureSettingsPermission.isMet(context)) return
        val key = Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        val value = SecureSettings.getSecureString(context, key) ?: return
        val old = "${context.packageName}/dev.toolkit."
        if (old !in value) return
        SecureSettings.putSecureString(context, key, value.replace(old, "${context.packageName}/dev.moddeck."))
    }
}
