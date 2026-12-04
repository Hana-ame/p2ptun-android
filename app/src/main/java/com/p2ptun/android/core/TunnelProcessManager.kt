package com.p2ptun.android.core

import android.content.Context
import com.p2ptun.android.model.PortNormalizer
import com.p2ptun.android.model.StatusSnapshot
import com.p2ptun.android.model.TunnelConfig
import com.p2ptun.android.model.TunnelMode
import com.p2ptun.android.model.TunnelRuntimeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class TunnelProcessManager(private val context: Context) {

    private data class RunningEntry(
        val config: TunnelConfig,
        val mode: TunnelMode,
        val statusPort: Int,
        val process: Process,
        val readerJob: Job,
        @Volatile var lastTxBytes: Long = 0L,
        @Volatile var lastRxBytes: Long = 0L,
        @Volatile var lastSampleMs: Long = 0L
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val runningMap = ConcurrentHashMap<String, RunningEntry>()
    private val nextStatusPort = AtomicInteger(18300)
    private var pollerJob: Job? = null

    private val _runtimeStates = MutableStateFlow<Map<String, TunnelRuntimeState>>(emptyMap())
    val runtimeStates: StateFlow<Map<String, TunnelRuntimeState>> = _runtimeStates.asStateFlow()

    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun binaryFile(): File = File(context.applicationInfo.nativeLibraryDir, "libp2ptun.so")

    fun isBinaryAvailable(): Boolean {
        val f = binaryFile()
        return f.exists() && f.canExecute()
    }

    fun activeCount(): Int = runningMap.size

    fun startTunnel(config: TunnelConfig, mode: TunnelMode): Result<Unit> {
        val bin = binaryFile()
        if (!bin.exists()) {
            val msg = "未找到核心二进制: ${bin.absolutePath}（请先通过 scripts/build-p2ptun-core.sh 或 GitHub Actions 编译）"
            appendLog("[${config.id}] ERROR: $msg")
            updateState(config.uid) {
                TunnelRuntimeState(
                    uid = config.uid,
                    running = false,
                    failed = true,
                    mode = mode,
                    statusText = "缺少 libp2ptun.so"
                )
            }
            return Result.failure(IllegalStateException(msg))
        }
        if (config.id.isBlank() || config.secret.isBlank()) {
            val msg = "ID 和 Secret 不能为空"
            appendLog("[${config.id.ifBlank { "unnamed" }}] ERROR: $msg")
            return Result.failure(IllegalArgumentException(msg))
        }

        // 若已在运行，先停止旧实例
        if (runningMap.containsKey(config.uid)) {
            stopTunnel(config.uid)
        }

        val statusPort = allocateStatusPort()
        val cmd = buildCommand(bin.absolutePath, config, mode, statusPort)

        return runCatching {
            val pb = ProcessBuilder(cmd).apply {
                directory(context.filesDir)
                redirectErrorStream(true)
                environment()["HOME"] = context.filesDir.absolutePath
                environment()["TMPDIR"] = context.cacheDir.absolutePath
            }
            val proc = pb.start()
            appendLog("[${config.id}] 启动 ${mode.label}: ${cmd.drop(1).joinToString(" ")}")

            val readerJob = scope.launch {
                runCatching {
                    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).use { br ->
                        while (isActive) {
                            val line = br.readLine() ?: break
                            appendLog("[${config.id}] $line")
                        }
                    }
                }
                val code = runCatching { proc.waitFor() }.getOrDefault(-1)
                val removed = runningMap.remove(config.uid)
                if (removed != null) {
                    val abnormal = code != 0 && code != 143
                    appendLog("[${config.id}] 进程退出 (code=$code)")
                    updateState(config.uid) {
                        TunnelRuntimeState(
                            uid = config.uid,
                            running = false,
                            failed = abnormal,
                            mode = mode,
                            statusText = if (abnormal) "异常退出 (code=$code)" else "未运行"
                        )
                    }
                }
            }

            runningMap[config.uid] = RunningEntry(
                config = config,
                mode = mode,
                statusPort = statusPort,
                process = proc,
                readerJob = readerJob,
                lastSampleMs = System.currentTimeMillis()
            )

            updateState(config.uid) {
                TunnelRuntimeState(
                    uid = config.uid,
                    running = true,
                    failed = false,
                    mode = mode,
                    statusPort = statusPort,
                    statusText = "${mode.label} · 正在连接信令..."
                )
            }
            ensurePollerStarted()
        }.onFailure { err ->
            appendLog("[${config.id}] 启动失败: ${err.message}")
            updateState(config.uid) {
                TunnelRuntimeState(
                    uid = config.uid,
                    running = false,
                    failed = true,
                    mode = mode,
                    statusText = "启动失败: ${err.message ?: "unknown"}"
                )
            }
        }
    }

    fun stopTunnel(uid: String) {
        val entry = runningMap.remove(uid) ?: run {
            updateState(uid) {
                TunnelRuntimeState(uid = uid, running = false, failed = false, statusText = "未运行")
            }
            return
        }
        scope.launch {
            // 优先通过 /quit 优雅退出，失败再强杀
            val graceful = httpPostLocal(entry.statusPort, "/quit")
            if (graceful) {
                delay(300)
            }
            if (entry.process.isAlive) {
                entry.process.destroy()
                delay(200)
                if (entry.process.isAlive) {
                    entry.process.destroyForcibly()
                }
            }
            entry.readerJob.cancel()
            appendLog("[${entry.config.id}] 已停止")
        }
        updateState(uid) {
            TunnelRuntimeState(uid = uid, running = false, failed = false, statusText = "未运行")
        }
    }

    fun stopAll() {
        runningMap.keys.toList().forEach { stopTunnel(it) }
    }

    /**
     * 当手机发生 Wi-Fi / 4G / 5G 网络切换时调用，主动通知所有在线隧道触发热重连。
     */
    fun triggerReconnectAll(reason: String) {
        if (runningMap.isEmpty()) return
        appendLog("[network] $reason，向 ${runningMap.size} 条运行中隧道发送 /reconnect")
        scope.launch {
            runningMap.values.forEach { entry ->
                val ok = httpPostLocal(entry.statusPort, "/reconnect")
                appendLog("[${entry.config.id}] /reconnect -> ${if (ok) "ok" else "failed"}")
            }
        }
    }

    fun clearLogs() {
        _logs.value = emptyList()
    }

    fun destroy() {
        pollerJob?.cancel()
        stopAll()
    }

    private fun allocateStatusPort(): Int {
        val p = nextStatusPort.getAndIncrement()
        if (p > 19900) {
            nextStatusPort.set(18300)
            return 18300
        }
        return p
    }

    private fun buildCommand(
        binPath: String,
        cfg: TunnelConfig,
        mode: TunnelMode,
        statusPort: Int
    ): List<String> {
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

    private fun ensurePollerStarted() {
        if (pollerJob?.isActive == true) return
        pollerJob = scope.launch {
            while (isActive) {
                val entries = runningMap.entries.toList()
                for ((uid, entry) in entries) {
                    val snap = httpGetStatus(entry.statusPort) ?: continue
                    val now = System.currentTimeMillis()
                    val dtMs = (now - entry.lastSampleMs).coerceAtLeast(1L)
                    val txRate = if (entry.lastSampleMs > 0 && snap.bytesTx >= entry.lastTxBytes) {
                        ((snap.bytesTx - entry.lastTxBytes) * 1000L) / dtMs
                    } else 0L
                    val rxRate = if (entry.lastSampleMs > 0 && snap.bytesRx >= entry.lastRxBytes) {
                        ((snap.bytesRx - entry.lastRxBytes) * 1000L) / dtMs
                    } else 0L
                    entry.lastTxBytes = snap.bytesTx
                    entry.lastRxBytes = snap.bytesRx
                    entry.lastSampleMs = now

                    val statusText = formatStatusText(entry.mode, snap)
                    updateState(uid) {
                        TunnelRuntimeState(
                            uid = uid,
                            running = true,
                            failed = false,
                            mode = entry.mode,
                            statusPort = entry.statusPort,
                            statusText = statusText,
                            txBytesPerSec = txRate,
                            rxBytesPerSec = rxRate,
                            snapshot = snap
                        )
                    }
                }
                delay(1500)
            }
        }
    }

    private fun formatStatusText(mode: TunnelMode, snap: StatusSnapshot): String {
        val role = mode.label
        val rttPart = if (snap.lastRttMs > 0) " · ${snap.lastRttMs}ms" else ""
        return when {
            snap.activePeers > 0 && mode == TunnelMode.EXPOSE ->
                "$role · 在线（${snap.activePeers} 对端 · ${snap.activeStreams} 流$rttPart）"
            snap.activePeers > 0 && mode == TunnelMode.CONNECT ->
                "$role · 已直连（${snap.proto}$rttPart）"
            snap.signalingUp ->
                "$role · 待命（已注册信令）"
            snap.lastError.isNotBlank() ->
                "$role · 重连中（${snap.lastError.take(28)}）"
            else ->
                "$role · 正在连接..."
        }
    }

    private suspend fun httpGetStatus(port: Int): StatusSnapshot? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("http://127.0.0.1:$port/status").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1000
                readTimeout = 1000
            }
            try {
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val o = JSONObject(body)
                StatusSnapshot(
                    version = o.optString("version"),
                    mode = o.optString("mode"),
                    peerId = o.optString("peer_id"),
                    remotePeer = o.optString("remote_peer"),
                    endpoint = o.optString("endpoint"),
                    proto = o.optString("proto"),
                    udpEndpoint = o.optString("udp_endpoint"),
                    broker = o.optString("broker"),
                    uptime = o.optString("uptime"),
                    signalingUp = o.optBoolean("signaling_up"),
                    activePeers = o.optInt("active_peers"),
                    activeStreams = o.optInt("active_streams"),
                    reconnects = o.optInt("reconnects"),
                    bytesTx = o.optLong("bytes_tx"),
                    bytesRx = o.optLong("bytes_rx"),
                    lastRttMs = o.optLong("last_rtt_ms"),
                    lastError = o.optString("last_error")
                )
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private suspend fun httpPostLocal(port: Int, path: String): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("http://127.0.0.1:$port$path").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 1000
                readTimeout = 1500
                setFixedLengthStreamingMode(0)
            }
            try {
                conn.responseCode in 200..299
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    private fun appendLog(line: String) {
        val ts = synchronized(timeFmt) { timeFmt.format(Date()) }
        val entry = "$ts $line"
        _logs.update { current ->
            val next = if (current.size >= 400) current.drop(current.size - 399) else current
            next + entry
        }
    }

    private fun updateState(uid: String, transform: () -> TunnelRuntimeState) {
        _runtimeStates.update { map -> map + (uid to transform()) }
    }
}
