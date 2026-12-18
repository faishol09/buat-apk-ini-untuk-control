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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.GradientButton
import com.mikhaylacom.stbrepair.ui.components.InfoRow
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.LabeledTextField
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.theme.StbTheme

@Composable
fun ConnectionScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val savedDevices by vm.savedDevices.collectAsStateWithLifecycle()
    var host by rememberSaveable { mutableStateOf(settings.lastHost) }
    var port by rememberSaveable { mutableStateOf(settings.lastPort) }
    val connecting = connection is ConnectionUiState.Connecting
    val connected = connection is ConnectionUiState.Connected

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard(
            title = "Koneksi ADB via IP",
            subtitle = "Terhubung langsung ke STB tanpa server ADB",
            icon = Icons.Rounded.Wifi,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LabeledTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = "IP STB",
                    placeholder = "192.168.1.100",
                    keyboardType = KeyboardType.Decimal,
                    enabled = !connecting,
                    modifier = Modifier.weight(1f),
                    leadingIcon = Icons.Rounded.Router,
                )
                LabeledTextField(
                    value = port,
                    onValueChange = { input -> port = input.filter { it.isDigit() }.take(5) },
                    label = "Port",
                    placeholder = "5555",
                    keyboardType = KeyboardType.Number,
                    enabled = !connecting,
                    modifier = Modifier.width(104.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            if (connecting) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = c.orange, strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        (connection as? ConnectionUiState.Connecting)?.stage ?: "Menghubungkan...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                }
            }
            if (connected) {
                SecondaryButton(
                    text = "Putuskan Koneksi",
                    icon = Icons.Rounded.LinkOff,
                    onClick = { vm.disconnect() },
                    danger = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (connecting) {
                SecondaryButton(
                    text = "Batalkan",
                    onClick = { vm.disconnect() },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                GradientButton(
                    text = "Hubungkan",
                    icon = Icons.Rounded.Link,
                    onClick = { vm.connect(host, port) },
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Hanya alamat IP jaringan lokal yang diizinkan. Port default ADB jaringan: 5555.",
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
        }

        when (val state = connection) {
            is ConnectionUiState.Error -> {
                InlineMessage(text = state.message, type = MessageType.ERROR)
            }
            is ConnectionUiState.Connected -> {
                val info = device
                if (info != null) {
                    SectionCard(
                        title = "STB Terhubung",
                        subtitle = "${info.connectedHost}:${info.connectedPort}",
                        icon = Icons.Rounded.CheckCircle,
                        iconColor = c.success,
                        action = { StatusChip("Aktif", c.success) },
                    ) {
                        Text(info.displayName, style = MaterialTheme.typography.headlineSmall, color = c.textPrimary, fontWeight = FontWeight.ExtraBold)
                        Spacer(Modifier.height(8.dp))
                        InfoRow("Android", info.androidLabel)
                        InfoRow("Manufacturer", info.manufacturer.ifBlank { "Tidak tersedia" })
                        InfoRow("Board/Platform", listOf(info.board, info.platform, info.hardware).filter { it.isNotBlank() }.distinct().joinToString(" • "))
                        InfoRow("IP STB", info.deviceIp.ifBlank { "Tidak terdeteksi" })
                        InfoRow("Serial", info.serial.ifBlank { "Tidak tersedia" }, mono = true)
                        InfoRow("Fingerprint", info.fingerprint.ifBlank { "Tidak tersedia" }, mono = true)
                        InfoRow("Root", if (info.rootAvailable) "Tersedia — ${info.rootMessage}" else "Tidak tersedia — ${info.rootMessage}")
                        InfoRow("Shell", if (info.shellV2) "shell_v2" else "shell v1")
                        Spacer(Modifier.height(10.dp))
                        GradientButton(
                            text = "Buka Beranda",
                            onClick = { onNavigate("dashboard") },
                        )
                    }
                } else {
                    SectionCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp), color = c.orange, strokeWidth = 2.5.dp)
                            Spacer(Modifier.width(10.dp))
                            Text("Memindai perangkat...", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                        }
                    }
                }
            }
            else -> Unit
        }

        SectionCard(
            title = "Perangkat Tersimpan",
            subtitle = if (settings.saveDevices) "Opsional • daftar tersimpan di perangkat" else "Penyimpanan daftar perangkat sedang nonaktif",
            icon = Icons.Rounded.PhoneAndroid,
        ) {
            if (!settings.saveDevices) {
                InlineMessage(
                    text = "Aktifkan “Simpan daftar perangkat” di Pengaturan bila ingin menyimpan IP STB untuk koneksi berikutnya.",
                    type = MessageType.INFO,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Buka Pengaturan",
                    onClick = { onNavigate("settings") },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else if (savedDevices.isEmpty()) {
                Text(
                    "Belum ada perangkat tersimpan. Perangkat akan tersimpan setelah koneksi berhasil.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            } else {
                savedDevices.forEach { saved ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(saved.label, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, fontWeight = FontWeight.Bold)
                            Text(
                                "${saved.address}:${saved.port} • ${saved.model.ifBlank { "STB" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            Text(
                                "Terakhir: ${formatDate(saved.lastConnectedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                        SecondaryButton(
                            text = "Hubungkan",
                            enabled = !connecting,
                            onClick = {
                                host = saved.address
                                port = saved.port.toString()
                                vm.connect(saved.address, saved.port.toString())
                            },
                        )
                        IconButton(onClick = { vm.deleteSavedDevice(saved.address, saved.port) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Hapus perangkat", tint = c.danger)
                        }
                    }
                }
            }
        }

        SectionCard(
            title = "Panduan STB B860H",
            subtitle = "Persiapan sebelum menghubungkan",
            icon = Icons.Rounded.Router,
        ) {
            val steps = listOf(
                "Sambungkan HP dan STB ke jaringan lokal yang sama (Wi-Fi/router yang sama).",
                "Aktifkan ADB via jaringan di STB. Port umum ADB jaringan adalah 5555.",
                "Cari IP STB di menu jaringan STB atau daftar klien router, lalu masukkan di kolom IP STB.",
                "Saat pertama terhubung, dialog “Izinkan debugging USB?” dapat muncul di TV. Pilih Izinkan dan centang selalu izinkan.",
                "Jika muncul “menunggu persetujuan”, setujui di STB lalu hubungkan ulang. Jangan gunakan jaringan publik.",
            )
            steps.forEachIndexed { index, step ->
                Row(modifier = Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Text(
                        "${index + 1}.",
                        style = MaterialTheme.typography.labelLarge,
                        color = c.orange,
                        modifier = Modifier.width(24.dp),
                    )
                    Text(step, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(8.dp))
            InlineMessage(
                text = "Kunci ADB dibuat di HP dan disimpan di penyimpanan privat aplikasi. Kunci tidak pernah ditulis ke log atau laporan.",
                type = MessageType.INFO,
            )
        }
    }
}
