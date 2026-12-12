package dev.toolkit.core

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import dev.toolkit.ui.theme.ToolHue
import android.service.quicksettings.TileService
import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable

/**
 * One self-contained tool in the app.
 *
 * A feature owns its Android components (Quick Settings tiles, receivers, activities...),
 * declares what it needs to work ([requirements]) and can draw its own settings UI.
 * The app turns a feature's components on or off as a unit, so a feature you switch off
 * disappears from the system entirely (for example, its tile leaves the tile picker).
 *
 * To add a feature: create a package under `features/`, subclass this as an `object`,
 * declare its components in AndroidManifest.xml and list it in [dev.toolkit.FeatureRegistry].
 */
abstract class Feature {
    /** Stable id. Used as a preferences key, so don't rename it once shipped. */
    abstract val id: String
    abstract val title: String
    abstract val description: String
    @get:DrawableRes abstract val icon: Int

    /** The tool's colour, shown on its icon while it's on. New tools take the next free hue (DESIGN.md). */
    abstract val hue: ToolHue

    /** Whether the Tools tab lists it. The edge panel lives in Quick access instead. */
    open val listedInTools: Boolean = true

    /** Where the Tools screen lists it. */
    open val category: Category = Category.System

    enum class Category(val title: String) {
        /** Switches for Android itself: settings, debugging, the network. */
        System("System"),
        /** Tools that work on top of other apps. */
        Helpers("Screen helpers"),
    }

    /**
     * The edge panel switch ([dev.toolkit.features.edgepanel.PanelSwitch.key]) for the one thing
     * this tool turns on and off on the phone, such as Developer options being shown. The Tools
     * list and the tool's page use it as the tool's switch. Tools without one have no switch there.
     */
    open val switchKey: String? = null

    /** Things the user has to set up once before the feature can work. */
    open val requirements: List<Requirement> = emptyList()

    /** Quick Settings tiles this feature provides. The home screen offers an "Add tile" button for each. */
    open val tiles: List<Class<out TileService>> = emptyList()

    /** Every manifest component that should be enabled only while the feature is on. */
    open val components: List<Class<*>> get() = tiles

    /** Lowest Android version the feature works on. Older phones show it as unsupported. */
    open val minSdk: Int = Build.VERSION_CODES.R

    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= minSdk

    fun missingRequirements(context: Context): List<Requirement> =
        requirements.filterNot { it.isMet(context) }

    /** One line of live status for the home screen, e.g. "On · 192.168.1.4:40123". */
    open fun status(context: Context): String? = null

    /** The system screen this feature relates to. Long-pressing its tile opens it too. */
    open fun systemSettingsIntent(context: Context): Intent? = null

    /** Private storage for this feature's own options. */
    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences("feature_$id", Context.MODE_PRIVATE)

    /**
     * Set to true and override [SettingsContent] to show options on the feature's page. Call its
     * `onChanged` after a change that can affect the status or setup steps, so the page re-reads them.
     */
    open val hasSettings: Boolean = false

    /** Set to true when [SettingsContent] draws its own cards; otherwise the page puts it in one. */
    open val settingsInOwnCards: Boolean = false

    @Composable
    open fun SettingsContent(onChanged: () -> Unit) {}
}
