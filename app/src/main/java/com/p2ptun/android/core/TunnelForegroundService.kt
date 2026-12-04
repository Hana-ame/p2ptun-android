package com.p2ptun.android.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.p2ptun.android.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class TunnelForegroundService : Service() {

    inner class LocalBinder : Binder() {
        fun service(): TunnelForegroundService = this@TunnelForegroundService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    lateinit var manager: TunnelProcessManager
        private set

    private var wakeLock: PowerManager.WakeLock? = null
    private var connectivityManager: ConnectivityManager? = null
    private var lastNetworkId: String? = null

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            val id = network.toString()
            if (lastNetworkId != null && lastNetworkId != id) {
                manager.triggerReconnectAll("检测到网络切换")
            }
            lastNetworkId = id
        }

        override fun onLost(network: Network) {
            if (manager.activeCount() > 0) {
                manager.triggerReconnectAll("当前网络断开")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        manager = TunnelProcessManager(applicationContext)
        createNotificationChannel()
        registerNetworkWatcher()

        serviceScope.launch {
            manager.runtimeStates.collect { states ->
                val active = states.values.count { it.running }
                updateNotification(active)
                if (active > 0) {
                    acquireWakeLock()
                } else {
                    releaseWakeLock()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_ALL) {
            manager.stopAll()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        startForeground(NOTIFICATION_ID, buildNotification(manager.activeCount()))
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        unregisterNetworkWatcher()
        releaseWakeLock()
        manager.destroy()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun registerNetworkWatcher() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        connectivityManager = cm
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, networkCallback) }
    }

    private fun unregisterNetworkWatcher() {
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "p2ptun:tunnel_wakelock").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "p2ptun 隧道保活",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "保持 P2P 隧道在后台运行并展示当前在线数量"
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(activeCount: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, TunnelForegroundService::class.java).setAction(ACTION_STOP_ALL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val contentText = if (activeCount > 0) {
            "正在运行 $activeCount 条隧道 · 切换网络自动重连"
        } else {
            "服务待命中 · 点击返回应用"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("p2ptun 隧道服务")
            .setContentText(contentText)
            .setOngoing(activeCount > 0)
            .setContentIntent(openIntent)
            .addAction(0, "全部停止", stopIntent)
            .build()
    }

    private fun updateNotification(activeCount: Int) {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(activeCount))
    }

    companion object {
        private const val CHANNEL_ID = "p2ptun_service_channel"
        private const val NOTIFICATION_ID = 1001
        const val ACTION_STOP_ALL = "com.p2ptun.android.ACTION_STOP_ALL"

        fun ensureStarted(context: Context) {
            val intent = Intent(context, TunnelForegroundService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
