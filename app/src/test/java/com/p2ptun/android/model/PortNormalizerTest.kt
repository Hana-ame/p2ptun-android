package com.p2ptun.android.model

import org.junit.Assert.assertEquals
import org.junit.Test

class PortNormalizerTest {

    @Test
    fun `bare port gets loopback host`() {
        assertEquals("127.0.0.1:3389", PortNormalizer.normalize("3389"))
        assertEquals("127.0.0.1:2222", PortNormalizer.normalize(" 2222 "))
    }

    @Test
    fun `blank falls back to mode default port`() {
        assertEquals("127.0.0.1:22", PortNormalizer.normalize("", fallbackPort = 22))
        assertEquals("127.0.0.1:2222", PortNormalizer.normalize("   ", fallbackPort = 2222))
    }

    @Test
    fun `explicit host is kept as is`() {
        assertEquals("192.168.1.5:8080", PortNormalizer.normalize("192.168.1.5:8080"))
        assertEquals("example.com:443", PortNormalizer.normalize("example.com:443"))
    }

    @Test
    fun `zero and out of range ports fall back instead of passing garbage to p2ptun`() {
        assertEquals("127.0.0.1:22", PortNormalizer.normalize("0", fallbackPort = 22))
        assertEquals("127.0.0.1:2222", PortNormalizer.normalize("99999", fallbackPort = 2222))
        assertEquals("127.0.0.1:2222", PortNormalizer.normalize("999999999999999999999", fallbackPort = 2222))
    }

    @Test
    fun `boundary ports are accepted`() {
        assertEquals("127.0.0.1:1", PortNormalizer.normalize("1"))
        assertEquals("127.0.0.1:65535", PortNormalizer.normalize("65535"))
    }
}