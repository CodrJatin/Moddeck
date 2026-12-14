package dev.moddeck.features.privatedns

import android.content.Context
import android.net.Uri
import androidx.core.content.edit
import dev.moddeck.core.system.SecureSettings

/** A DNS-over-TLS server Android can use as Private DNS. */
data class DnsProvider(
    val name: String,
    val host: String,
    /** What it filters, in a few words. Empty for ones the user added. */
    val about: String = "",
    val custom: Boolean = false,
    /** Older hostnames for the same server, so a phone set up with one still shows the name. */
    val aliases: List<String> = emptyList(),
) {
    fun matches(host: String?) = host != null && (host == this.host || host in aliases)
}

/**
 * Private DNS (Settings > Connections > More connection settings > Private DNS) and the
 * providers Moddeck offers for it.
 */
object PrivateDns {
    // Hidden Settings.Global keys (Android 9+).
    private const val MODE = "private_dns_mode"
    private const val SPECIFIER = "private_dns_specifier"
    private const val MODE_OFF = "off"
    private const val MODE_AUTOMATIC = "opportunistic"
    private const val MODE_HOSTNAME = "hostname"

    private const val PREF_CUSTOM = "custom_providers"
    private const val PREF_QUICK = "quick_switch"

    /** A short list of free servers, one per kind of blocking. All checked to resolve in December 2026. */
    val builtIn = listOf(
        DnsProvider("AdGuard", "dns.adguard-dns.com", "Blocks ads and trackers", aliases = listOf("dns.adguard.com")),
        DnsProvider("Mullvad", "base.dns.mullvad.net", "Blocks ads, trackers and malware; no logs"),
        DnsProvider("Quad9", "dns.quad9.net", "Blocks malware and phishing"),
        DnsProvider("AdGuard Family", "family.adguard-dns.com", "Also blocks adult sites; safe search", aliases = listOf("dns-family.adguard.com")),
        DnsProvider("Cloudflare", "one.one.one.one", "No blocking, usually the fastest", aliases = listOf("1dot1dot1dot1.cloudflare-dns.com")),
    )

    private val DEFAULT_QUICK = setOf("dns.adguard-dns.com", "one.one.one.one")

    val modeUri: Uri get() = SecureSettings.globalUri(MODE)
    val hostUri: Uri get() = SecureSettings.globalUri(SPECIFIER)

    private fun prefs(context: Context) = PrivateDnsFeature.prefs(context)

    // ---- Providers ----

    fun custom(context: Context): List<DnsProvider> =
        prefs(context).getString(PREF_CUSTOM, "").orEmpty().lines().mapNotNull { line ->
            val (name, host) = line.split('\t').takeIf { it.size == 2 } ?: return@mapNotNull null
            DnsProvider(name, host, custom = true)
        }

    fun providers(context: Context): List<DnsProvider> = builtIn + custom(context)

    /**
     * Adds a server. Returns null on success or what's wrong. Accepts the forms people
     * paste from provider sites, like "tls://host" or "https://host/dns-query".
     */
    fun addCustom(context: Context, name: String, input: String): String? {
        val host = cleanHost(input) ?: return "That isn't a hostname. It looks like dns.example.com"
        if (providers(context).any { it.matches(host) }) return "That server is already in the list"
        val label = name.trim().ifEmpty { host }.replace('\t', ' ').replace('\n', ' ')
        val lines = custom(context).map { "${it.name}\t${it.host}" } + "$label\t$host"
        prefs(context).edit { putString(PREF_CUSTOM, lines.joinToString("\n")) }
        return null
    }

    fun removeCustom(context: Context, host: String) {
        val lines = custom(context).filter { it.host != host }.map { "${it.name}\t${it.host}" }
        prefs(context).edit {
            putString(PREF_CUSTOM, lines.joinToString("\n"))
            putStringSet(PREF_QUICK, quickHosts(context) - host)
        }
    }

    private val HOST = Regex("^(?=.{1,253}$)([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{0,62}$")

    fun cleanHost(input: String): String? {
        val host = input.trim().lowercase()
            .substringAfter("://")
            .substringBefore('/')
            .substringBefore(':')
            .trimEnd('.')
        return host.takeIf { HOST.matches(it) }
    }

    /** Hosts the tile and the edge panel's name cycle through. */
    fun quickHosts(context: Context): Set<String> =
        prefs(context).getStringSet(PREF_QUICK, null) ?: DEFAULT_QUICK

    fun setQuick(context: Context, host: String, quick: Boolean) {
        val hosts = quickHosts(context).let { if (quick) it + host else it - host }
        prefs(context).edit { putStringSet(PREF_QUICK, hosts) }
    }

    // ---- System state ----

    /** The server the system has saved, if any. It keeps it while Private DNS is off. */
    fun hostname(context: Context): String? =
        SecureSettings.getGlobalString(context, SPECIFIER)?.trim()?.takeIf { it.isNotEmpty() }

    /** An unset mode means the system default, which is Automatic. */
    fun isOn(context: Context): Boolean =
        SecureSettings.getGlobalString(context, MODE) != MODE_OFF

    fun setOn(context: Context, on: Boolean): String? {
        val mode = when {
            !on -> MODE_OFF
            hostname(context) != null -> MODE_HOSTNAME
            else -> MODE_AUTOMATIC
        }
        return if (SecureSettings.putGlobalString(context, MODE, mode)) null else "Couldn't change Private DNS"
    }

    /** Switches to [host] and turns Private DNS on with it. */
    fun use(context: Context, host: String): String? {
        val ok = SecureSettings.putGlobalString(context, SPECIFIER, host) &&
            SecureSettings.putGlobalString(context, MODE, MODE_HOSTNAME)
        return if (ok) null else "Couldn't change Private DNS"
    }

    /** Moves to the next quick-switch server after the current one and turns it on. */
    fun next(context: Context): String? {
        val quick = quickHosts(context)
        val list = providers(context).filter { it.host in quick }
        if (list.isEmpty()) return "Pick servers to switch between in Moddeck"
        val current = list.indexOfFirst { it.matches(hostname(context)) }
        val target = list[(current + 1) % list.size]
        if (list.size == 1 && current == 0 && isOn(context)) return "Pick more servers to switch between in Moddeck"
        return use(context, target.host)
    }

    /**
     * The tile's tap: off, then each starred server in turn, then off again. From a server
     * that isn't starred (or Automatic) it goes to the first starred one. With nothing starred
     * it just turns Private DNS on and off.
     */
    fun cycle(context: Context): String? {
        val quick = quickHosts(context)
        val list = providers(context).filter { it.host in quick }
        if (list.isEmpty()) return setOn(context, !isOn(context))
        val on = isOn(context) && SecureSettings.getGlobalString(context, MODE) == MODE_HOSTNAME
        val current = if (on) list.indexOfFirst { it.matches(hostname(context)) } else -1
        return when {
            !isOn(context) -> use(context, list.first().host)
            current < 0 -> use(context, list.first().host)
            current == list.lastIndex -> setOn(context, false)
            else -> use(context, list[current + 1].host)
        }
    }

    fun nameOf(context: Context, host: String): String =
        providers(context).firstOrNull { it.matches(host) }?.name ?: host

    /** Which server is in use, e.g. "AdGuard", "Automatic" or "Off · AdGuard". */
    fun status(context: Context): String {
        val mode = SecureSettings.getGlobalString(context, MODE)
        val host = hostname(context)
        return when {
            mode == MODE_OFF -> host?.let { "Off · ${nameOf(context, it)}" } ?: "Off"
            mode == MODE_HOSTNAME && host != null -> nameOf(context, host)
            else -> "Automatic"
        }
    }
}
