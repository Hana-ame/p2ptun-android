package com.p2ptun.android.data

import android.content.Context
import com.p2ptun.android.model.TunnelConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom

class TunnelRepository(context: Context) {
    private val configFile = File(context.filesDir, "tunnels.json")
    private val random = SecureRandom()

    fun load(): List<TunnelConfig> {
        if (!configFile.exists()) {
            val defaults = listOf(
                TunnelConfig(
                    id = randomId(),
                    port = "127.0.0.1:2222",
                    secret = randomSecret()
                )
            )
            save(defaults)
            return defaults
        }
        return runCatching {
            val root = JSONObject(configFile.readText(Charsets.UTF_8))
            val arr = root.optJSONArray("tunnels") ?: JSONArray()
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        TunnelConfig(
                            uid = o.optString("uid").ifEmpty { java.util.UUID.randomUUID().toString() },
                            id = o.optString("id", randomId()),
                            port = o.optString("port", "127.0.0.1:2222"),
                            secret = o.optString("secret", randomSecret()),
                            proto = o.optString("proto", "hy2").ifEmpty { "hy2" },
                            bandwidthMbps = o.optInt("bandwidth_mbps", 50).coerceIn(1, 2000),
                            turn = o.optString("turn", ""),
                            broker = o.optString("broker", ""),
                            stun = o.optString("stun", ""),
                            keepalive = o.optString("keepalive", "10s").ifEmpty { "10s" },
                            onDemand = o.optBoolean("on_demand", false)
                        )
                    )
                }
            }
        }.getOrElse {
            listOf(
                TunnelConfig(
                    id = randomId(),
                    port = "127.0.0.1:2222",
                    secret = randomSecret()
                )
            )
        }
    }

    fun save(tunnels: List<TunnelConfig>) {
        val arr = JSONArray()
        tunnels.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("uid", t.uid)
                    put("id", t.id)
                    put("port", t.port)
                    put("secret", t.secret)
                    put("proto", t.proto)
                    put("bandwidth_mbps", t.bandwidthMbps)
                    put("turn", t.turn)
                    put("broker", t.broker)
                    put("stun", t.stun)
                    put("keepalive", t.keepalive)
                    put("on_demand", t.onDemand)
                }
            )
        }
        val root = JSONObject().put("tunnels", arr)
        configFile.writeText(root.toString(2), Charsets.UTF_8)
    }

    fun randomId(): String = "tun-${randomHex(6)}"

    fun randomSecret(): String = "p2p-${randomHex(12)}"

    private fun randomHex(len: Int): String {
        val chars = "0123456789abcdef"
        return buildString(len) {
            repeat(len) { append(chars[random.nextInt(chars.length)]) }
        }
    }
}
