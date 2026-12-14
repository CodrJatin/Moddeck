package dev.moddeck

import android.app.Application
import dev.moddeck.core.FeatureState
import dev.moddeck.core.pause.AccessibilityPause

class ModdeckApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        FeatureState.syncAll(this)
        AccessibilityPause.migrateOldNames(this)
    }
}
