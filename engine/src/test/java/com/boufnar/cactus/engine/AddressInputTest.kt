package com.boufnar.cactus.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddressInputTest {
    private fun url(typed: String) = AddressInput.toUrl(typed, "https://s/?q=")

    @Test
    fun emptyTextOpensNothing() {
        assertNull(url(""))
        assertNull(url("   "))
    }

    @Test
    fun fullAddressesStayTheSame() {
        assertEquals("http://example.com/a?b=c", url(" http://example.com/a?b=c "))
        assertEquals("HTTPS://Example.com", url("HTTPS://Example.com"))
        assertEquals("http://intranet/", url("http://intranet/"))
    }

    @Test
    fun domainsGetHttps() {
        assertEquals("https://example.com", url("example.com"))
        assertEquals("https://sub.example.co.uk:8443/x?y#z", url("sub.example.co.uk:8443/x?y#z"))
        assertEquals("https://münchen.de", url("münchen.de"))
        assertEquals("https://xn--mnchen-3ya.de", url("xn--mnchen-3ya.de"))
        assertEquals("https://example.xn--p1ai", url("example.xn--p1ai"))
    }

    @Test
    fun localAddressesGetHttp() {
        assertEquals("http://localhost:3000", url("localhost:3000"))
        assertEquals("http://192.168.1.1/admin", url("192.168.1.1/admin"))
        assertEquals("http://[::1]:8080", url("[::1]:8080"))
    }

    @Test
    fun everythingElseIsASearch() {
        assertEquals("https://s/?q=cactus", url("cactus"))
        assertEquals("https://s/?q=what+is+example.com", url("what is example.com"))
        assertEquals("https://s/?q=3.14", url("3.14"))
        assertEquals("https://s/?q=a%26b%3Dc%23", url("a&b=c#"))
        assertEquals("https://s/?q=me%40example.com", url("me@example.com"))
        assertEquals("https://s/?q=999.1.1.1", url("999.1.1.1"))
        assertEquals("https://s/?q=http%3A%2F%2F", url("http://"))
    }

    @Test
    fun unsafeSchemesAreNeverOpened() {
        assertEquals("https://s/?q=javascript%3Aalert%281%29", url("javascript:alert(1)"))
        assertEquals("https://s/?q=file%3A%2F%2F%2Fsdcard", url("file:///sdcard"))
        assertEquals("https://s/?q=intent%3A%2F%2Fx", url("intent://x"))
    }
}
