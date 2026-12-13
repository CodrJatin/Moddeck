package dev.toolkit.core.adb

import android.os.Build
import io.github.muntashirakon.adb.AbsAdbConnectionManager
import java.security.PrivateKey
import java.security.cert.Certificate
import java.util.concurrent.TimeUnit

/**
 * An ADB client talking to this phone's own adbd on 127.0.0.1, signed in with [keys].
 * Blocking: call from a background thread. [close] disconnects and destroys the private key.
 */
class LocalAdb(private val keys: AdbKeys) : AbsAdbConnectionManager() {
    init {
        setApi(Build.VERSION.SDK_INT)
        setHostAddress(HOST)
        setTimeout(10, TimeUnit.SECONDS)
    }

    override fun getPrivateKey(): PrivateKey = keys.privateKey
    override fun getCertificate(): Certificate = keys.certificate
    override fun getDeviceName(): String = "Moddeck"

    /**
     * Runs [command] in adb shell and returns what it printed (stdout and stderr together).
     * Reads until the stream ends or [isComplete] says the output is all there, whichever is
     * first: adbd doesn't always end the stream after the command exits.
     */
    fun shell(command: String, isComplete: (String) -> Boolean = { false }): String =
        openStream("shell:$command").use { stream ->
            val input = stream.openInputStream()
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(4096)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (isComplete(out.toString(Charsets.UTF_8.name()))) break
            }
            out.toString(Charsets.UTF_8.name())
        }

    companion object {
        const val HOST = "127.0.0.1"
    }
}
