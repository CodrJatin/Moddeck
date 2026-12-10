package dev.toolkit

import android.app.Application
import dev.toolkit.core.FeatureState

class ToolkitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        FeatureState.syncAll(this)
    }
}
