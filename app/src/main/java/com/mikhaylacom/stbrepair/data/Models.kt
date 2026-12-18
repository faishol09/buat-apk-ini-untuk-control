package com.mikhaylacom.stbrepair.data

import org.json.JSONObject

data class DeviceInfo(
    val model: String = "",
    val manufacturer: String = "",
    val androidVersion: String = "",
    val sdk: String = "",
    val board: String = "",
    val platform: String = "",
    val hardware: String = "",
    val fingerprint: String = "",
    val serial: String = "",
    val deviceIp: String = "",
    val connectedHost: String = "",
    val connectedPort: Int = 5555,
    val rootAvailable: Boolean = false,
    val rootMessage: String = "",
    val shellV2: Boolean = false,
    val banner: String = "",
) {
    val displayName: String
        get() = model.ifBlank { "STB B860H" }

    val androidLabel: String
        get() = if (androidVersion.isBlank()) "Android tidak diketahui" else "Android $androidVersion (SDK $sdk)"

    val identitySummary: String
        get() = listOf(
            model.ifBlank { "-" },
            board.ifBlank { platform.ifBlank { "-" } },
            fingerprint.ifBlank { "-" },
        ).joinToString(" • ")
}

data class ThermalZone(
    val type: String,
    val temperatureC: Double?,
    val rawValue: String,
)

data class Metrics(
    val temperatureC: Double? = null,
    val primaryThermalType: String = "",
    val cpuLoadPercent: Double? = null,
    val cpuFrequencyMhz: Double? = null,
    val loadAverage1: Double? = null,
    val coreCount: Int = 0,
    val ramTotalKb: Long = 0,
    val ramUsedKb: Long = 0,
    val storageTotalKb: Long = 0,
    val storageUsedKb: Long = 0,
    val thermalZones: List<ThermalZone> = emptyList(),
    val capturedAt: Long = System.currentTimeMillis(),
) {
    val ramPercent: Double?
        get() = if (ramTotalKb > 0) (ramUsedKb.toDouble() / ramTotalKb * 100.0).coerceIn(0.0, 100.0) else null

    val storagePercent: Double?
        get() = if (storageTotalKb > 0) (storageUsedKb.toDouble() / storageTotalKb * 100.0).coerceIn(0.0, 100.0) else null

    val hasAnyData: Boolean
        get() = temperatureC != null || cpuLoadPercent != null || ramTotalKb > 0 || storageTotalKb > 0
}

data class ThermalSample(
    val timestamp: Long,
    val temperatureC: Double?,
    val cpuPercent: Double?,
    val ramPercent: Double?,
)

enum class RiskLevel(val label: String) {
    AMAN("Aman"),
    HATI_HATI("Hati-hati"),
    DILINDUNGI("Dilindungi"),
}

data class StbAppPackage(
    val packageName: String,
    val apkPath: String?,
    val isSystem: Boolean,
    val enabled: Boolean,
    val label: String,
    val risk: RiskLevel,
    val recommendation: String,
    val reason: String,
    val rebuildAfterDisable: Boolean = false,
)

data class PartitionInfo(
    val name: String,
    val blockPath: String,
    val sizeBytes: Long,
    val readable: Boolean,
    val restoreAllowed: Boolean,
    val note: String,
)

data class UsbDeviceInfo(
    val sysfsPath: String,
    val vendorId: String,
    val productId: String,
    val productName: String,
    val manufacturer: String,
    val chipset: String,
    val driver: String,
    val deviceClass: String,
) {
    val vidPid: String
        get() = "${vendorId.uppercase()}:${productId.uppercase()}"
}

data class BluetoothInfo(
    val adapterEnabled: Boolean? = null,
    val adapterState: String = "Tidak diketahui",
    val pairedDevices: List<String> = emptyList(),
    val otgDetected: Boolean = false,
    val otgDetail: String = "",
    val usbDevices: List<UsbDeviceInfo> = emptyList(),
    val bluetoothServicePresent: Boolean = false,
)

data class DeviceScanResult(
    val info: DeviceInfo,
    val metrics: Metrics,
)

data class BackupMetadata(
    val formatVersion: Int = 1,
    val appVersion: String = "",
    val createdAt: Long = 0,
    val partitionName: String = "",
    val blockPath: String = "",
    val sizeBytes: Long = 0,
    val sha256: String = "",
    val model: String = "",
    val manufacturer: String = "",
    val board: String = "",
    val androidVersion: String = "",
    val fingerprint: String = "",
    val serial: String = "",
    val sourceHost: String = "",
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("format_version", formatVersion)
        root.put("app_version", appVersion)
        root.put("created_at", createdAt)
        root.put("partition_name", partitionName)
        root.put("block_path", blockPath)
        root.put("size_bytes", sizeBytes)
        root.put("sha256", sha256)
        root.put("device", JSONObject().apply {
            put("model", model)
            put("manufacturer", manufacturer)
            put("board", board)
            put("android_version", androidVersion)
            put("fingerprint", fingerprint)
            put("serial", serial)
            put("source_host", sourceHost)
        })
        return root.toString(2)
    }

    companion object {
        fun fromJson(text: String): BackupMetadata? {
            return try {
                val root = JSONObject(text)
                val device = root.optJSONObject("device") ?: JSONObject()
                val meta = BackupMetadata(
                    formatVersion = root.optInt("format_version", 0),
                    appVersion = root.optString("app_version", ""),
                    createdAt = root.optLong("created_at", 0),
                    partitionName = root.optString("partition_name", ""),
                    blockPath = root.optString("block_path", ""),
                    sizeBytes = root.optLong("size_bytes", 0),
                    sha256 = root.optString("sha256", "").lowercase(),
                    model = device.optString("model", ""),
                    manufacturer = device.optString("manufacturer", ""),
                    board = device.optString("board", ""),
                    androidVersion = device.optString("android_version", ""),
                    fingerprint = device.optString("fingerprint", ""),
                    serial = device.optString("serial", ""),
                    sourceHost = device.optString("source_host", ""),
                )
                if (meta.formatVersion != 1 || meta.partitionName.isBlank() || meta.sha256.length != 64 || meta.sizeBytes <= 0) {
                    null
                } else {
                    meta
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

enum class OptimizeAction(val key: String, val title: String, val description: String, val risk: String) {
    TRIM_CACHE(
        "trim_cache",
        "Bersihkan cache aplikasi",
        "Menjalankan pm trim-caches 512M untuk membebaskan cache sementara.",
        "Aman • tidak menghapus data pribadi",
    ),
    KILL_BACKGROUND(
        "kill_background",
        "Hentikan aplikasi latar belakang",
        "Menjalankan am kill-all. Aplikasi akan berjalan lagi saat dibuka.",
        "Aman • proses latar belakang",
    ),
    REDUCE_ANIMATION(
        "reduce_animation",
        "Kurangi animasi sistem",
        "Mengubah skala animasi jendela, transisi, dan animator menjadi 0,5x.",
        "Dapat dikembalikan ke 1x kapan saja",
    ),
}

data class OptimizeStepResult(
    val action: OptimizeAction,
    val status: String,
    val message: String,
    val durationMs: Long,
)

data class ValidationCheck(
    val label: String,
    val status: ValidationStatus,
    val detail: String,
)

enum class ValidationStatus {
    PENDING,
    CHECKING,
    PASS,
    FAIL,
    WARN,
}

sealed class ConnectionUiState {
    data object Disconnected : ConnectionUiState()
    data class Connecting(val stage: String) : ConnectionUiState()
    data class Connected(val host: String, val port: Int) : ConnectionUiState()
    data class Error(val message: String) : ConnectionUiState()
}

data class AppSettings(
    val themeMode: String = "light",
    val pollIntervalSec: Int = 5,
    val backupFolderUri: String? = null,
    val backupFolderLabel: String = "Belum dipilih",
    val storageReminderMb: Int = 1024,
    val saveDevices: Boolean = false,
    val confirmRisky: Boolean = true,
    val lastHost: String = "192.168.1.100",
    val lastPort: String = "5555",
)
