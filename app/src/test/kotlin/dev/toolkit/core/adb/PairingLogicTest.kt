package dev.toolkit.core.adb

import dev.toolkit.core.adb.PairingLogic.GrantOutcome
import dev.toolkit.core.adb.PairingLogic.PairingError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException

class PairingLogicTest {
    @Test fun codeAcceptsSixDigitsWithSpacesOrDash() {
        assertEquals("123456", PairingLogic.normalizeCode("123456"))
        assertEquals("123456", PairingLogic.normalizeCode(" 123 456 "))
        assertEquals("123456", PairingLogic.normalizeCode("123-456"))
    }

    @Test fun codeRejectsAnythingElse() {
        assertNull(PairingLogic.normalizeCode(null))
        assertNull(PairingLogic.normalizeCode(""))
        assertNull(PairingLogic.normalizeCode("12345"))
        assertNull(PairingLogic.normalizeCode("1234567"))
        assertNull(PairingLogic.normalizeCode("12a456"))
        assertNull(PairingLogic.normalizeCode("١٢٣٤٥٦")) // non-ASCII digits aren't what adbd expects
    }

    @Test fun ownAddressMatchesIgnoringScopeAndSlash() {
        val own = listOf("127.0.0.1", "192.168.1.20", "fe80::1a2b%wlan0")
        assertTrue(PairingLogic.isOwnAddress("192.168.1.20", own))
        assertTrue(PairingLogic.isOwnAddress("/192.168.1.20", own))
        assertTrue(PairingLogic.isOwnAddress("FE80::1A2B%12", own))
        assertFalse(PairingLogic.isOwnAddress("192.168.1.21", own))
        assertFalse(PairingLogic.isOwnAddress(null, own))
        assertFalse(PairingLogic.isOwnAddress("192.168.1.20", emptyList()))
    }

    @Test fun grantCommandEchoesExitCode() {
        assertEquals(
            "pm grant dev.toolkit android.permission.WRITE_SECURE_SETTINGS; echo moddeck-exit:\$?",
            PairingLogic.grantCommand("dev.toolkit"),
        )
    }

    @Test fun silentSuccessIsGranted() {
        assertEquals(GrantOutcome.Granted, PairingLogic.parseGrantOutput("moddeck-exit:0\r\n", isXiaomi = false))
    }

    @Test fun xiaomiSecurityExceptionNeedsTheSecuritySetting() {
        val out = "Exception occurred while executing 'grant':\njava.lang.SecurityException: grantRuntimePermission: " +
            "Neither user 2000 nor current process has android.permission.GRANT_RUNTIME_PERMISSIONS.\n" +
            "moddeck-exit:255\n"
        assertEquals(GrantOutcome.NeedsXiaomiSecuritySetting, PairingLogic.parseGrantOutput(out, isXiaomi = true))
        assertEquals(GrantOutcome.NeedsXiaomiSecuritySetting, PairingLogic.parseGrantOutput(out, isXiaomi = false))
    }

    @Test fun otherFailuresKeepTheMessage() {
        val out = "Exception occurred while executing 'grant':\n" +
            "java.lang.IllegalArgumentException: Unknown package: dev.toolkit\nmoddeck-exit:255\n"
        assertEquals(
            GrantOutcome.Failed("Unknown package: dev.toolkit"),
            PairingLogic.parseGrantOutput(out, isXiaomi = false),
        )
        assertTrue(PairingLogic.parseGrantOutput("", isXiaomi = false) is GrantOutcome.Failed)
    }

    @Test fun xiaomiBrands() {
        assertTrue(PairingLogic.isXiaomi("Xiaomi", "Redmi"))
        assertTrue(PairingLogic.isXiaomi("xiaomi", "POCO"))
        assertFalse(PairingLogic.isXiaomi("Google", "google"))
    }

    @Test fun grantOutputCompleteOnceExitLineEnds() {
        assertFalse(PairingLogic.isGrantOutputComplete(""))
        assertFalse(PairingLogic.isGrantOutputComplete("moddeck-exit:"))
        assertFalse(PairingLogic.isGrantOutputComplete("moddeck-exit:25"))
        assertTrue(PairingLogic.isGrantOutputComplete("moddeck-exit:0\n"))
        assertTrue(PairingLogic.isGrantOutputComplete("Exception occurred\r\nmoddeck-exit:255\r\n"))
    }

    @Test fun pairingErrors() {
        assertEquals(
            PairingError.WrongCode,
            PairingLogic.classifyPairingError(IOException("Exchanging message wasn't successful.")),
        )
        assertEquals(PairingError.WrongCode, PairingLogic.classifyPairingError(IOException("Could not exchange peer info.")))
        assertEquals(PairingError.WrongCode, PairingLogic.classifyPairingError(IOException(EOFException())))
        assertEquals(PairingError.ServiceGone, PairingLogic.classifyPairingError(ConnectException("refused")))
        assertEquals(PairingError.Other, PairingLogic.classifyPairingError(IllegalStateException("boom")))
    }
}
