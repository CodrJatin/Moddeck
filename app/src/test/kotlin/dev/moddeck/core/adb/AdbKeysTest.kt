package dev.moddeck.core.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.interfaces.RSAPublicKey
import java.util.Date

class AdbKeysTest {
    @Test fun certificateIsSelfSignedRsaAndValidNow() {
        val keys = AdbKeys.generate("Moddeck")
        val cert = keys.certificate
        cert.verify(cert.publicKey) // throws if the signature doesn't match its own key
        cert.checkValidity(Date())
        assertEquals("RSA", keys.privateKey.algorithm)
        assertEquals(2048, (cert.publicKey as RSAPublicKey).modulus.bitLength())
        assertEquals(cert.subjectX500Principal, cert.issuerX500Principal)
        assertTrue(cert.subjectX500Principal.name.contains("CN=Moddeck"))
        assertEquals(3, cert.version)
    }
}
