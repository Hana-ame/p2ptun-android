package com.p2ptun.android.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.p2ptun.android.model.TunnelConfig
import com.p2ptun.android.model.TunnelMode
import com.p2ptun.android.model.TunnelRuntimeState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    tunnels: List<TunnelConfig>,
    runtimeStates: Map<String, TunnelRuntimeState>,
    logs: List<String>,
    binaryReady: Boolean,
    onAddTunnel: () -> Unit,
    onUpdateTunnel: (TunnelConfig) -> Unit,
    onDeleteTunnel: (String) -> Unit,
    onRandomSecret: (String) -> Unit,
    onStartTunnel: (TunnelConfig, TunnelMode) -> Unit,
    onStopTunnel: (String) -> Unit,
    onReconnectAll: () -> Unit,
    onClearLogs: () -> Unit,
    onRequestBatteryWhitelist: () -> Unit
) {
    var showLogs by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("p2ptun", fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                        Text(
                            if (binaryReady) "原生 ARM64 内核就绪 · 不占 VPN" else "缺少 libp2ptun.so（请先编译内核）",
                            fontSize = 11.sp,
                            color = if (binaryReady) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                actions = {
                    IconButton(onClick = onReconnectAll) {
                        Icon(Icons.Default.Refresh, contentDescription = "全部重连")
                    }
                    IconButton(onClick = onRequestBatteryWhitelist) {
                        Icon(Icons.Default.BatteryAlert, contentDescription = "后台保活白名单")
                    }
                    IconButton(onClick = { showLogs = true }) {
                        Icon(Icons.Default.Terminal, contentDescription = "查看日志")
                    }
                    TextButton(onClick = onAddTunnel) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("新增")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(tunnels, key = { it.uid }) { config ->
                TunnelCard(
                    config = config,
                    runtime = runtimeStates[config.uid] ?: TunnelRuntimeState(uid = config.uid),
                    canDelete = tunnels.size > 1,
                    onUpdate = onUpdateTunnel,
                    onDelete = { onDeleteTunnel(config.uid) },
                    onRandomSecret = { onRandomSecret(config.uid) },
                    onStart = { mode -> onStartTunnel(config, mode) },
                    onStop = { onStopTunnel(config.uid) }
                )
            }
        }
    }

    if (showLogs) {
        ModalBottomSheet(onDismissRequest = { showLogs = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("运行日志 (${logs.size})", fontWeight = FontWeight.SemiBold)
                    TextButton(onClick = onClearLogs) { Text("清空") }
                }
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(340.dp)
                ) {
                    if (logs.isEmpty()) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("暂无日志", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(logs.asReversed()) { line ->
                                Text(
                                    text = line,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun TunnelCard(
    config: TunnelConfig,
    runtime: TunnelRuntimeState,
    canDelete: Boolean,
    onUpdate: (TunnelConfig) -> Unit,
    onDelete: () -> Unit,
    onRandomSecret: () -> Unit,
    onStart: (TunnelMode) -> Unit,
    onStop: () -> Unit
) {
    var showAdvanced by remember { mutableStateOf(false) }

    val borderColor = when {
        runtime.failed -> MaterialTheme.colorScheme.error
        runtime.running -> Color(0xFF16A34A)
        else -> MaterialTheme.colorScheme.outline
    }
    val dotColor = when {
        runtime.failed -> MaterialTheme.colorScheme.error
        runtime.running -> Color(0xFF16A34A)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(if (runtime.running || runtime.failed) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = config.id,
                    onValueChange = { onUpdate(config.copy(id = it)) },
                    label = { Text("隧道 ID") },
                    singleLine = true,
                    enabled = !runtime.running,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.port,
                    onValueChange = { onUpdate(config.copy(port = it)) },
                    label = { Text("本地端口") },
                    singleLine = true,
                    enabled = !runtime.running,
                    modifier = Modifier.weight(1f)
                )
                if (canDelete) {
                    IconButton(onClick = onDelete, enabled = !runtime.running) {
                        Icon(Icons.Default.Close, contentDescription = "删除隧道")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = config.secret,
                    onValueChange = { onUpdate(config.copy(secret = it)) },
                    label = { Text("Secret 配对密钥") },
                    singleLine = true,
                    enabled = !runtime.running,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onRandomSecret,
                    enabled = !runtime.running,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("随机")
                }
            }

            Spacer(Modifier.height(10.dp))

            // 状态行 + 实时速率
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = runtime.statusText,
                        fontSize = 12.sp,
                        color = if (runtime.running) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (runtime.running) {
                    Text(
                        text = "↑ ${formatRate(runtime.txBytesPerSec)}  ↓ ${formatRate(runtime.rxBytesPerSec)}",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            // 核心三按钮：客户端 / 服务端 / 停止
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val isClientActive = runtime.running && runtime.mode == TunnelMode.CONNECT
                val isServerActive = runtime.running && runtime.mode == TunnelMode.EXPOSE

                Button(
                    onClick = { onStart(TunnelMode.CONNECT) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isClientActive) Color(0xFF16A34A) else MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("客户端")
                }

                Button(
                    onClick = { onStart(TunnelMode.EXPOSE) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isServerActive) Color(0xFF16A34A) else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (isServerActive) Color.White else MaterialTheme.colorScheme.onSurface
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("服务端")
                }

                OutlinedButton(
                    onClick = onStop,
                    enabled = runtime.running,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Text("停止")
                }

                IconButton(onClick = { showAdvanced = !showAdvanced }) {
                    Icon(
                        if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = "高级参数"
                    )
                }
            }

            // 折叠的高级选项：协议、Brutal 带宽、TURN 中继兜底、按需建连
            AnimatedVisibility(visible = showAdvanced) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("传输协议 (-proto)", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("hy2", "quic", "classic", "dc-quic").forEach { proto ->
                            FilterChip(
                                selected = config.proto == proto,
                                onClick = { if (!runtime.running) onUpdate(config.copy(proto = proto)) },
                                label = { Text(proto, fontSize = 12.sp) }
                            )
                        }
                    }

                    if (config.proto == "hy2") {
                        OutlinedTextField(
                            value = config.bandwidthMbps.toString(),
                            onValueChange = { txt ->
                                val v = txt.filter { it.isDigit() }.toIntOrNull() ?: 50
                                onUpdate(config.copy(bandwidthMbps = v.coerceIn(1, 2000)))
                            },
                            label = { Text("Brutal 目标带宽 (Mbps)") },
                            singleLine = true,
                            enabled = !runtime.running,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = config.turn,
                        onValueChange = { onUpdate(config.copy(turn = it)) },
                        label = { Text("TURN 中继兜底（可选，user:pass@host:port）") },
                        singleLine = true,
                        enabled = !runtime.running,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = config.broker,
                        onValueChange = { onUpdate(config.copy(broker = it)) },
                        label = { Text("自定义信令 Broker（留空用公共 PeerJS）") },
                        singleLine = true,
                        enabled = !runtime.running,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("按需连接 (-on-demand，仅客户端)", fontSize = 13.sp)
                        Switch(
                            checked = config.onDemand,
                            enabled = !runtime.running,
                            onCheckedChange = { onUpdate(config.copy(onDemand = it)) }
                        )
                    }
                }
            }
        }
    }
}

private fun formatRate(bytesPerSec: Long): String {
    return when {
        bytesPerSec >= 1024L * 1024L -> String.format("%.1f MB/s", bytesPerSec / (1024.0 * 1024.0))
        bytesPerSec >= 1024L -> String.format("%.0f KB/s", bytesPerSec / 1024.0)
        else -> "$bytesPerSec B/s"
    }
}
