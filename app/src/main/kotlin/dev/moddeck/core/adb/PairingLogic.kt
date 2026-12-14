package dev.moddeck.core.adb

import java.net.ConnectException
import java.net.SocketTimeoutException

/** Pure rules for self-pairing, kept apart from Android so they can be unit tested. */
object PairingLogic {
    /** Marker echoed after `pm grant` so its exit code can be read from the shell output. */
    const val EXIT_MARKER = "moddeck-exit:"

    /**
     * The pairing code as Wireless debugging shows it: six digits. People may type it with
     * spaces or a dash ("123 456"), so those are dropped. Null if it isn't six digits.
     */
    fun normalizeCode(raw: CharSequence?): String? {
        val code = raw?.filterNot { it.isWhitespace() || it == '-' }?.toString() ?: return null
        return code.takeIf { it.length == 6 && it.all { c -> c in '0'..'9' } }
    }

    /**
     * Whether a service advertised on the network belongs to this phone. Other phones on the
     * same Wi-Fi advertise the same services, so only those at one of our own addresses count.
     */
    fun isOwnAddress(host: String?, ownAddresses: Collection<String>): Boolean {
        val h = host?.let(::bareAddress) ?: return false
        return ownAddresses.any { bareAddress(it).equals(h, ignoreCase = true) }
    }

    /** Drops an IPv6 scope ("fe80::1%wlan0") and a leading slash from InetAddress.toString(). */
    private fun bareAddress(address: String) = address.removePrefix("/").substringBefore('%')

    fun grantCommand(packageName: String) =
        "pm grant $packageName android.permission.WRITE_SECURE_SETTINGS; echo $EXIT_MARKER\$?"

    /**
     * Whether [output] already holds the whole grant result: the exit marker line with its
     * code and a line end. adbd doesn't always close the shell stream afterwards, so reading
     * stops here instead of waiting for the end of the stream.
     */
    fun isGrantOutputComplete(output: String): Boolean =
        Regex("${Regex.escape(EXIT_MARKER)}\\d+\\r?\\n").containsMatchIn(output)

    sealed interface GrantOutcome {
        data object Granted : GrantOutcome
        /** Xiaomi blocks permission grants from ADB until "USB debugging (Security settings)" is on. */
        data object NeedsXiaomiSecuritySetting : GrantOutcome
        data class Failed(val message: String) : GrantOutcome
    }

    fun parseGrantOutput(output: String, isXiaomi: Boolean): GrantOutcome {
        val exit = output.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.startsWith(EXIT_MARKER) }
            ?.removePrefix(EXIT_MARKER)?.toIntOrNull()
        val text = output.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith(EXIT_MARKER) }
            .joinToString(" ")
        if (exit == 0 && !text.contains("Exception")) return GrantOutcome.Granted
        if (isXiaomi && text.contains("SecurityException")) return GrantOutcome.NeedsXiaomiSecuritySetting
        if (text.contains("GRANT_RUNTIME_PERMISSIONS")) return GrantOutcome.NeedsXiaomiSecuritySetting
        val message = text.substringAfterLast("Exception:").trim().ifEmpty { text }
        return GrantOutcome.Failed(message.ifEmpty { "pm grant failed (exit ${exit ?: "unknown"})" }.take(200))
    }

    fun isXiaomi(manufacturer: String, brand: String): Boolean =
        listOf(manufacturer, brand).any { it.lowercase() in setOf("xiaomi", "redmi", "poco") }

    enum class PairingError { WrongCode, ServiceGone, Other }

    /**
     * What a failed pairing most likely means. adbd drops the connection when the code doesn't
     * match, which the library reports as a failed message or peer-info exchange (or the
     * stream ending early); a refused or timed-out
     * connection means the pairing dialog was closed.
     */
    fun classifyPairingError(error: Throwable): PairingError {
        val chain = generateSequence(error) { it.cause }.take(8).toList()
        return when {
            chain.any { it is ConnectException || it is SocketTimeoutException } -> PairingError.ServiceGone
            chain.any { (it.message ?: "").let { m -> "Exchanging message" in m || "peer info" in m } } ->
                PairingError.WrongCode
            chain.any { it is java.io.EOFException } -> PairingError.WrongCode
            else -> PairingError.Other
        }
    }
}
