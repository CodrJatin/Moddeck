package dev.toolkit.core.system

/** Reads Android system properties through `getprop`. Some may be hidden from apps. */
object SystemProps {
    fun get(name: String): String? = runCatching {
        ProcessBuilder("getprop", name).start().inputStream.bufferedReader().use { it.readText().trim() }
    }.getOrNull()?.takeIf { it.isNotEmpty() }
}
