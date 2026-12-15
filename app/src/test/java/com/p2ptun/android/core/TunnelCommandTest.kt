package com.p2ptun.android.core

import com.p2ptun.android.model.TunnelConfig
import com.p2ptun.android.model.TunnelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TunnelCommandTest {

    private val bin = "/data/app/lib/libp2ptun.so"

    @Test
    fun `expose command builds target and full flags`() {
        val cfg = TunnelConfig(
            uid = "u1",
            id = " home-rdp ",
            port = "3389",
            secret = " s3cret ",
            proto = "hy2",
            bandwidthMbps = 100,
            keepalive = "10s",
            onDemand = true // expose 模式不应该传 -on-demand
        )
        val cmd = TunnelCommand.build(bin, cfg, TunnelMode.EXPOSE, 18300)
        assertEquals(
            listOf(
                bin, "expose",
                "-id", "home-rdp",
                "-secret", "s3cret",
                "-target", "127.0.0.1:3389",
                "-proto", "hy2",
                "-bandwidth", "100",
                "-keepalive", "10s",
                "-status-addr", "127.0.0.1:18300"
            ),
            cmd
        )
        assertFalse(cmd.contains("-on-demand"))
    }

    @Test
    fun `connect command uses listen and honours on-demand and extra flags`() {
        val cfg = TunnelConfig(
            uid = "u2",
            id = "office",
            port = "2222",
            secret = "p2p-abc",
            proto = "quic",
            bandwidthMbps = 50, // quic 不传 -bandwidth
            keepalive = "",
            turn = "turn:u:p@t.example.com:3478",
            broker = "wss://b.example.com",
            stun = "stun:stun.example.com:3478",
            onDemand = true
        )
        val cmd = TunnelCommand.build(bin, cfg, TunnelMode.CONNECT, 18301)
        assertEquals(
            listOf(
                bin, "connect",
                "-id", "office",
                "-secret", "p2p-abc",
                "-listen", "127.0.0.1:2222",
                "-proto", "quic",
                "-turn", "turn:u:p@t.example.com:3478",
                "-broker", "wss://b.example.com",
                "-stun", "stun:stun.example.com:3478",
                "-on-demand",
                "-status-addr", "127.0.0.1:18301"
            ),
            cmd
        )
        assertFalse(cmd.contains("-bandwidth"))
    }

    @Test
    fun `blank proto defaults to hy2 and bandwidth is clamped`() {
        val low = TunnelConfig(uid = "u3", id = "low", port = "3389", secret = "s", proto = "  ", bandwidthMbps = 0)
        val lowCmd = TunnelCommand.build(bin, low, TunnelMode.EXPOSE, 18302)
        val lowProto = lowCmd[lowCmd.indexOf("-proto") + 1]
        assertEquals("hy2", lowProto)
        assertEquals("1", lowCmd[lowCmd.indexOf("-bandwidth") + 1])

        val high = low.copy(bandwidthMbps = 99999)
        val highCmd = TunnelCommand.build(bin, high, TunnelMode.EXPOSE, 18303)
        assertEquals("2000", highCmd[highCmd.indexOf("-bandwidth") + 1])
    }

    @Test
    fun `bad port falls back to mode default`() {
        val cfg = TunnelConfig(uid = "u4", id = "bad", port = "0", secret = "s")
        val expose = TunnelCommand.build(bin, cfg, TunnelMode.EXPOSE, 18304)
        assertEquals("127.0.0.1:22", expose[expose.indexOf("-target") + 1])
        val connect = TunnelCommand.build(bin, cfg, TunnelMode.CONNECT, 18305)
        assertEquals("127.0.0.1:2222", connect[connect.indexOf("-listen") + 1])
    }

    @Test
    fun `redact hides secret value but keeps everything else`() {
        val cfg = TunnelConfig(uid = "u5", id = "t", port = "3389", secret = "very-secret-value")
        val cmd = TunnelCommand.build(bin, cfg, TunnelMode.EXPOSE, 18306)
        val masked = TunnelCommand.redact(cmd)
        assertEquals(cmd.size, masked.size)
        assertFalse(masked.contains("very-secret-value"))
        assertEquals("***", masked[masked.indexOf("-secret") + 1])
        assertTrue(masked.contains("t"))
        assertTrue(masked.contains("-target"))
    }
}