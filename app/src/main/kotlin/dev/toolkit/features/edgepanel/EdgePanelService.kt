package dev.toolkit.features.edgepanel

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent

/**
 * Hosts the [EdgePanel]. It is an accessibility service only because that lets it draw over
 * other apps without the "Display over other apps" permission. Its config
 * (res/xml/edge_panel_accessibility.xml) gives it no access to screen content and
 * limits its events to Moddeck itself, so it never sees other apps.
 */
class EdgePanelService : AccessibilityService() {
    companion object {
        @Volatile
        var running = false
            private set
    }

    private var panel: EdgePanel? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        running = true
        panel = EdgePanel(this).also { it.show() }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        panel?.onConfigurationChanged()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() {}

    override fun onDestroy() {
        panel?.remove()
        panel = null
        running = false
        super.onDestroy()
    }
}
