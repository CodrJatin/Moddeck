package dev.moddeck.features.edgepanel

import android.accessibilityservice.AccessibilityService
import android.content.res.Configuration
import android.view.accessibility.AccessibilityEvent
import dev.moddeck.core.pause.AccessibilityPause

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
        AccessibilityPause.attach(this)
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
        AccessibilityPause.detach(this)
        super.onDestroy()
    }
}
