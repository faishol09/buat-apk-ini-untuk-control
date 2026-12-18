package com.mikhaylacom.stbrepair.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.PackageClassifier
import com.mikhaylacom.stbrepair.data.RiskLevel
import com.mikhaylacom.stbrepair.data.StbAppPackage
import com.mikhaylacom.stbrepair.ui.AppViewModel
import com.mikhaylacom.stbrepair.ui.PackageFilter
import com.mikhaylacom.stbrepair.ui.components.ConfirmDialog
import com.mikhaylacom.stbrepair.ui.components.EmptyStateCard
import com.mikhaylacom.stbrepair.ui.components.GradientButton
import com.mikhaylacom.stbrepair.ui.components.InlineMessage
import com.mikhaylacom.stbrepair.ui.components.LabeledTextField
import com.mikhaylacom.stbrepair.ui.components.MessageType
import com.mikhaylacom.stbrepair.ui.components.RiskBadge
import com.mikhaylacom.stbrepair.ui.components.SecondaryButton
import com.mikhaylacom.stbrepair.ui.components.SectionCard
import com.mikhaylacom.stbrepair.ui.components.StatusChip
import com.mikhaylacom.stbrepair.ui.theme.StbTheme
import java.util.Locale

@Composable
fun DebloatScreen(vm: AppViewModel, onNavigate: (String) -> Unit) {
    val c = StbTheme.colors
    val connection by vm.connection.collectAsStateWithLifecycle()
    val device by vm.device.collectAsStateWithLifecycle()
    val packages by vm.packages.collectAsStateWithLifecycle()
    val loading by vm.packagesLoading.collectAsStateWithLifecycle()
    val query by vm.packageQuery.collectAsStateWithLifecycle()
    val filter by vm.packageFilter.collectAsStateWithLifecycle()
    val selected by vm.selectedPackages.collectAsStateWithLifecycle()
    val actionInProgress by vm.packageActionInProgress.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var pendingConfirm by remember { mutableStateOf<Pair<List<StbAppPackage>, List<StbAppPackage>>?>(null) }
    val connected = connection is ConnectionUiState.Connected && device != null

    LaunchedEffect(connected) {
        if (connected && packages.isEmpty() && !loading) vm.loadPackages()
    }

    if (!connected) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            EmptyStateCard(
                icon = Icons.Rounded.DeleteSweep,
                title = "Debloat APK Aman",
                message = "Hubungkan STB terlebih dahulu untuk memindai daftar package, melihat klasifikasi risiko, dan menonaktifkan bloatware yang dipilih.",
                actionLabel = "Hubungkan ke STB",
                onAction = { onNavigate("connection") },
            )
        }
        return
    }

    val q = query.trim().lowercase(Locale.ROOT)
    val filtered = packages.filter { pkg ->
        val matchFilter = when (filter) {
            PackageFilter.ALL -> true
            PackageFilter.USER -> !pkg.isSystem
            PackageFilter.SYSTEM -> pkg.isSystem
            PackageFilter.DISABLED -> !pkg.enabled
        }
        val matchQuery = q.isEmpty() || pkg.packageName.lowercase(Locale.ROOT).contains(q) ||
            pkg.label.lowercase(Locale.ROOT).contains(q)
        matchFilter && matchQuery
    }
    val selectedPackages = packages.filter { it.packageName in selected }
    val toDisable = selectedPackages.filter { it.enabled && it.risk != RiskLevel.DILINDUNGI }
    val toEnable = selectedPackages.filter { !it.enabled }
    val busy = actionInProgress != null

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            SectionCard(
                title = "Ringkasan Package",
                subtitle = if (loading) "Memindai package di STB..." else "${packages.size} package terdeteksi",
                icon = Icons.Rounded.DeleteSweep,
                action = {
                    IconButton(onClick = { if (!busy) vm.loadPackages() }, enabled = !loading && !busy) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang package", tint = c.blue)
                    }
                },
            ) {
                val activeCount = packages.count { it.enabled }
                val disabledCount = packages.count { !it.enabled }
                val protectedCount = packages.count { it.risk == RiskLevel.DILINDUNGI }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatusChip("${packages.size} total", c.blue)
                    StatusChip("$activeCount aktif", c.success)
                    StatusChip("$disabledCount nonaktif", c.warning)
                    StatusChip("$protectedCount dilindungi", c.danger)
                }
                Spacer(Modifier.height(10.dp))
                LabeledTextField(
                    value = query,
                    onValueChange = { vm.setPackageQuery(it) },
                    label = "Cari package",
                    placeholder = "Nama package atau aplikasi",
                    leadingIcon = Icons.Rounded.Search,
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { vm.setPackageQuery("") }) {
                                Icon(Icons.Rounded.Clear, contentDescription = "Bersihkan pencarian", tint = c.textSecondary)
                            }
                        }
                    } else null,
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PackageFilter.entries.forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { vm.setPackageFilter(option) },
                            label = { Text(option.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.orangeBg,
                                selectedLabelColor = c.orangeDark,
                                labelColor = c.textSecondary,
                            ),
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        text = "Pilih Rekomendasi",
                        icon = Icons.Rounded.CheckCircle,
                        enabled = !loading && !busy,
                        onClick = { vm.selectRecommendedPackages() },
                        modifier = Modifier.weight(1f),
                    )
                    SecondaryButton(
                        text = "Kosongkan",
                        icon = Icons.Rounded.Close,
                        enabled = selected.isNotEmpty() && !busy,
                        onClick = { vm.clearPackageSelection() },
                        modifier = Modifier.weight(1f),
                    )
                }
                if (actionInProgress != null) {
                    Spacer(Modifier.height(10.dp))
                    InlineMessage(text = actionInProgress ?: "", type = MessageType.INFO)
                    Spacer(Modifier.height(6.dp))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = c.orange,
                        trackColor = c.border,
                    )
                }
            }
        }

        if (filtered.isEmpty() && !loading) {
            item {
                InlineMessage(
                    text = if (packages.isEmpty()) "Belum ada data package. Tekan muat ulang untuk memindai STB."
                    else "Tidak ada package yang cocok dengan filter atau pencarian.",
                    type = MessageType.INFO,
                )
            }
        }

        items(filtered, key = { it.packageName }) { pkg ->
            PackageRow(
                pkg = pkg,
                checked = pkg.packageName in selected,
                enabled = !busy && pkg.risk != RiskLevel.DILINDUNGI,
                onToggle = { vm.togglePackageSelection(pkg.packageName) },
            )
        }

        if (selectedPackages.isNotEmpty()) {
            item {
                SectionCard(
                    title = "Tindakan untuk ${selectedPackages.size} package terpilih",
                    subtitle = "${toDisable.size} akan dinonaktifkan • ${toEnable.size} akan diaktifkan",
                    icon = Icons.Rounded.DeleteSweep,
                ) {
                    InlineMessage(
                        text = "Package yang dinonaktifkan dapat diaktifkan kembali dari layar ini. Hindari menonaktifkan layanan inti yang tidak Anda pahami.",
                        type = MessageType.WARNING,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (toDisable.isNotEmpty()) {
                            GradientButton(
                                text = "Nonaktifkan (${toDisable.size})",
                                icon = Icons.Rounded.DeleteSweep,
                                enabled = !busy,
                                onClick = {
                                    if (settings.confirmRisky) pendingConfirm = toDisable to emptyList()
                                    else vm.applyPackageChanges(toDisable.map { it.packageName }, emptyList())
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (toEnable.isNotEmpty()) {
                            SecondaryButton(
                                text = "Aktifkan (${toEnable.size})",
                                icon = Icons.Rounded.CheckCircle,
                                enabled = !busy,
                                onClick = {
                                    if (settings.confirmRisky) pendingConfirm = emptyList<StbAppPackage>() to toEnable
                                    else vm.applyPackageChanges(emptyList(), toEnable.map { it.packageName })
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }

    pendingConfirm?.let { (disable, enable) ->
        val names = (disable + enable).joinToString("\n") { "• ${PackageClassifier.friendlyLabel(it.packageName)} (${it.packageName})" }
        val rebuild = disable.any { it.rebuildAfterDisable && it.isSystem }
        ConfirmDialog(
            title = if (disable.isNotEmpty() && enable.isEmpty()) "Nonaktifkan package?" else "Terapkan perubahan package?",
            text = buildString {
                append("Perubahan berikut akan dijalankan melalui ADB:\n\n")
                append(names)
                append("\n\nPackage yang dinonaktifkan dapat diaktifkan kembali dari layar ini.")
                if (rebuild) append("\n\nBeberapa package sistem mungkin memerlukan restart STB agar efeknya terlihat.")
            },
            confirmLabel = "Terapkan",
            danger = true,
            onDismiss = { pendingConfirm = null },
            onConfirm = {
                pendingConfirm = null
                vm.applyPackageChanges(disable.map { it.packageName }, enable.map { it.packageName })
            },
        )
    }
}

@Composable
private fun PackageRow(
    pkg: StbAppPackage,
    checked: Boolean,
    enabled: Boolean,
    onToggle: () -> Unit,
) {
    val c = StbTheme.colors
    val protected = pkg.risk == RiskLevel.DILINDUNGI
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onToggle)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = { if (enabled) onToggle() },
            enabled = enabled,
            colors = CheckboxDefaults.colors(checkedColor = c.orange),
        )
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (protected) {
                    Icon(Icons.Rounded.Lock, contentDescription = "Dilindungi", tint = c.danger, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                }
                Text(
                    text = pkg.label,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
            }
            Text(
                text = pkg.packageName,
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                color = c.textSecondary,
            )
            Spacer(Modifier.height(5.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                RiskBadge(pkg.risk)
                StatusChip(if (pkg.isSystem) "Sistem" else "Pengguna", if (pkg.isSystem) c.purple else c.blue)
                StatusChip(if (pkg.enabled) "Aktif" else "Nonaktif", if (pkg.enabled) c.success else c.textSecondary)
                if (pkg.recommendation.isNotBlank()) {
                    StatusChip(
                        pkg.recommendation,
                        if (pkg.risk == RiskLevel.AMAN) c.success else c.warning,
                    )
                }
            }
            if (pkg.reason.isNotBlank()) {
                Spacer(Modifier.height(5.dp))
                Text(
                    text = pkg.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                )
            }
        }
    }
}
