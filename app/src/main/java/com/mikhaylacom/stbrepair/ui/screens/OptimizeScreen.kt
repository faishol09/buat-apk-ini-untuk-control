package com.mikhaylacom.stbrepair.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.Metrics
import com.mikhaylacom.stbrepair.data.OptimizeAction
import com.mikhaylacom.stbrepair.data.OptimizeStepResult
import com.mikhaylacom.stbrepair.data.formatKb
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.ConfirmDialog
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.GradientButton
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.components.formatDuration
import com.mikhaylacom.stbrepair.ui.components.formatPercent
import com.mikhaylacom.stbrepair.ui.components.formatTemperature
import com.mikhaylacom.stbrepair.ui.theme.StbTheme

@Composable
fun OptimizeScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val state by vm.optimize.collectAsStateWithLifecycle()
    var showConfirm by remember { mutableStateOf(false) }
    val connected = connection is ConnectionUiState.Connected && device != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (!connected) {
            EmptyStateCard(
                icon = Icons.Rounded.Bolt,
                title = "Optimasi 1 Klik",
                message = "Hubungkan STB terlebih dahulu. Optimasi hanya berjalan setelah scan kondisi perangkat dan persetujuan rencana tindakan.",
                actionLabel = "Hubungkan ke STB",
                onAction = { onNavigate("connection") },
            )
            return@Column
        }

        SectionCard(
            title = "Optimasi 1 Klik",
            subtitle = "Terpandu, aman, dan bisa diverifikasi",
            icon = Icons.Rounded.Bolt,
        ) {
            Text(
                "Aplikasi memindai kondisi STB, menampilkan rencana tindakan, menjalankan hanya tindakan yang Anda centang, lalu membandingkan metrik sebelum dan sesudah.",
                style = MaterialTheme.typography.bodyMedium,
                color = c.textPrimary,
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusChip("Suhu ${formatTemperature(metrics?.temperatureC)}", c.orange)
                StatusChip("CPU ${formatPercent(metrics?.cpuLoadPercent)}", c.blue)
                StatusChip("RAM ${formatPercent(metrics?.ramPercent)}", c.purple)
            }
        }

        SectionCard(
            title = "Rencana Tindakan",
            subtitle = "Centang tindakan yang akan dijalankan",
            icon = Icons.Rounded.Speed,
        ) {
            OptimizeAction.entries.forEach { action ->
                val checked = action in state.selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = !state.running) { vm.toggleOptimizeAction(action) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { if (!state.running) vm.toggleOptimizeAction(action) },
                        enabled = !state.running,
                        colors = CheckboxDefaults.colors(checkedColor = c.orange),
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(actionIcon(action), contentDescription = null, tint = c.orange, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(action.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(action.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                        Spacer(Modifier.height(4.dp))
                        StatusChip(action.risk, c.success)
                    }
                }
            }
        }

        GradientButton(
            text = if (state.running) "Optimasi sedang berjalan..." else "Mulai Optimasi",
            subtitle = if (state.running) null else "${state.selected.size} tindakan dipilih • konfirmasi sebelum dijalankan",
            icon = Icons.Rounded.Bolt,
            enabled = state.selected.isNotEmpty() && !state.running,
            onClick = { showConfirm = true },
        )

        if (state.running) {
            SectionCard(title = "Sedang Berjalan", subtitle = "Jangan tutup aplikasi atau putuskan koneksi", icon = Icons.Rounded.Refresh) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    color = c.orange,
                    trackColor = c.border,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    state.currentAction?.let { "Menjalankan: ${it.title}" } ?: "Menyiapkan optimasi...",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                )
                if (state.steps.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    state.steps.forEach { step -> StepRow(step) }
                }
            }
        }

        if (state.finished) {
            SectionCard(
                title = "Hasil Optimasi",
                subtitle = "Metrik sebelum dan sesudah",
                icon = Icons.Rounded.CheckCircle,
                iconColor = if (state.error == null) c.success else c.danger,
            ) {
                if (state.error != null) {
                    InlineMessage(state.error!!, MessageType.ERROR)
                    Spacer(Modifier.height(10.dp))
                }
                state.steps.forEach { step -> StepRow(step) }
                Spacer(Modifier.height(10.dp))
                Text("Perbandingan Metrik", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Spacer(Modifier.height(6.dp))
                ComparisonRow("Suhu", formatTemperature(state.before?.temperatureC), formatTemperature(state.after?.temperatureC))
                ComparisonRow("Beban CPU", formatPercent(state.before?.cpuLoadPercent), formatPercent(state.after?.cpuLoadPercent))
                ComparisonRow("RAM", formatPercent(state.before?.ramPercent), formatPercent(state.after?.ramPercent))
                ComparisonRow(
                    "RAM terpakai",
                    state.before?.let { formatKb(it.ramUsedKb) } ?: "—",
                    state.after?.let { formatKb(it.ramUsedKb) } ?: "—",
                )
                ComparisonRow(
                    "Storage /data",
                    state.before?.let { formatKb(it.storageUsedKb) } ?: "—",
                    state.after?.let { formatKb(it.storageUsedKb) } ?: "—",
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Hasil optimasi tidak menjamin penurunan suhu atau beban tertentu; nilai di atas adalah pembacaan nyata STB setelah tindakan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(
                        text = "Kembali ke Beranda",
                        onClick = { onNavigate("dashboard") },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "Atur Ulang",
                        icon = Icons.Rounded.Refresh,
                        onClick = { vm.resetOptimize() },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        InlineMessage(
            text = "Tidak ada perintah berisiko seperti drop caches, mengubah governor CPU, atau mematikan paksa komponen. Semua tindakan dapat dikembalikan.",
            type = MessageType.INFO,
        )
    }

    if (showConfirm) {
        val selected = state.selected.toList()
        ConfirmDialog(
            title = "Jalankan Optimasi?",
            text = "Tindakan berikut akan dijalankan pada STB. Metrik sebelum dan sesudah akan dicatat di log.",
            confirmLabel = "Jalankan",
            onConfirm = {
                showConfirm = false
                vm.startOptimize()
            },
            onDismiss = { showConfirm = false },
            content = {
                Column {
                    selected.forEach { action ->
                        Text("• ${action.title}", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, fontWeight = FontWeight.SemiBold)
                        Text("   ${action.risk}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Sebelum: Suhu ${formatTemperature(metrics?.temperatureC)} • CPU ${formatPercent(metrics?.cpuLoadPercent)} • RAM ${formatPercent(metrics?.ramPercent)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            },
        )
    }
}

private fun actionIcon(action: OptimizeAction): ImageVector = when (action) {
    OptimizeAction.TRIM_CACHE -> Icons.Rounded.DeleteSweep
    OptimizeAction.KILL_BACKGROUND -> Icons.Rounded.Memory
    OptimizeAction.REDUCE_ANIMATION -> Icons.Rounded.Speed
}

@Composable
private fun StepRow(step: OptimizeStepResult) {
    val c = StbTheme.colors
    val ok = step.status == "SELESAI"
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
            contentDescription = null,
            tint = if (ok) c.success else c.danger,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(step.action.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, modifier = Modifier.weight(1f))
                Text(step.status, style = MaterialTheme.typography.labelSmall, color = if (ok) c.success else c.danger, fontWeight = FontWeight.Bold)
            }
            Text(step.message, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Text(formatDuration(step.durationMs), style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
        }
    }
}

@Composable
private fun ComparisonRow(label: String, before: String, after: String) {
    val c = StbTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.weight(1f))
        Text(before, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        Text("  →  ", style = MaterialTheme.typography.bodyMedium, color = c.orange)
        Text(after, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, fontWeight = FontWeight.Bold)
    }
}
