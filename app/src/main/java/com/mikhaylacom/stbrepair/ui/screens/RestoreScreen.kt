package com.mikhaylacom.stbrepair.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.ValidationStatus
import com.mikhaylacom.stbrepair.data.formatBytes
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.components.ConfirmDialog
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.GradientButton
import com.mikhaylacom.stbrepair.ui.components.InfoRow
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.LabeledTextField
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.ProgressBar
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.theme.StbTheme

@Composable
fun RestoreScreen(vm: AppViewModel) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val partitions by vm.partitions.collectAsStateWithLifecycle()
    val restore by vm.restore.collectAsStateWithLifecycle()
    val backup by vm.backup.collectAsStateWithLifecycle()
    var showFinalConfirm by remember { mutableStateOf(false) }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setRestoreImage(uri)
    }
    val metaPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.setRestoreMetadata(uri)
    }

    val connected = connection is ConnectionUiState.Connected && device != null
    val rootOk = device?.rootAvailable == true

    BackHandler(enabled = restore.restoring) { }

    LaunchedEffect(connected, rootOk) {
        if (connected && rootOk && partitions.isEmpty() && !backup.loadingPartitions && !backup.running) {
            vm.loadPartitions()
        }
    }

    if (!connected) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                icon = Icons.Rounded.Restore,
                title = "Restore Partisi STB",
                message = "Hubungkan STB terlebih dahulu. Restore hanya diizinkan untuk partisi non-kritis setelah semua validasi checksum, identitas perangkat, dan ruang penyimpanan lolos.",
            )
        }
        return
    }

    if (!rootOk) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            SectionCard(title = "Akses Root Diperlukan", icon = Icons.Rounded.Restore) {
                InlineMessage(
                    text = "Menulis image ke blok partisi memerlukan akses root (su) di STB. ${device?.rootMessage?.takeIf { it.isNotBlank() } ?: ""}",
                    type = MessageType.WARNING,
                )
            }
        }
        return
    }

    val meta = restore.meta
    val busy = restore.validating || restore.restoring

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "1. Pilih File Backup",
                subtitle = "Image partisi (.img) dan metadata (.meta.json)",
                icon = Icons.Rounded.Description,
            ) {
                InlineMessage(
                    text = "Partisi sistem, vendor, data, bootloader, dan partisi kritis lain diblokir dari restore oleh aplikasi.",
                    type = MessageType.INFO,
                )
                Spacer(Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Image partisi",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.textPrimary,
                        )
                        Text(
                            text = if (restore.imageUri != null) {
                                "${restore.imageName}${restore.imageSize?.let { " • ${formatBytes(it)}" } ?: ""}"
                            } else "Belum ada file dipilih",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (restore.imageUri != null) {
                        IconButton(onClick = { vm.clearRestoreImage() }, enabled = !busy) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pilihan image", tint = c.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                SecondaryButton(
                    text = "Pilih Image",
                    icon = Icons.Rounded.Description,
                    enabled = !busy,
                    onClick = { imagePicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Metadata backup",
                            style = MaterialTheme.typography.labelLarge,
                            color = c.textPrimary,
                        )
                        Text(
                            text = if (restore.metaUri != null) restore.metaName else "Belum ada file metadata dipilih",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (restore.metaUri != null) {
                        IconButton(onClick = { vm.clearRestoreMetadata() }, enabled = !busy) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pilihan metadata", tint = c.textSecondary)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                SecondaryButton(
                    text = "Pilih Metadata",
                    icon = Icons.Rounded.Description,
                    enabled = !busy,
                    onClick = { metaPicker.launch(arrayOf("application/json", "text/*", "*/*")) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            SectionCard(
                title = "2. Metadata Backup",
                subtitle = if (meta != null) "Format v${meta.formatVersion}" else "Menunggu file metadata",
                icon = Icons.Rounded.VerifiedUser,
            ) {
                if (meta != null) {
                    InfoRow("Partisi", meta.partitionName)
                    InfoRow("Block path", meta.blockPath, mono = true)
                    InfoRow("Ukuran", formatBytes(meta.sizeBytes))
                    InfoRow("SHA-256", meta.sha256, mono = true)
                    InfoRow("Model", meta.model)
                    InfoRow("Manufaktur", meta.manufacturer)
                    InfoRow("Board", meta.board)
                    InfoRow("Android", meta.androidVersion)
                    InfoRow("Fingerprint", meta.fingerprint, mono = true)
                    InfoRow("Dibuat", formatDate(meta.createdAt))
                    InfoRow("Versi aplikasi", meta.appVersion)
                    InfoRow("Host sumber", meta.sourceHost)
                } else {
                    Text(
                        text = "Pilih file .img dan .meta.json hasil backup aplikasi ini. Validasi tidak dapat dijalankan tanpa metadata.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
                restore.error?.takeIf { it.isNotBlank() && !restore.validating }?.let { msg ->
                    Spacer(Modifier.height(8.dp))
                    InlineMessage(text = msg, type = MessageType.ERROR)
                }
            }
        }

        item {
            SectionCard(
                title = "3. Validasi Restore",
                subtitle = when {
                    restore.validating -> "Memeriksa keamanan restore..."
                    restore.checks.isNotEmpty() && restore.checks.all { it.status == ValidationStatus.PASS } -> "Semua validasi lolos"
                    restore.checks.isNotEmpty() -> "Ada validasi yang belum lolos"
                    else -> "Belum dimulai"
                },
                icon = Icons.Rounded.VerifiedUser,
            ) {
                if (restore.imageUri == null || restore.metaUri == null) {
                    InlineMessage(
                        text = "Pilih image dan metadata terlebih dahulu untuk memulai validasi otomatis.",
                        type = MessageType.INFO,
                    )
                }
                if (restore.validating) {
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = c.orange,
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = if (restore.hashing) "Menghitung SHA-256 image..." else "Memeriksa...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.textPrimary,
                            )
                            if (restore.hashing && restore.imageSize != null && restore.imageSize!! > 0) {
                                val frac = (restore.hashProgress.toFloat() / restore.imageSize!!.toFloat()).coerceIn(0f, 1f)
                                Spacer(Modifier.height(6.dp))
                                ProgressBar(progress = frac, color = c.orange)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${formatBytes(restore.hashProgress)} / ${formatBytes(restore.imageSize!!)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                            }
                        }
                    }
                }
                if (restore.checks.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        restore.checks.forEach { check ->
                            Row(verticalAlignment = Alignment.Top) {
                                when (check.status) {
                                    ValidationStatus.PASS -> Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = "Lolos",
                                        tint = c.success,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    ValidationStatus.FAIL -> Icon(
                                        Icons.Rounded.Error,
                                        contentDescription = "Gagal",
                                        tint = c.danger,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    ValidationStatus.WARN -> Icon(
                                        Icons.Rounded.Error,
                                        contentDescription = "Peringatan",
                                        tint = c.warning,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    ValidationStatus.CHECKING -> CircularProgressIndicator(
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp,
                                        color = c.orange,
                                    )
                                    ValidationStatus.PENDING -> Icon(
                                        Icons.Rounded.HourglassEmpty,
                                        contentDescription = "Menunggu",
                                        tint = c.textSecondary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = check.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = c.textPrimary,
                                    )
                                    if (check.detail.isNotBlank()) {
                                        Text(
                                            text = check.detail,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (check.status == ValidationStatus.FAIL) c.danger else c.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val failed = restore.checks.any { it.status == ValidationStatus.FAIL || it.status == ValidationStatus.WARN }
                    val pending = restore.checks.any { it.status == ValidationStatus.PENDING || it.status == ValidationStatus.CHECKING }
                    when {
                        restore.validated && !failed -> InlineMessage(
                            text = "Semua validasi lolos. Restore dapat dilanjutkan setelah konfirmasi.",
                            type = MessageType.SUCCESS,
                        )
                        failed -> InlineMessage(
                            text = "Restore diblokir sampai semua validasi lolos. Periksa detail di atas.",
                            type = MessageType.ERROR,
                        )
                        pending -> InlineMessage(
                            text = "Validasi masih berjalan...",
                            type = MessageType.INFO,
                        )
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "4. Konfirmasi & Restore",
                subtitle = "Hanya untuk partisi yang diizinkan",
                icon = Icons.Rounded.Restore,
            ) {
                if (!restore.validated) {
                    InlineMessage(
                        text = "Konfirmasi aktif setelah semua validasi lolos.",
                        type = MessageType.INFO,
                    )
                    Spacer(Modifier.height(8.dp))
                }
                restore.targetPartition?.let { target ->
                    InfoRow("Target partisi", target.name)
                    InfoRow("Block path", target.blockPath, mono = true)
                    InfoRow("Ukuran target", formatBytes(target.sizeBytes))
                    InfoRow("Status", if (target.restoreAllowed) "Diizinkan untuk restore" else "Diblokir")
                }
                if (meta != null && restore.targetPartition == null && restore.validated) {
                    InlineMessage(
                        text = "Partisi target tidak ditemukan pada daftar partisi STB.",
                        type = MessageType.ERROR,
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = restore.consent,
                        onCheckedChange = { vm.setRestoreConsent(it) },
                        enabled = restore.validated && !busy,
                        colors = CheckboxDefaults.colors(checkedColor = c.orange),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Saya memahami restore akan menimpa isi partisi target dan telah memiliki backup cadangan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textPrimary,
                    )
                }
                Spacer(Modifier.height(8.dp))
                LabeledTextField(
                    value = restore.confirmName,
                    onValueChange = { vm.setRestoreConfirmName(it) },
                    label = "Ketik nama partisi untuk konfirmasi",
                    placeholder = meta?.partitionName ?: "nama_partisi",
                    enabled = restore.validated && !busy,
                )
                Spacer(Modifier.height(10.dp))
                GradientButton(
                    text = "Restore Partisi",
                    icon = Icons.Rounded.Restore,
                    enabled = restore.canRestore,
                    subtitle = when {
                        !restore.validated -> "Selesaikan validasi terlebih dahulu"
                        !restore.consent -> "Centang pernyataan konfirmasi"
                        meta != null && restore.confirmName.trim() != meta.partitionName -> "Nama partisi belum cocok"
                        else -> "Tulis image ke blok partisi target"
                    },
                    onClick = { showFinalConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (restore.restoring) {
            item {
                val fraction = if (restore.totalBytes > 0) {
                    (restore.progressBytes.toFloat() / restore.totalBytes.toFloat()).coerceIn(0f, 1f)
                } else 0f
                SectionCard(
                    title = "Restore Sedang Berjalan",
                    subtitle = restore.stage.ifBlank { "Memproses..." },
                    icon = Icons.Rounded.Restore,
                ) {
                    InlineMessage(
                        text = "JANGAN putuskan koneksi, jangan matikan STB, dan jangan tutup aplikasi sampai proses selesai. Gangguan di tengah proses dapat merusak partisi.",
                        type = MessageType.ERROR,
                    )
                    Spacer(Modifier.height(10.dp))
                    ProgressBar(progress = fraction, color = c.orange)
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "${formatBytes(restore.progressBytes)} / ${formatBytes(restore.totalBytes)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                        Text(
                            text = "${(fraction * 100).toInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Proses restore tidak dapat dibatalkan dari aplikasi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.danger,
                    )
                }
            }
        }

        restore.result?.let { result ->
            item {
                SectionCard(
                    title = if (result.success) "Restore Berhasil" else "Restore Gagal",
                    icon = if (result.success) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                ) {
                    InlineMessage(
                        text = result.message,
                        type = if (result.success) MessageType.SUCCESS else MessageType.ERROR,
                    )
                    if (result.sha256.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        InfoRow("SHA-256 tertulis", result.sha256, mono = true)
                    }
                    if (!result.success) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Periksa layar Log untuk detail. Jangan me-restart paksa STB; coba sambungkan kembali dan periksa kondisi partisi sebelum mengulang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }
            }
        }
    }

    if (showFinalConfirm) {
        val target = restore.targetPartition
        val meta = restore.meta
        ConfirmDialog(
            title = "Restore partisi ${meta?.partitionName ?: ""}?",
            text = "Image ${restore.imageSize?.let { formatBytes(it) } ?: "-"} akan ditulis ke ${target?.blockPath ?: "blok target"}.\n\nJangan putuskan koneksi atau matikan STB selama proses. Tindakan ini menimpa isi partisi dan tidak dapat dibatalkan.",
            confirmLabel = "Ya, Restore Sekarang",
            danger = true,
            onDismiss = { showFinalConfirm = false },
            onConfirm = {
                showFinalConfirm = false
                vm.startRestore()
            },
        )
    }
}
