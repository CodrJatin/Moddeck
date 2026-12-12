package dev.toolkit.features.privatedns

import dev.toolkit.core.tile.ToggleTileService

class PrivateDnsTileService : ToggleTileService() {
    override val feature = PrivateDnsFeature
    override val watchedUris get() = listOf(PrivateDns.modeUri, PrivateDns.hostUri)

    override fun isOn() = PrivateDns.isOn(this)
    override fun setOn(on: Boolean) = PrivateDns.setOn(this, on)

    /** The server's name, so the tile says which one is in use. */
    override fun subtitle(on: Boolean): CharSequence = PrivateDns.status(this)
}
