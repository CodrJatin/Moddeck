package dev.moddeck.features.edgepanel

import android.content.Context
import androidx.core.content.edit

/**
 * How the edge panel looks and behaves, as chosen in the panel studio. Stored in the
 * feature's preferences; [EdgePanel] redraws whenever any of it changes.
 */
data class PanelConfig(
    val layout: Layout = Layout.List,
    val size: Size = Size.M,
    val columns: Int = 2,
    val material: Material = Material.Solid,
    val statusLine: Boolean = true,
    val left: Boolean = false,
    /** Where the handle sits, as a fraction of the screen height. */
    val y: Float = 0.35f,
    val handleLength: Int = 96,
    val handleThickness: Int = 6,
    val handleOpacity: Float = 0.8f,
    val handleColor: HandleColor = HandleColor.White,
    val openWith: OpenWith = OpenWith.Both,
    val longPress: LongPress = LongPress.OpenApp,
    val autoClose: Boolean = false,
    /** Switch keys in the order the user chose. Keys not listed go at the end. */
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet(),
) {
    enum class Layout(val label: String) { List("List"), Grid("Grid"), Rail("Rail") }

    enum class Size(val label: String, val scale: Float) { S("S", 0.88f), M("M", 1f), L("L", 1.12f) }

    enum class Material(val label: String) { Solid("Solid black"), Frosted("Frosted") }

    enum class HandleColor(val label: String, val argb: Int) {
        White("White", 0xFFF5F5F5.toInt()),
        Grey("Grey", 0xFF8C9096.toInt()),
        Black("Black", 0xFF050506.toInt()),
    }

    enum class OpenWith(val label: String) { Tap("Tap"), Swipe("Swipe in"), Both("Both") }

    enum class LongPress(val label: String) { OpenApp("Open Moddeck"), StayAwake("Stay awake"), Nothing("Nothing") }

    /**
     * [all] in the user's order, hidden ones included. Keys the order doesn't list go at the end,
     * except the accessibility permission switch, which starts at the top.
     */
    fun ordered(all: List<PanelSwitch>): List<PanelSwitch> {
        val rank = order.withIndex().associate { (i, key) -> key to i }
        return all.withIndex().sortedBy { (i, s) ->
            rank[s.key] ?: if (s.key == EdgePanelFeature.ACCESSIBILITY) -1 else order.size + i
        }.map { it.value }
    }

    /** What the tray shows: [all] in order, without the hidden ones. */
    fun shown(all: List<PanelSwitch>): List<PanelSwitch> = ordered(all).filterNot { it.key in hidden }

    companion object {
        private const val ORDER = "order"
        private const val HIDE = "hide_"

        fun read(context: Context): PanelConfig {
            val p = EdgePanelFeature.prefs(context)
            fun <E : Enum<E>> enum(key: String, values: Array<E>, default: E) =
                values.firstOrNull { it.name == p.getString(key, null) } ?: default
            val d = PanelConfig()
            return PanelConfig(
                layout = enum("layout", Layout.entries.toTypedArray(), d.layout),
                size = enum("size", Size.entries.toTypedArray(), d.size),
                columns = p.getInt("columns", d.columns),
                material = enum("material", Material.entries.toTypedArray(), d.material),
                statusLine = p.getBoolean("status_line", d.statusLine),
                left = p.getBoolean(EdgePanelFeature.PREF_LEFT, d.left),
                y = p.getFloat(EdgePanelFeature.PREF_Y, d.y),
                handleLength = p.getInt("handle_length", d.handleLength),
                handleThickness = p.getInt("handle_thickness", d.handleThickness),
                handleOpacity = p.getFloat("handle_opacity", d.handleOpacity),
                handleColor = enum("handle_color", HandleColor.entries.toTypedArray(), d.handleColor),
                openWith = enum("open_with", OpenWith.entries.toTypedArray(), d.openWith),
                longPress = enum("long_press", LongPress.entries.toTypedArray(), d.longPress),
                autoClose = p.getBoolean("auto_close", d.autoClose),
                order = p.getString(ORDER, null)?.split(',')?.filter { it.isNotBlank() } ?: emptyList(),
                hidden = p.all.keys.filter { it.startsWith(HIDE) && p.getBoolean(it, false) }.map { it.removePrefix(HIDE) }.toSet(),
            )
        }

        fun write(context: Context, c: PanelConfig) {
            EdgePanelFeature.prefs(context).edit {
                putString("layout", c.layout.name)
                putString("size", c.size.name)
                putInt("columns", c.columns)
                putString("material", c.material.name)
                putBoolean("status_line", c.statusLine)
                putBoolean(EdgePanelFeature.PREF_LEFT, c.left)
                putFloat(EdgePanelFeature.PREF_Y, c.y)
                putInt("handle_length", c.handleLength)
                putInt("handle_thickness", c.handleThickness)
                putFloat("handle_opacity", c.handleOpacity)
                putString("handle_color", c.handleColor.name)
                putString("open_with", c.openWith.name)
                putString("long_press", c.longPress.name)
                putBoolean("auto_close", c.autoClose)
                remove("hide_fullscreen") // An old option that couldn't work; see EdgePanel.
                putString(ORDER, c.order.joinToString(","))
                EdgePanelFeature.prefs(context).all.keys.filter { it.startsWith(HIDE) }.forEach { remove(it) }
                c.hidden.forEach { putBoolean(HIDE + it, true) }
            }
        }

        /** Handle settings back to how they started. */
        fun resetHandle(c: PanelConfig): PanelConfig {
            val d = PanelConfig()
            return c.copy(
                y = d.y, handleLength = d.handleLength, handleThickness = d.handleThickness,
                handleOpacity = d.handleOpacity, handleColor = d.handleColor,
            )
        }
    }
}
