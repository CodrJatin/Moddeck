package dev.toolkit

import dev.toolkit.core.Feature
import dev.toolkit.features.developeroptions.DeveloperOptionsFeature
import dev.toolkit.features.edgepanel.EdgePanelFeature
import dev.toolkit.features.matiks.MatiksFeature
import dev.toolkit.features.privatedns.PrivateDnsFeature
import dev.toolkit.features.whatsapp.WhatsAppFeature
import dev.toolkit.features.wirelessdebugging.WirelessDebuggingFeature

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
