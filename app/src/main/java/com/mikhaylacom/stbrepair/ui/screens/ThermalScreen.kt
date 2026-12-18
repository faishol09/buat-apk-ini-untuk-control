package com.mikhaylacom.stbrepair.ui.screens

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeviceThermostat
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.Metrics
import com.mikhaylacom.stbrepair.data.formatKb
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.CircularGauge
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.InfoRow
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.MetricTile
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.components.ThermalChart
import com.mikhaylacom.stbrepair.ui.components.formatPercent
import com.mikhaylacom.stbrepair.ui.components.formatTemperature
import com.mikhaylacom.stbrepair.ui.theme.StbTheme
import java.util.Locale

@Composable
fun ThermalScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val metrics by vm.metrics.collectAsStateWithLifecycle()
    val history by vm.thermalHistory.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val connected = connection is ConnectionUiState.Connected && device != null

    if (!connected) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                icon = Icons.Rounded.DeviceThermostat,
                title = "Thermal & Performa",
                message = "Hubungkan STB untuk memantau suhu, beban CPU, RAM, storage, dan riwayat grafik secara langsung.",
                actionLabel = "Hubungkan ke STB",
                onAction = { onNavigate("connection") },
            )
        }
        return
    }

    val m = metrics
    val temp = m?.temperatureC
    val tempStatus = when {
        temp == null -> Triple("Tidak tersedia", c.textSecondary, "Sensor suhu tidak terbaca")
        temp >= 70.0 -> Triple("Panas", c.danger, "Perlu perhatian")
        temp >= 60.0 -> Triple("Hangat", c.warning, "Pantau pendinginan")
        else -> Triple("Normal", c.success, "Dalam batas wajar")
    }
    val tempColor = when {
        temp == null -> c.textSecondary
        temp >= 70.0 -> c.danger
        temp >= 60.0 -> c.warning
        else -> c.orange
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard(
            title = "Thermal & Performa",
            subtitle = "Pemantauan langsung, bukan kontrol paksa",
            icon = Icons.Rounded.DeviceThermostat,
            action = {
                IconButton(onClick = { vm.refreshMetrics() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Segarkan metrik", tint = c.blue)
                }
            },
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularGauge(
                    value = ((temp ?: 0.0) / 100.0).toFloat(),
                    centerTop = "SUHU",
                    centerMain = temp?.let { String.format(Locale.US, "%.1f°", it) } ?: "—",
                    centerBottom = tempStatus.first,
                    color = tempColor,
                    size = 142.dp,
                )
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    StatusChip(tempStatus.first, tempStatus.second)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (m?.primaryThermalType.isNullOrBlank()) "Zona sensor tidak diketahui" else "Zona: ${m?.primaryThermalType}",
                        style = MaterialTheme.typography.titleSmall,
                        color = c.textPrimary,
                    )
                    Text(tempStatus.third, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Diperbarui ${formatShortTime(m?.capturedAt ?: System.currentTimeMillis())}",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textSecondary,
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                title = "Beban CPU",
                value = formatPercent(m?.cpuLoadPercent),
                subtitle = m?.cpuFrequencyMhz?.let { "≈ ${String.format(Locale.US, "%.0f", it)} MHz" } ?: "${m?.coreCount ?: 0} core",
                icon = Icons.Rounded.Speed,
                color = c.blue,
                progress = m?.cpuLoadPercent?.let { (it / 100.0).toFloat() },
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "RAM",
                value = formatPercent(m?.ramPercent),
                subtitle = "${formatKb(m?.ramUsedKb ?: 0)} / ${formatKb(m?.ramTotalKb ?: 0)}",
                icon = Icons.Rounded.Memory,
                color = c.purple,
                progress = m?.ramPercent?.let { (it / 100.0).toFloat() },
                modifier = Modifier.weight(1f),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            MetricTile(
                title = "Storage /data",
                value = formatPercent(m?.storagePercent),
                subtitle = "${formatKb(m?.storageUsedKb ?: 0)} / ${formatKb(m?.storageTotalKb ?: 0)}",
                icon = Icons.Rounded.Storage,
                color = c.success,
                progress = m?.storagePercent?.let { (it / 100.0).toFloat() },
                modifier = Modifier.weight(1f),
            )
            MetricTile(
                title = "Sensor Termal",
                value = "${m?.thermalZones?.count { it.temperatureC != null } ?: 0}",
                subtitle = "zona terbaca",
                icon = Icons.Rounded.DeviceThermostat,
                color = c.orange,
                modifier = Modifier.weight(1f),
            )
        }

        SectionCard(
            title = "Grafik Riwayat",
            subtitle = "Auto-refresh tiap ${settings.pollIntervalSec} detik • ${history.size} sampel",
            icon = Icons.Rounded.Speed,
        ) {
            ThermalChart(samples = history, modifier = Modifier.fillMaxWidth())
        }

        SectionCard(
            title = "Zona Termal",
            subtitle = "Dibaca dari /sys/class/thermal",
            icon = Icons.Rounded.DeviceThermostat,
        ) {
            val zones = m?.thermalZones.orEmpty()
            if (zones.isEmpty()) {
                Text("Tidak ada zona termal yang terbaca pada STB ini.", style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
            } else {
                zones.forEach { zone ->
                    InfoRow(
                        label = zone.type,
                        value = zone.temperatureC?.let { formatTemperature(it) } ?: "Tidak valid (${zone.rawValue})",
                        valueColor = if ((zone.temperatureC ?: 0.0) >= 70.0) c.danger else c.textPrimary,
                    )
                }
            }
        }

        SectionCard(
            title = "Saran Aman",
            subtitle = "Berdasarkan metrik terakhir",
            icon = Icons.Rounded.Warning,
            iconColor = c.warning,
        ) {
            val suggestions = buildSuggestions(m)
            suggestions.forEach { suggestion ->
                Row(modifier = Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Text("•", color = c.orange, fontWeight = FontWeight.Bold, modifier = Modifier.width(16.dp))
                    Text(suggestion, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            InlineMessage(
                text = "Aplikasi tidak menurunkan voltase, mengubah governor CPU, atau mematikan komponen secara paksa. Saran di atas hanya informasi tindakan manual yang aman.",
                type = MessageType.INFO,
            )
        }
    }
}

private fun buildSuggestions(m: Metrics?): List<String> {
    if (m == null) return listOf("Tekan segarkan untuk mengambil metrik terbaru dari STB.")
    val list = mutableListOf<String>()
    val temp = m.temperatureC
    when {
        temp == null -> list.add("Sensor suhu tidak tersedia. Gunakan ventilasi yang baik dan pantau beban CPU/RAM.")
        temp >= 70.0 -> list.add("Suhu ${formatTemperature(temp)} tergolong panas. Matikan STB sebentar, perbaiki sirkulasi udara, bersihkan debu, dan hindari menutup casing.")
        temp >= 60.0 -> list.add("Suhu ${formatTemperature(temp)} hangat. Pastikan STB tidak tertutup benda lain dan memiliki ruang udara di sekelilingnya.")
        else -> list.add("Suhu ${formatTemperature(temp)} dalam batas wajar.")
    }
    val cpu = m.cpuLoadPercent
    if (cpu != null && cpu >= 80.0) {
        list.add("Beban CPU tinggi (${formatPercent(cpu)}). Tutup aplikasi latar belakang atau jalankan Optimasi 1 Klik.")
    }
    val ram = m.ramPercent
    if (ram != null && ram >= 85.0) {
        list.add("RAM hampir penuh (${formatPercent(ram)}). Hentikan aplikasi latar belakang atau restart STB saat tidak digunakan.")
    }
    val storage = m.storagePercent
    if (storage != null && storage >= 90.0) {
        list.add("Penyimpanan /data hampir penuh (${formatPercent(storage)}). Bersihkan cache aplikasi atau pindahkan file media.")
    }
    if (list.size == 1) {
        list.add("Tidak ada beban berlebih yang terdeteksi dari metrik saat ini.")
    }
    return list
}
