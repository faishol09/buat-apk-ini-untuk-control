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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.UsbDeviceInfo
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.theme.StbTheme

@Composable
fun BluetoothScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val bluetooth by vm.bluetooth.collectAsStateWithLifecycle()
    val loading by vm.bluetoothLoading.collectAsStateWithLifecycle()
    val connected = connection is ConnectionUiState.Connected && device != null

    LaunchedEffect(connected, bluetooth) {
        if (connected && bluetooth == null && !loading) {
            vm.loadBluetoothUsb()
        }
    }

    if (!connected) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                icon = Icons.Rounded.Bluetooth,
                title = "USB Bluetooth Dongle",
                message = "Hubungkan STB untuk mendeteksi perangkat USB/OTG, VID/PID, chipset, driver, dan status adapter Bluetooth.",
                actionLabel = "Hubungkan ke STB",
                onAction = { onNavigate("connection") },
            )
        }
        return
    }

    val info = bluetooth
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        SectionCard(
            title = "USB Bluetooth Dongle",
            subtitle = "Deteksi OTG dan diagnosis adapter STB",
            icon = Icons.Rounded.Usb,
            action = {
                IconButton(onClick = { vm.loadBluetoothUsb() }, enabled = !loading) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Scan ulang USB/Bluetooth", tint = c.blue)
                }
            },
        ) {
            if (loading && info == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = c.orange, strokeWidth = 2.5.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Memindai USB dan Bluetooth...", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                }
            } else if (info != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(
                        text = if (info.otgDetected) "Perangkat USB terdeteksi" else "Tidak ada perangkat USB",
                        color = if (info.otgDetected) c.success else c.warning,
                        icon = if (info.otgDetected) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip(
                        text = "Adapter: ${info.adapterState}",
                        color = when (info.adapterEnabled) {
                            true -> c.success
                            false -> c.warning
                            null -> c.textSecondary
                        },
                    )
                    StatusChip(
                        text = if (info.bluetoothServicePresent) "Layanan Bluetooth ada" else "Layanan Bluetooth tidak terdeteksi",
                        color = if (info.bluetoothServicePresent) c.success else c.warning,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    info.otgDetail.ifBlank {
                        if (info.otgDetected) "STB melaporkan perangkat USB aktif melalui OTG." else "Tidak ada perangkat USB non-hub yang terdeteksi. Periksa colokan OTG dan daya dongle."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textPrimary,
                )
                if (loading) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), color = c.orange, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Memperbarui...", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                    }
                }
            } else {
                SecondaryButton(
                    text = "Mulai Scan USB & Bluetooth",
                    icon = Icons.Rounded.Refresh,
                    onClick = { vm.loadBluetoothUsb() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (info != null) {
            SectionCard(
                title = "Perangkat USB Terdeteksi",
                subtitle = "${info.usbDevices.size} perangkat non-hub",
                icon = Icons.Rounded.Usb,
            ) {
                if (info.usbDevices.isEmpty()) {
                    InlineMessage(
                        text = "Tidak ada perangkat USB yang terdeteksi di /sys/bus/usb/devices. Jika dongle terpasang, coba port USB lain, pastikan daya OTG cukup, lalu reboot STB dengan dongle terpasang.",
                        type = MessageType.WARNING,
                    )
                } else {
                    info.usbDevices.forEach { usb ->
                        UsbDeviceCard(usb)
                    }
                }
            }

            SectionCard(
                title = "Bluetooth STB",
                subtitle = "Status adapter dan perangkat terpasang",
                icon = Icons.Rounded.Bluetooth,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusChip("Adapter ${info.adapterState}", when (info.adapterEnabled) {
                        true -> c.success
                        false -> c.warning
                        null -> c.textSecondary
                    })
                    StatusChip("${info.pairedDevices.size} perangkat terpasang", c.blue)
                }
                Spacer(Modifier.height(10.dp))
                if (info.pairedDevices.isEmpty()) {
                    Text(
                        "Tidak ada perangkat Bluetooth terpasang yang terbaca dari dumpsys bluetooth_manager.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textSecondary,
                    )
                } else {
                    info.pairedDevices.forEach { mac ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Bluetooth, contentDescription = null, tint = c.blue, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(mac, style = MaterialTheme.typography.bodyMedium.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace), color = c.textPrimary)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Catatan: daftar ini bergantung pada dukungan driver Bluetooth STB. Jika layanan Bluetooth tidak ada, dongle mungkin terdeteksi sebagai perangkat USB tetapi belum memiliki driver.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }

        SectionCard(
            title = "Panduan Diagnosis Dongle",
            subtitle = "Langkah aman di sisi STB",
            icon = Icons.Rounded.Warning,
            iconColor = c.warning,
        ) {
            val tips = listOf(
                "Pasang dongle Bluetooth pada port USB OTG yang menyediakan daya cukup; hindari hub tanpa catu daya.",
                "Jika VID/PID muncul tetapi Bluetooth nonaktif, aktifkan Bluetooth di Pengaturan STB dan restart layanan Bluetooth.",
                "Cocokkan chipset hasil deteksi (CSR, Realtek, Broadcom, MediaTek, Intel, Qualcomm) dengan dukungan driver kernel firmware STB.",
                "Jika tidak ada perangkat USB sama sekali, coba port USB lain, cabut-pasang dongle, lalu reboot STB dengan dongle terpasang.",
                "Aplikasi hanya membaca status via ADB dan tidak menginstal driver atau mengubah konfigurasi kernel.",
            )
            tips.forEachIndexed { index, tip ->
                Row(modifier = Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Text("${index + 1}.", style = MaterialTheme.typography.labelLarge, color = c.orange, modifier = Modifier.width(24.dp))
                    Text(tip, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun UsbDeviceCard(usb: UsbDeviceInfo) {
    val c = StbTheme.colors
    val bluetoothLike = usb.chipset.contains("Bluetooth", ignoreCase = true) ||
        usb.chipset.contains("CSR", ignoreCase = true) ||
        usb.chipset.contains("Realtek", ignoreCase = true) ||
        usb.chipset.contains("Broadcom", ignoreCase = true) ||
        usb.chipset.contains("MediaTek", ignoreCase = true) ||
        usb.chipset.contains("Intel", ignoreCase = true) ||
        usb.chipset.contains("Qualcomm", ignoreCase = true) ||
        usb.chipset.contains("Atheros", ignoreCase = true) ||
        usb.deviceClass.equals("e0", ignoreCase = true)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(Modifier)
            .padding(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    usb.productName.ifBlank { usb.chipset },
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "${usb.vidPid} • ${usb.manufacturer.ifBlank { "Manufacturer tidak tersedia" }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
            StatusChip(
                text = if (bluetoothLike) "Kandidat Bluetooth" else "Perangkat USB",
                color = if (bluetoothLike) c.blue else c.textSecondary,
            )
        }
        Spacer(Modifier.height(6.dp))
        Text("Chipset: ${usb.chipset}", style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
        Text("Driver: ${usb.driver.ifBlank { "Tidak terdeteksi" }}", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        Text("Class: ${usb.deviceClass.ifBlank { "-" }} • ${usb.sysfsPath}", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
    }
}
