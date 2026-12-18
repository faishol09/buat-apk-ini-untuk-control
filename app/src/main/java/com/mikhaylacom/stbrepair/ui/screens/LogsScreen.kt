package com.mikhaylacom.stbrepair.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.ConfirmDialog
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.components.formatDuration
import com.mikhaylacom.stbrepair.ui.theme.StbTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LogsScreen(vm: AppViewModel) {
    val c = StbTheme.colors
    val logs by vm.logs.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    var showClearConfirm by remember { mutableStateOf(false) }
    val stamp = remember { SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) }

    val reportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) vm.exportReport(uri)
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportLogsJson(uri)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "Laporan & Log",
                subtitle = "${logs.size} catatan aktivitas terbaru",
                icon = Icons.Rounded.History,
            ) {
                InlineMessage(
                    text = "Laporan TXT merangkum perangkat, metrik, package, partisi, USB/Bluetooth, backup, dan log. Log JSON berisi seluruh catatan aktivitas untuk analisis lanjutan.",
                    type = MessageType.INFO,
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    text = "Ekspor Laporan TXT",
                    icon = Icons.Rounded.Description,
                    onClick = { reportLauncher.launch("laporan_stb_$stamp.txt") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Ekspor Log JSON",
                    icon = Icons.Rounded.Description,
                    onClick = { jsonLauncher.launch("log_stb_$stamp.json") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Hapus Log",
                    icon = Icons.Rounded.DeleteSweep,
                    enabled = logs.isNotEmpty(),
                    danger = true,
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (logs.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.History,
                    title = "Belum Ada Log",
                    message = "Aktivitas koneksi, optimasi, debloat, backup, dan restore akan tercatat di sini setelah Anda menggunakannya.",
                )
            }
        }

        items(logs, key = { it.id }) { entry ->
            val statusColor = when (entry.status) {
                "SELESAI" -> c.success
                "GAGAL" -> c.danger
                "DIBATALKAN", "SEBAGIAN" -> c.warning
                else -> c.blue
            }
            SectionCard(
                title = entry.action,
                subtitle = formatTimestamp(entry.timestamp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    StatusChip(entry.status, statusColor)
                    if (entry.durationMs > 0) {
                        StatusChip(formatDuration(entry.durationMs), c.textSecondary)
                    }
                }
                Spacer(Modifier.height(6.dp))
                if (entry.result.isNotBlank()) {
                    Text(
                        text = entry.result,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = c.textPrimary,
                    )
                }
                if (entry.message.isNotBlank()) {
                    Text(
                        text = entry.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                if (entry.device.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Perangkat: ${entry.device}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        ConfirmDialog(
            title = "Hapus semua log?",
            text = "Seluruh ${logs.size} catatan aktivitas di perangkat ini akan dihapus permanen. File laporan yang sudah diekspor tidak terpengaruh.",
            confirmLabel = "Hapus Log",
            danger = true,
            onDismiss = { showClearConfirm = false },
            onConfirm = {
                showClearConfirm = false
                vm.clearLogs()
            },
        )
    }
}
