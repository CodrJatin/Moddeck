package dev.moddeck.features.privatedns

import dev.moddeck.core.tile.ToggleTileService

class PrivateDnsTileService : ToggleTileService() {
    override val feature = PrivateDnsFeature
    override val watchedUris get() = listOf(PrivateDns.modeUri, PrivateDns.hostUri)

    override fun isOn() = PrivateDns.isOn(this)
    override fun setOn(on: Boolean) = PrivateDns.setOn(this, on)

    /** Steps through the starred servers, then off. */
    override fun onTap() = PrivateDns.cycle(this)

    /** The server's name, so the tile says which one is in use. */
    override fun subtitle(on: Boolean): CharSequence = PrivateDns.status(this)
}
