package com.p2ptun.android.model

import java.util.UUID

enum class TunnelMode(val cliCommand: String, val label: String) {
    EXPOSE("expose", "服务端"),
    CONNECT("connect", "客户端")
}

data class TunnelConfig(
    val uid: String = UUID.randomUUID().toString(),
    val id: String,
    val port: String,
    val secret: String,
    val proto: String = "hy2",
    val bandwidthMbps: Int = 50,
    val turn: String = "",
    val broker: String = "",
    val stun: String = "",
    val keepalive: String = "10s",
    val onDemand: Boolean = false
)

data class StatusSnapshot(
    val version: String = "",
    val mode: String = "",
    val peerId: String = "",
    val remotePeer: String = "",
    val endpoint: String = "",
    val proto: String = "",
    val udpEndpoint: String = "",
    val broker: String = "",
    val uptime: String = "",
    val signalingUp: Boolean = false,
    val activePeers: Int = 0,
    val activeStreams: Int = 0,
    val reconnects: Int = 0,
    val bytesTx: Long = 0L,
    val bytesRx: Long = 0L,
    val lastRttMs: Long = 0L,
    val lastError: String = ""
)

data class TunnelRuntimeState(
    val uid: String,
    val running: Boolean = false,
    val failed: Boolean = false,
    val mode: TunnelMode? = null,
    val statusPort: Int = 0,
    val statusText: String = "未运行",
    val txBytesPerSec: Long = 0L,
    val rxBytesPerSec: Long = 0L,
    val snapshot: StatusSnapshot? = null
)

object PortNormalizer {
    /**
     * 将纯端口号（如 "2222"）规范化为 "127.0.0.1:2222"，已含主机名则原样保留。
     */
    fun normalize(raw: String, fallbackPort: Int = 2222): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "127.0.0.1:$fallbackPort"
        if (trimmed.all { it.isDigit() }) {
            val p = trimmed.toIntOrNull()
            if (p != null && p in 1..65535) {
                return "127.0.0.1:$p"
            }
            // 0 或超出范围：不要原样丢给 p2ptun，回退到默认端口
            return "127.0.0.1:$fallbackPort"
        }
        return trimmed
    }
}
