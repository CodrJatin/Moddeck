package dev.toolkit.features.privatedns

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrivateDnsTest {
    @Test
    fun acceptsHostnamesInTheFormsProvidersShowThem() {
        assertEquals("abc123.dns.nextdns.io", PrivateDns.cleanHost(" abc123.dns.nextdns.io "))
        assertEquals("dns.adguard-dns.com", PrivateDns.cleanHost("tls://dns.adguard-dns.com"))
        assertEquals("dns.quad9.net", PrivateDns.cleanHost("https://dns.quad9.net/dns-query"))
        assertEquals("dns.google", PrivateDns.cleanHost("DNS.Google:853"))
    }

    @Test
    fun rejectsThingsAndroidCantUse() {
        assertNull(PrivateDns.cleanHost("1.1.1.1"))
        assertNull(PrivateDns.cleanHost("localhost"))
        assertNull(PrivateDns.cleanHost("not a host"))
        assertNull(PrivateDns.cleanHost(""))
    }

    @Test
    fun builtInServersAreValidAndUnique() {
        val hosts = PrivateDns.builtIn.map { it.host }
        assertEquals(hosts.size, hosts.toSet().size)
        hosts.forEach { assertEquals(it, PrivateDns.cleanHost(it)) }
    }
}
