package dev.moddeck

import dev.moddeck.core.Feature
import dev.moddeck.features.developeroptions.DeveloperOptionsFeature
import dev.moddeck.features.edgepanel.EdgePanelFeature
import dev.moddeck.features.matiks.MatiksFeature
import dev.moddeck.features.privatedns.PrivateDnsFeature
import dev.moddeck.features.whatsapp.WhatsAppFeature
import dev.moddeck.features.wirelessdebugging.WirelessDebuggingFeature

/** Every feature in the app, in the order the home screen shows them. Add new ones here. */
object FeatureRegistry {
    val all: List<Feature> = listOf(
        DeveloperOptionsFeature,
        WirelessDebuggingFeature,
        MatiksFeature,
        EdgePanelFeature,
        PrivateDnsFeature,
        WhatsAppFeature,
    )

    fun forComponent(className: String): Feature? =
        all.firstOrNull { feature -> feature.components.any { it.name == className } }
}
