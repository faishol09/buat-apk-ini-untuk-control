package com.mikhaylacom.stbrepair.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.BuildConfig
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.ConfirmDialog
import com.mikhaylacom.stbrepair.ui.components.InfoRow
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.theme.StbTheme

@Composable
fun SettingsScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val context = LocalContext.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val connection by vm.connection.collectAsStateWithLifecycle()
    val savedDevices by vm.savedDevices.collectAsStateWithLifecycle()
    var showClearDevices by remember { mutableStateOf(false) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            vm.setBackupFolder(uri)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "Tampilan",
                subtitle = "Tema terang adalah bawaan aplikasi",
                icon = Icons.Rounded.Settings,
            ) {
                val themes = listOf(
                    Triple("light", "Terang", Icons.Rounded.LightMode),
                    Triple("dark", "Gelap", Icons.Rounded.DarkMode),
                    Triple("system", "Ikuti Sistem", Icons.Rounded.PhoneAndroid),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    themes.forEach { (mode, label, icon) ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { vm.setTheme(mode) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = {
                                Icon(icon, contentDescription = null, modifier = Modifier.height(18.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.orangeBg,
                                selectedLabelColor = c.orangeDark,
                                selectedLeadingIconColor = c.orangeDark,
                                labelColor = c.textSecondary,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Interval pembaruan metrik termal & perangkat",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(2, 5, 10, 30).forEach { sec ->
                        FilterChip(
                            selected = settings.pollIntervalSec == sec,
                            onClick = { vm.setPollInterval(sec) },
                            label = { Text("$sec detik", style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.orangeBg,
                                selectedLabelColor = c.orangeDark,
                                labelColor = c.textSecondary,
                            ),
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Penyimpanan & Backup",
                subtitle = "Folder tujuan file backup partisi",
                icon = Icons.Rounded.Storage,
            ) {
                InfoRow("Folder backup", settings.backupFolderLabel)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = if (settings.backupFolderUri == null) "Pilih Folder" else "Ganti Folder",
                        icon = Icons.Rounded.FolderOpen,
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier.weight(1f),
                    )
                    if (settings.backupFolderUri != null) {
                        SecondaryButton(
                            text = "Hapus",
                            danger = true,
                            onClick = { vm.setBackupFolder(null) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Peringatan ruang penyimpanan minimum sebelum backup",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.textPrimary,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    listOf(256, 512, 1024, 2048).forEach { mb ->
                        val label = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
                        FilterChip(
                            selected = settings.storageReminderMb == mb,
                            onClick = { vm.setStorageReminder(mb) },
                            label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.orangeBg,
                                selectedLabelColor = c.orangeDark,
                                labelColor = c.textSecondary,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Backup ditolak bila ruang kosong di folder tujuan kurang dari ukuran partisi terpilih ditambah batas ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }

        item {
            SectionCard(
                title = "Keamanan & Kenyamanan",
                icon = Icons.Rounded.Security,
            ) {
                SwitchRow(
                    title = "Simpan daftar perangkat",
                    subtitle = "Menyimpan alamat IP dan identitas STB yang pernah terhubung di perangkat ini.",
                    checked = settings.saveDevices,
                    onCheckedChange = { vm.setSaveDevices(it) },
                )
                if (savedDevices.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Hapus Daftar Perangkat (${savedDevices.size})",
                        icon = Icons.Rounded.DeleteSweep,
                        danger = true,
                        onClick = { showClearDevices = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(Modifier.height(10.dp))
                SwitchRow(
                    title = "Konfirmasi tindakan berisiko",
                    subtitle = "Tampilkan dialog konfirmasi sebelum menonaktifkan package atau memulai backup.",
                    checked = settings.confirmRisky,
                    onCheckedChange = { vm.setConfirmRisky(it) },
                )
            }
        }

        if (connection is ConnectionUiState.Connected && device != null) {
            item {
                SectionCard(
                    title = "Koneksi Aktif",
                    subtitle = device?.identitySummary,
                    icon = Icons.Rounded.Bluetooth,
                ) {
                    InfoRow("Host", "${device?.connectedHost}:${device?.connectedPort}")
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(
                        text = "Putuskan Koneksi",
                        icon = Icons.Rounded.LinkOff,
                        danger = true,
                        onClick = { vm.disconnect() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        item {
            SectionCard(
                title = "Tentang Aplikasi",
                icon = Icons.Rounded.Info,
            ) {
                InfoRow("Nama", "Mikhaylacomp STB Repair Mobile")
                InfoRow("Versi", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoRow("Package", BuildConfig.APPLICATION_ID)
                InfoRow("Protokol ADB", BuildConfig.ADB_HOST_VERSION)
                InfoRow("Min SDK", "24")
                InfoRow("Target SDK", "35")
                Spacer(Modifier.height(8.dp))
                InlineMessage(
                    text = "Aplikasi terhubung ke port ADB TCP STB B860H langsung dari HP di jaringan lokal tanpa server ADB eksternal. Kunci host ADB disimpan di penyimpanan privat aplikasi. Tidak ada telemetri atau pengiriman data ke internet.",
                    type = MessageType.INFO,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Hanya gunakan pada STB milik Anda sendiri di jaringan yang tepercaya.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
                Spacer(Modifier.height(8.dp))
                SecondaryButton(
                    text = "Buka Panduan Koneksi",
                    icon = Icons.Rounded.PhoneAndroid,
                    onClick = { onNavigate("connection") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showClearDevices) {
        ConfirmDialog(
            title = "Hapus daftar perangkat?",
            text = "Semua ${savedDevices.size} perangkat tersimpan akan dihapus dari daftar. Koneksi aktif tidak terputus.",
            confirmLabel = "Hapus",
            danger = true,
            onDismiss = { showClearDevices = false },
            onConfirm = {
                showClearDevices = false
                vm.clearSavedDevices()
            },
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = StbTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = c.textSecondary,
            )
        }
        Spacer(Modifier.height(4.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                checkedTrackColor = c.orange,
            ),
        )
    }
}
