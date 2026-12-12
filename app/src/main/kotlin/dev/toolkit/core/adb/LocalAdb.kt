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

    /** Runs [command] in adb shell and returns what it printed (stdout and stderr together). */
    fun shell(command: String): String =
        openStream("shell:$command").use { stream ->
            stream.openInputStream().readBytes().decodeToString()
        }

    companion object {
        const val HOST = "127.0.0.1"
    }
}
