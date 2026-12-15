package com.p2ptun.android.core

import com.p2ptun.android.model.PortNormalizer
import com.p2ptun.android.model.TunnelConfig
import com.p2ptun.android.model.TunnelMode

/**
 * 根据隧道配置拼装 p2ptun 子进程参数。
 * 不依赖 Android Context，便于在 JVM 单元测试里直接校验。
 */
object TunnelCommand {

    fun build(binPath: String, cfg: TunnelConfig, mode: TunnelMode, statusPort: Int): List<String> {
        val normalizedPort = PortNormalizer.normalize(
            cfg.port,
            fallbackPort = if (mode == TunnelMode.EXPOSE) 22 else 2222
        )
        return buildList {
            add(binPath)
            add(mode.cliCommand)
            add("-id"); add(cfg.id.trim())
            add("-secret"); add(cfg.secret.trim())
            if (mode == TunnelMode.EXPOSE) {
                add("-target"); add(normalizedPort)
            } else {
                add("-listen"); add(normalizedPort)
            }
            val proto = cfg.proto.trim().ifEmpty { "hy2" }
            add("-proto"); add(proto)
            if (proto == "hy2") {
                add("-bandwidth"); add(cfg.bandwidthMbps.coerceIn(1, 2000).toString())
            }
            if (cfg.keepalive.isNotBlank()) {
                add("-keepalive"); add(cfg.keepalive.trim())
            }
            if (cfg.turn.isNotBlank()) {
                add("-turn"); add(cfg.turn.trim())
            }
            if (cfg.broker.isNotBlank()) {
                add("-broker"); add(cfg.broker.trim())
            }
            if (cfg.stun.isNotBlank()) {
                add("-stun"); add(cfg.stun.trim())
            }
            if (mode == TunnelMode.CONNECT && cfg.onDemand) {
                add("-on-demand")
            }
            add("-status-addr"); add("127.0.0.1:$statusPort")
        }
    }

    /** 日志/界面展示用：把 `-secret` 后面的值替换成 ***，避免密钥泄漏到日志里。 */
    fun redact(cmd: List<String>): List<String> {
        val out = ArrayList<String>(cmd.size)
        var i = 0
        while (i < cmd.size) {
            val a = cmd[i]
            out.add(a)
            if (a == "-secret" && i + 1 < cmd.size) {
                out.add("***")
                i += 2
                continue
            }
            i += 1
        }
        return out
    }
}