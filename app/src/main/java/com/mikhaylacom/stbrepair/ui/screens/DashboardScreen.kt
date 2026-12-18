package com.mikhaylacom.stbrepair.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.Metrics
import com.mikhaylacom.stbrepair.data.formatKb
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.BrandBlock
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.GradientButton
import com.mikhaylacom.stbrepair.ui.components.InfoRow
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.MetricTile
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.components.formatPercent
import com.mikhaylacom.stbrepair.ui.components.formatTemperature
import com.mikhaylacom.stbrepair.ui.theme.StbTheme
import java.util.Locale

@Composable
fun DashboardScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val logs by vm.logs.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandBlock(modifier = Modifier.weight(1f), compact = true)
            when (connection) {
                is ConnectionUiState.Connected -> StatusChip("Terhubung", c.success, Icons.Rounded.CheckCircle)
                is ConnectionUiState.Connecting -> StatusChip("Menghubungkan", c.warning, Icons.Rounded.Wifi)
                is ConnectionUiState.Error -> StatusChip("Bermasalah", c.danger, Icons.Rounded.Error)
                else -> StatusChip("Terputus", c.textSecondary, Icons.Rounded.Wifi)
            }
        }

        when (val state = connection) {
            is ConnectionUiState.Error -> {
                InlineMessage(
                    text = state.message,
                    type = MessageType.ERROR,
                )
            }
            is ConnectionUiState.Connecting -> {
                SectionCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(28.dp),
                            color = c.orange,
                            strokeWidth = 3.dp,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Menyiapkan koneksi", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                            Text(state.stage, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    GradientButton(text = "Batalkan", onClick = { vm.disconnect() })
                }
            }
            else -> Unit
        }

        if (connection !is ConnectionUiState.Connected || device == null) {
            if (connection !is ConnectionUiState.Connecting) {
                EmptyStateCard(
                    icon = Icons.Rounded.Router,
                    title = "Hubungkan STB B860H",
                    message = "Sambungkan HP dan STB ke jaringan lokal yang sama, aktifkan ADB via jaringan di STB, lalu masukkan IP STB dan port 5555.",
                    actionLabel = "Hubungkan ke STB",
                    onAction = { onNavigate("connection") },
                )
                SectionCard(
                    title = "Alur perawatan",
                    subtitle = "Dari scan sampai laporan",
                    icon = Icons.Rounded.Bolt,
                ) {
                    val steps = listOf(
                        "1" to "Hubungkan ke STB lewat IP dan port ADB 5555.",
                        "2" to "Scan perangkat, suhu, CPU, RAM, storage, dan status root.",
                        "3" to "Jalankan optimasi aman atau nonaktifkan bloatware.",
                        "4" to "Backup partisi terpilih, lalu restore hanya setelah validasi ketat.",
                    )
                    steps.forEach { (num, text) ->
                        Row(
                            modifier = Modifier.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(c.orangeBg),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(num, color = c.orange, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(text, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        } else {
            val info = device!!
            val m = metrics

            SectionCard(
                title = "Perangkat Terhubung",
                subtitle = "${info.connectedHost}:${info.connectedPort}",
                icon = Icons.Rounded.Router,
                action = {
                    IconButton(onClick = { vm.rescanDevice() }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Scan ulang", tint = c.blue)
                    }
                },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(info.displayName, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, fontWeight = FontWeight.ExtraBold)
                        Text(
                            listOf(info.manufacturer, info.board.ifBlank { info.platform }).filter { it.isNotBlank() }.joinToString(" • ").ifBlank { "STB Android" },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                    StatusChip(
                        text = if (info.rootAvailable) "Root" else "Tanpa root",
                        color = if (info.rootAvailable) c.success else c.warning,
                    )
                }
                Spacer(Modifier.height(10.dp))
                InfoRow("Android", info.androidLabel)
                InfoRow("Chipset/Board", listOf(info.board, info.platform, info.hardware).filter { it.isNotBlank() }.distinct().joinToString(" • "))
                InfoRow("IP STB", info.deviceIp.ifBlank { "Tidak terdeteksi" })
                InfoRow("Model/Build", info.fingerprint.ifBlank { "Tidak tersedia" }, mono = true)
                InfoRow("ADB shell", if (info.shellV2) "shell_v2 aktif" else "shell v1 (fallback)")
                if (info.rootMessage.isNotBlank()) {
                    InfoRow("Info root", info.rootMessage, valueColor = if (info.rootAvailable) c.success else c.textSecondary)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    title = "Suhu CPU",
                    value = formatTemperature(m?.temperatureC),
                    subtitle = m?.primaryThermalType?.ifBlank { null } ?: "Sensor tidak tersedia",
                    icon = Icons.Rounded.DeviceThermostat,
                    color = if ((m?.temperatureC ?: 0.0) >= 70.0) c.danger else c.orange,
                    progress = m?.temperatureC?.let { (it / 100.0).toFloat() },
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    title = "Beban CPU",
                    value = formatPercent(m?.cpuLoadPercent),
                    subtitle = if (m != null && m.coreCount > 0) {
                        "${m.coreCount} core" + (m.cpuFrequencyMhz?.let { " • ${String.format(Locale.US, "%.0f", it)} MHz" } ?: "")
                    } else "Load average",
                    icon = Icons.Rounded.Speed,
                    color = c.blue,
                    progress = m?.cpuLoadPercent?.let { (it / 100.0).toFloat() },
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricTile(
                    title = "RAM",
                    value = formatPercent(m?.ramPercent),
                    subtitle = if (m != null && m.ramTotalKb > 0) "${formatKb(m.ramUsedKb)} / ${formatKb(m.ramTotalKb)}" else "Tidak tersedia",
                    icon = Icons.Rounded.Memory,
                    color = c.purple,
                    progress = m?.ramPercent?.let { (it / 100.0).toFloat() },
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    title = "Storage",
                    value = formatPercent(m?.storagePercent),
                    subtitle = if (m != null && m.storageTotalKb > 0) "${formatKb(m.storageUsedKb)} / ${formatKb(m.storageTotalKb)}" else "Tidak tersedia",
                    icon = Icons.Rounded.Storage,
                    color = c.success,
                    progress = m?.storagePercent?.let { (it / 100.0).toFloat() },
                    modifier = Modifier.weight(1f),
                )
            }

            GradientButton(
                text = "1 KLIK OPTIMIZE",
                subtitle = "Scan → tindakan aman → verifikasi hasil",
                icon = Icons.Rounded.Bolt,
                onClick = { onNavigate("optimize") },
            )

            SectionCard(
                title = "Alat Cepat",
                subtitle = "Debloat, thermal, USB, backup, restore, laporan",
                icon = Icons.Rounded.Bolt,
            ) {
                val tools = listOf(
                    QuickTool("Debloat APK", "Nonaktifkan bloat dengan aman", Icons.Rounded.DeleteSweep, c.orange, "debloat"),
                    QuickTool("Thermal & Performa", "Pantau suhu dan grafik", Icons.Rounded.DeviceThermostat, c.danger, "thermal"),
                    QuickTool("USB Bluetooth", "Diagnosis dongle OTG", Icons.Rounded.Bluetooth, c.blue, "bluetooth"),
                    QuickTool("Backup Partisi", "Image + checksum", Icons.Rounded.Backup, c.success, "backup"),
                    QuickTool("Restore Partisi", "Validasi ketat dulu", Icons.Rounded.Restore, c.purple, "restore"),
                    QuickTool("Log & Laporan", "Riwayat dan ekspor", Icons.Rounded.Description, c.navy, "logs"),
                )
                for (row in tools.chunked(2)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        for (tool in row) {
                            QuickToolCard(
                                tool = tool,
                                modifier = Modifier.weight(1f),
                                onClick = { onNavigate(tool.route) },
                            )
                        }
                    }
                }
            }

            val lastLog = logs.firstOrNull()
            if (lastLog != null) {
                SectionCard(title = "Aktivitas Terakhir", icon = Icons.Rounded.Description) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(lastLog.action, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                "${formatShortTime(lastLog.timestamp)} • ${lastLog.result} • ${lastLog.message}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                                maxLines = 2,
                            )
                        }
                        StatusChip(
                            text = lastLog.status,
                            color = when (lastLog.status) {
                                "SELESAI" -> c.success
                                "GAGAL" -> c.danger
                                else -> c.warning
                            },
                        )
                    }
                }
            }

            InlineMessage(
                text = "Aplikasi tidak menjalankan perintah berisiko tanpa persetujuan. Restore hanya aktif setelah model, board, fingerprint, partisi, ukuran, dan SHA-256 cocok.",
                type = MessageType.INFO,
            )
        }
    }
}

private data class QuickTool(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val color: Color,
    val route: String,
)

@Composable
private fun QuickToolCard(tool: QuickTool, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = StbTheme.colors
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(c.surfaceAlt)
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(tool.color.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(tool.icon, contentDescription = null, tint = tool.color, modifier = Modifier.size(20.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(tool.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, fontWeight = FontWeight.Bold, maxLines = 2)
        Text(tool.subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 2)
    }
}
