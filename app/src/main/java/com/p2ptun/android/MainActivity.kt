package com.p2ptun.android

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.p2ptun.android.core.TunnelForegroundService
import com.p2ptun.android.data.TunnelRepository
import com.p2ptun.android.model.TunnelConfig
import com.p2ptun.android.model.TunnelMode
import com.p2ptun.android.ui.MainScreen
import com.p2ptun.android.ui.theme.P2ptunTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private lateinit var repository: TunnelRepository
    private val tunnelsState = mutableStateOf<List<TunnelConfig>>(emptyList())
    private val serviceState = mutableStateOf<TunnelForegroundService?>(null)
    private var bound = false

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* 权限结果不影响本地隧道核心运行 */ }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val svc = (binder as? TunnelForegroundService.LocalBinder)?.service()
            serviceState.value = svc
            bound = svc != null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            serviceState.value = null
            bound = false
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repository = TunnelRepository(applicationContext)
        tunnelsState.value = repository.load()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        TunnelForegroundService.ensureStarted(this)
        bindService(
            Intent(this, TunnelForegroundService::class.java),
            connection,
            Context.BIND_AUTO_CREATE
        )

        setContent {
            P2ptunTheme {
                val svc = serviceState.value
                val runtimeStates by (svc?.manager?.runtimeStates ?: MutableStateFlow(emptyMap())).collectAsState()
                val logs by (svc?.manager?.logs ?: MutableStateFlow(emptyList())).collectAsState()
                val binaryReady = svc?.manager?.isBinaryAvailable() ?: false

                MainScreen(
                    tunnels = tunnelsState.value,
                    runtimeStates = runtimeStates,
                    logs = logs,
                    binaryReady = binaryReady,
                    onAddTunnel = {
                        val next = tunnelsState.value + TunnelConfig(
                            id = repository.randomId(),
                            port = "127.0.0.1:2222",
                            secret = repository.randomSecret()
                        )
                        tunnelsState.value = next
                        repository.save(next)
                    },
                    onUpdateTunnel = { updated ->
                        val next = tunnelsState.value.map { if (it.uid == updated.uid) updated else it }
                        tunnelsState.value = next
                        repository.save(next)
                    },
                    onDeleteTunnel = { uid ->
                        svc?.manager?.stopTunnel(uid)
                        val next = tunnelsState.value.filterNot { it.uid == uid }
                        if (next.isNotEmpty()) {
                            tunnelsState.value = next
                            repository.save(next)
                        }
                    },
                    onRandomSecret = { uid ->
                        val next = tunnelsState.value.map {
                            if (it.uid == uid) it.copy(secret = repository.randomSecret()) else it
                        }
                        tunnelsState.value = next
                        repository.save(next)
                    },
                    onStartTunnel = { cfg, mode ->
                        TunnelForegroundService.ensureStarted(this)
                        val res = svc?.manager?.startTunnel(cfg, mode)
                        if (res?.isFailure == true) {
                            Toast.makeText(
                                this,
                                res.exceptionOrNull()?.message ?: "启动失败",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    onStopTunnel = { uid ->
                        svc?.manager?.stopTunnel(uid)
                    },
                    onReconnectAll = {
                        svc?.manager?.triggerReconnectAll("手动触发重连")
                        Toast.makeText(this, "已向运行中隧道发送重连指令", Toast.LENGTH_SHORT).show()
                    },
                    onClearLogs = {
                        svc?.manager?.clearLogs()
                    },
                    onRequestBatteryWhitelist = {
                        requestIgnoreBatteryOptimizations()
                    }
                )
            }
        }
    }

    override fun onDestroy() {
        if (bound) {
            unbindService(connection)
            bound = false
        }
        super.onDestroy()
    }

    private fun requestIgnoreBatteryOptimizations() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        if (pm.isIgnoringBatteryOptimizations(packageName)) {
            Toast.makeText(this, "已在电池优化白名单中", Toast.LENGTH_SHORT).show()
            return
        }
        runCatching {
            startActivity(
                Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
            )
        }.onFailure {
            Toast.makeText(this, "请在系统设置中手动关闭本应用的电池优化", Toast.LENGTH_LONG).show()
        }
    }
}
