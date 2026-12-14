package dev.moddeck.features.developeroptions

import dev.moddeck.core.tile.ToggleTileService

class DeveloperOptionsTileService : ToggleTileService() {
    override val feature = DeveloperOptionsFeature
    override val watchedUris get() = listOf(DeveloperOptionsFeature.settingUri)

    override fun isOn() = DeveloperOptionsFeature.isOn(this)
    override fun setOn(on: Boolean) = DeveloperOptionsFeature.setOn(this, on)
}
