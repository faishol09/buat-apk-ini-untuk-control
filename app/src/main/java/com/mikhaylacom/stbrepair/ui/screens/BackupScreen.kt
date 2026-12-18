package com.mikhaylacom.stbrepair.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.formatBytes
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.ConfirmDialog
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.GradientButton
import com.mikhaylacom.stbrepair.ui.components.InfoRow
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.ProgressBar
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.theme.StbTheme

@Composable
fun BackupScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val context = LocalContext.current
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val partitions by vm.partitions.collectAsStateWithLifecycle()
    val backup by vm.backup.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val history by vm.backups.collectAsStateWithLifecycle()
    var showConfirm by remember { mutableStateOf(false) }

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

    val connected = connection is ConnectionUiState.Connected && device != null
    val rootOk = device?.rootAvailable == true

    LaunchedEffect(connected, rootOk) {
        if (connected && rootOk && partitions.isEmpty() && !backup.loadingPartitions && !backup.running) {
            vm.loadPartitions()
        }
    }

    if (!connected) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                icon = Icons.Rounded.Storage,
                title = "Backup Partisi STB",
                message = "Hubungkan STB terlebih dahulu untuk membaca daftar partisi dan mencadangkan image partisi ke folder pilihan Anda di HP.",
                actionLabel = "Hubungkan ke STB",
                onAction = { onNavigate("connection") },
            )
        }
        return
    }

    if (!rootOk) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            SectionCard(title = "Akses Root Diperlukan", icon = Icons.Rounded.Storage) {
                InlineMessage(
                    text = "Backup partisi membaca blok perangkat /dev/block, sehingga memerlukan akses root (su) di STB. ${device?.rootMessage?.takeIf { it.isNotBlank() } ?: ""}",
                    type = MessageType.WARNING,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "Pastikan STB B860H sudah memiliki akses root (misalnya lewat firmware yang mendukung su), lalu pindai ulang perangkat.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.textSecondary,
                )
            }
        }
        return
    }

    val selected = partitions.filter { it.name in backup.selectedPartitions }
    val selectedBytes = selected.sumOf { it.sizeBytes }
    val folderUri = settings.backupFolderUri

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "Folder Backup",
                subtitle = settings.backupFolderLabel,
                icon = Icons.Rounded.Folder,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = if (folderUri == null) "Pilih Folder" else "Ganti Folder",
                        icon = Icons.Rounded.FolderOpen,
                        enabled = !backup.running,
                        onClick = { folderPicker.launch(null) },
                        modifier = Modifier.weight(1f),
                    )
                    if (folderUri != null) {
                        SecondaryButton(
                            text = "Hapus",
                            enabled = !backup.running,
                            danger = true,
                            onClick = { vm.setBackupFolder(null) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "File image (.img) dan metadata (.meta.json) disimpan di folder yang dipilih melalui penyimpanan dokumen Android.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }

        item {
            SectionCard(
                title = "Daftar Partisi",
                subtitle = if (backup.loadingPartitions) "Membaca daftar partisi..." else "${partitions.size} partisi terdeteksi",
                icon = Icons.Rounded.Storage,
                action = {
                    IconButton(
                        onClick = { vm.loadPartitions() },
                        enabled = !backup.loadingPartitions && !backup.running,
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang partisi", tint = c.blue)
                    }
                },
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = "Pilih Semua",
                        icon = Icons.Rounded.CheckCircle,
                        enabled = !backup.running && partitions.any { it.readable },
                        onClick = { vm.selectAllReadablePartitions() },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "Kosongkan",
                        enabled = !backup.running && backup.selectedPartitions.isNotEmpty(),
                        onClick = { vm.clearPartitionSelection() },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (backup.loadingPartitions) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = c.orange,
                        trackColor = c.border,
                    )
                }
                if (partitions.isEmpty() && !backup.loadingPartitions) {
                    Spacer(Modifier.height(10.dp))
                    InlineMessage(
                        text = "Daftar partisi belum tersedia. Tekan tombol muat ulang atau periksa akses root pada STB.",
                        type = MessageType.WARNING,
                    )
                }
            }
        }

        if (partitions.isNotEmpty()) {
            items(partitions, key = { it.name }) { partition ->
                val checked = partition.name in backup.selectedPartitions
                val canSelect = partition.readable && !backup.running
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(enabled = canSelect) { vm.togglePartitionSelection(partition.name) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { if (canSelect) vm.togglePartitionSelection(partition.name) },
                        enabled = canSelect,
                        colors = CheckboxDefaults.colors(checkedColor = c.orange),
                    )
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = partition.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (partition.readable) c.textPrimary else c.textSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = formatBytes(partition.sizeBytes),
                                style = MaterialTheme.typography.labelMedium,
                                color = c.textSecondary,
                            )
                        }
                        Text(
                            text = partition.blockPath,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = c.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!partition.readable) StatusChip("Tidak dapat dibaca", c.danger)
                            if (!partition.restoreAllowed) StatusChip("Restore diblokir", c.warning)
                            if (partition.readable && partition.restoreAllowed) StatusChip("Bisa dibackup & direstore", c.success)
                        }
                        if (partition.note.isNotBlank()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = partition.note,
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Mulai Backup",
                subtitle = "${selected.size} partisi dipilih • ${formatBytes(selectedBytes)}",
                icon = Icons.Rounded.Storage,
            ) {
                if (!backup.running) {
                    GradientButton(
                        text = "Mulai Backup",
                        icon = Icons.Rounded.Storage,
                        enabled = selected.isNotEmpty() && folderUri != null && !backup.loadingPartitions,
                        subtitle = when {
                            folderUri == null -> "Pilih folder backup terlebih dahulu"
                            selected.isEmpty() -> "Pilih minimal satu partisi"
                            else -> "Cadangkan image + metadata SHA-256"
                        },
                        onClick = { showConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                backup.error?.takeIf { it.isNotBlank() && !backup.running }?.let { error ->
                    Spacer(Modifier.height(10.dp))
                    InlineMessage(text = error, type = MessageType.ERROR)
                }
            }
        }

        if (backup.running) {
            item {
                val fraction = if (backup.totalBytes > 0) {
                    (backup.progressBytes.toFloat() / backup.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                SectionCard(
                    title = "Backup Berjalan",
                    subtitle = backup.currentPartition ?: "Menyiapkan...",
                    icon = Icons.Rounded.Storage,
                ) {
                    InlineMessage(
                        text = "Jangan menutup aplikasi dan jaga koneksi Wi-Fi tetap tersambung ke STB selama backup berlangsung.",
                        type = MessageType.WARNING,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = backup.stage.ifBlank { "Memproses..." },
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.textPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    ProgressBar(progress = fraction, color = c.orange)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${formatBytes(backup.progressBytes)} / ${formatBytes(backup.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        Text(
                            text = "${(fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        text = if (backup.cancelRequested) "Membatalkan..." else "Batalkan Backup",
                        enabled = !backup.cancelRequested,
                        danger = true,
                        onClick = { vm.cancelBackup() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (backup.results.isNotEmpty() && !backup.running) {
            item {
                SectionCard(
                    title = "Hasil Backup",
                    subtitle = "${backup.results.count { it.success }} berhasil • ${backup.results.count { !it.success }} gagal",
                    icon = Icons.Rounded.History,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        backup.results.forEach { item ->
                            Row(verticalAlignment = Alignment.Top) {
                                Icon(
                                    imageVector = if (item.success) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                                    contentDescription = if (item.success) "Berhasil" else "Gagal",
                                    tint = if (item.success) c.success else c.danger,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = item.partitionName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = c.textPrimary,
                                    )
                                    if (item.fileName.isNotBlank()) {
                                        Text(
                                            text = item.fileName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                    if (item.metaName.isNotBlank()) {
                                        Text(
                                            text = item.metaName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                    if (item.success) {
                                        Text(
                                            text = "${formatBytes(item.sizeBytes)} • SHA-256 ${item.sha256.take(16)}…",
                                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                            color = c.textSecondary,
                                        )
                                    } else if (item.message.isNotBlank()) {
                                        Text(
                                            text = item.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.danger,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                SectionCard(
                    title = "Riwayat Backup",
                    subtitle = "${history.size} catatan backup di perangkat ini",
                    icon = Icons.Rounded.History,
                ) {
                    Text(
                        text = "Catatan riwayat hanya menampilkan lokasi file pada folder penyimpanan yang dipilih. File tetap berada di folder tersebut meskipun riwayat dihapus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
            items(history, key = { it.id }) { entry ->
                SectionCard(title = entry.partitionName) {
                    InfoRow("File", entry.fileName)
                    InfoRow("Ukuran", formatBytes(entry.sizeBytes))
                    InfoRow("SHA-256", entry.sha256, mono = true)
                    InfoRow("Tanggal", formatDate(entry.createdAt))
                    InfoRow("Status", entry.status)
                }
            }
        }
    }

    if (showConfirm) {
        ConfirmDialog(
            title = "Mulai backup partisi?",
            text = "Backup ${selected.size} partisi (${formatBytes(selectedBytes)}) ke folder \"${settings.backupFolderLabel}\". Proses dapat memakan waktu cukup lama dan membutuhkan koneksi yang stabil.",
            confirmLabel = "Mulai Backup",
            onDismiss = { showConfirm = false },
            onConfirm = {
                showConfirm = false
                vm.startBackup()
            },
        )
    }
}
