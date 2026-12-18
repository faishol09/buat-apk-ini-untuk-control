package com.mikhaylacom.stbrepair.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mikhaylacom.stbrepair.adb.AdbAuthStage
import com.mikhaylacom.stbrepair.adb.AdbClient
import com.mikhaylacom.stbrepair.adb.AdbKeyStore
import com.mikhaylacom.stbrepair.data.AppDatabase
import com.mikhaylacom.stbrepair.data.AppOperationException
import com.mikhaylacom.stbrepair.data.BackupEntity
import com.mikhaylacom.stbrepair.data.BackupMetadata
import com.mikhaylacom.stbrepair.data.BluetoothInfo
import com.mikhaylacom.stbrepair.data.ConnectionUiState
import com.mikhaylacom.stbrepair.data.DeviceInfo
import com.mikhaylacom.stbrepair.data.LogEntity
import com.mikhaylacom.stbrepair.data.Metrics
import com.mikhaylacom.stbrepair.data.OptimizeAction
import com.mikhaylacom.stbrepair.data.OptimizeStepResult
import com.mikhaylacom.stbrepair.data.PackageClassifier
import com.mikhaylacom.stbrepair.data.PartitionInfo
import com.mikhaylacom.stbrepair.data.RiskLevel
import com.mikhaylacom.stbrepair.data.SavedDeviceEntity
import com.mikhaylacom.stbrepair.data.SettingsStore
import com.mikhaylacom.stbrepair.data.StbAppPackage
import com.mikhaylacom.stbrepair.data.StbRepository
import com.mikhaylacom.stbrepair.data.StorageHelper
import com.mikhaylacom.stbrepair.data.ThermalSample
import com.mikhaylacom.stbrepair.data.ValidationCheck
import com.mikhaylacom.stbrepair.data.ValidationStatus
import com.mikhaylacom.stbrepair.data.formatBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UiMessage(val id: Long, val text: String)

data class HostPortValidation(val host: String = "", val port: Int = 5555, val error: String? = null)

fun validateHostPort(hostInput: String, portInput: String): HostPortValidation {
    val host = hostInput.trim()
    val parts = host.split(".")
    if (parts.size != 4 || parts.any { it.isBlank() || it.length > 3 || it.toIntOrNull() == null }) {
        return HostPortValidation(error = "Format IP tidak valid. Contoh: 192.168.1.100")
    }
    val octets = parts.map { it.toInt() }
    if (octets.any { it !in 0..255 }) {
        return HostPortValidation(error = "Oktet IP harus 0–255.")
    }
    val normalized = octets.joinToString(".")
    val localNetwork = octets[0] == 10 ||
        (octets[0] == 172 && octets[1] in 16..31) ||
        (octets[0] == 192 && octets[1] == 168) ||
        (octets[0] == 169 && octets[1] == 254) ||
        (octets[0] == 100 && octets[1] in 64..127)
    if (!localNetwork) {
        return HostPortValidation(
            host = normalized,
            error = "Gunakan alamat IP jaringan lokal (192.168.x.x, 10.x.x.x, atau 172.16–31.x.x).",
        )
    }
    val port = portInput.trim().toIntOrNull()
    if (port == null || port !in 1..65535) {
        return HostPortValidation(host = normalized, error = "Port harus berupa angka 1–65535 (default 5555).")
    }
    return HostPortValidation(host = normalized, port = port)
}

enum class PackageFilter(val label: String) {
    ALL("Semua"),
    USER("Pengguna"),
    SYSTEM("Sistem"),
    DISABLED("Nonaktif"),
}

data class OptimizeUiState(
    val selected: Set<OptimizeAction> = setOf(
        OptimizeAction.TRIM_CACHE,
        OptimizeAction.KILL_BACKGROUND,
        OptimizeAction.REDUCE_ANIMATION,
    ),
    val running: Boolean = false,
    val currentAction: OptimizeAction? = null,
    val before: Metrics? = null,
    val after: Metrics? = null,
    val steps: List<OptimizeStepResult> = emptyList(),
    val finished: Boolean = false,
    val error: String? = null,
)

data class BackupResultItem(
    val partitionName: String,
    val fileName: String,
    val metaName: String,
    val sizeBytes: Long,
    val sha256: String,
    val success: Boolean,
    val message: String,
)

data class BackupUiState(
    val selectedPartitions: Set<String> = emptySet(),
    val loadingPartitions: Boolean = false,
    val running: Boolean = false,
    val currentPartition: String? = null,
    val progressBytes: Long = 0,
    val totalBytes: Long = 0,
    val stage: String = "",
    val results: List<BackupResultItem> = emptyList(),
    val error: String? = null,
    val cancelRequested: Boolean = false,
)

data class RestoreResult(
    val success: Boolean,
    val message: String,
    val sha256: String = "",
)

data class RestoreUiState(
    val imageUri: Uri? = null,
    val metaUri: Uri? = null,
    val imageName: String = "",
    val metaName: String = "",
    val imageSize: Long? = null,
    val meta: BackupMetadata? = null,
    val imageSha256: String? = null,
    val hashProgress: Long = 0,
    val hashing: Boolean = false,
    val validating: Boolean = false,
    val checks: List<ValidationCheck> = emptyList(),
    val targetPartition: PartitionInfo? = null,
    val consent: Boolean = false,
    val confirmName: String = "",
    val validated: Boolean = false,
    val restoring: Boolean = false,
    val progressBytes: Long = 0,
    val totalBytes: Long = 0,
    val stage: String = "",
    val result: RestoreResult? = null,
    val error: String? = null,
) {
    val canRestore: Boolean
        get() = validated && !restoring && !validating && consent && meta != null &&
            targetPartition != null && confirmName.trim() == meta.partitionName
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val keyStore = AdbKeyStore(application)
    private val db = AppDatabase.get(application)
    private val settingsStore = SettingsStore(application)
    private val storage = StorageHelper(application)
    private val client = AdbClient(
        keyProvider = { keyStore.getOrCreate() },
        onAuthStage = { stage -> handleAuthStage(stage) },
    )
    private val repo = StbRepository(client, db, settingsStore)

    val settings = settingsStore.settings
    val logs: StateFlow<List<LogEntity>> = repo.observeLogs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val backups: StateFlow<List<BackupEntity>> = repo.observeBackups().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val savedDevices: StateFlow<List<SavedDeviceEntity>> = repo.observeDevices().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _connection = MutableStateFlow<ConnectionUiState>(ConnectionUiState.Disconnected)
    val connection: StateFlow<ConnectionUiState> = _connection.asStateFlow()

    private val _device = MutableStateFlow<DeviceInfo?>(null)
    val device: StateFlow<DeviceInfo?> = _device.asStateFlow()

    private val _metrics = MutableStateFlow<Metrics?>(null)
    val metrics: StateFlow<Metrics?> = _metrics.asStateFlow()

    private val _thermalHistory = MutableStateFlow<List<ThermalSample>>(emptyList())
    val thermalHistory: StateFlow<List<ThermalSample>> = _thermalHistory.asStateFlow()

    private val _packages = MutableStateFlow<List<StbAppPackage>>(emptyList())
    val packages: StateFlow<List<StbAppPackage>> = _packages.asStateFlow()

    private val _packagesLoading = MutableStateFlow(false)
    val packagesLoading: StateFlow<Boolean> = _packagesLoading.asStateFlow()

    private val _packageQuery = MutableStateFlow("")
    val packageQuery: StateFlow<String> = _packageQuery.asStateFlow()

    private val _packageFilter = MutableStateFlow(PackageFilter.ALL)
    val packageFilter: StateFlow<PackageFilter> = _packageFilter.asStateFlow()

    private val _selectedPackages = MutableStateFlow<Set<String>>(emptySet())
    val selectedPackages: StateFlow<Set<String>> = _selectedPackages.asStateFlow()

    private val _packageActionInProgress = MutableStateFlow<String?>(null)
    val packageActionInProgress: StateFlow<String?> = _packageActionInProgress.asStateFlow()

    private val _partitions = MutableStateFlow<List<PartitionInfo>>(emptyList())
    val partitions: StateFlow<List<PartitionInfo>> = _partitions.asStateFlow()

    private val _bluetooth = MutableStateFlow<BluetoothInfo?>(null)
    val bluetooth: StateFlow<BluetoothInfo?> = _bluetooth.asStateFlow()

    private val _bluetoothLoading = MutableStateFlow(false)
    val bluetoothLoading: StateFlow<Boolean> = _bluetoothLoading.asStateFlow()

    private val _optimize = MutableStateFlow(OptimizeUiState())
    val optimize: StateFlow<OptimizeUiState> = _optimize.asStateFlow()

    private val _backup = MutableStateFlow(BackupUiState())
    val backup: StateFlow<BackupUiState> = _backup.asStateFlow()

    private val _restore = MutableStateFlow(RestoreUiState())
    val restore: StateFlow<RestoreUiState> = _restore.asStateFlow()

    private val _identityMismatch = MutableStateFlow<SavedDeviceEntity?>(null)
    val identityMismatch: StateFlow<SavedDeviceEntity?> = _identityMismatch.asStateFlow()

    private val _message = MutableStateFlow<UiMessage?>(null)
    val message: StateFlow<UiMessage?> = _message.asStateFlow()

    private var messageCounter = 0L
    private var connectJob: Job? = null
    private var pollingJob: Job? = null
    private var metricsJob: Job? = null
    private var optimizeJob: Job? = null
    private var packagesJob: Job? = null
    private var bluetoothJob: Job? = null
    private var backupJob: Job? = null
    private var validationJob: Job? = null
    private var restoreJob: Job? = null
    private var partitionsJob: Job? = null

    @Volatile
    private var heavyOperation = false

    @Volatile
    private var validationInProgress = false

    private fun emitMessage(text: String) {
        messageCounter++
        _message.value = UiMessage(messageCounter, text)
    }

    fun clearMessage(id: Long) {
        if (_message.value?.id == id) _message.value = null
    }

    private fun friendlyMessage(error: Throwable): String {
        return when (error) {
            is CancellationException -> "Dibatalkan"
            else -> error.message?.takeIf { it.isNotBlank() } ?: error.javaClass.simpleName
        }
    }

    private fun deviceLabel(): String {
        val d = _device.value
        return if (d == null) "STB" else "${d.displayName} (${d.connectedHost})"
    }

    private fun handleAuthStage(stage: AdbAuthStage) {
        val current = _connection.value
        if (current is ConnectionUiState.Disconnected || current is ConnectionUiState.Connecting) {
            val text = when (stage) {
                AdbAuthStage.CONNECTING -> "Menghubungkan ke STB..."
                AdbAuthStage.SIGNING -> "Autentikasi kunci ADB..."
                AdbAuthStage.WAITING_FOR_APPROVAL -> "Menunggu persetujuan di layar STB..."
                AdbAuthStage.CONNECTED -> "Terhubung, memindai perangkat..."
            }
            _connection.value = ConnectionUiState.Connecting(text)
        }
    }

    fun connect(hostInput: String, portInput: String) {
        val validated = validateHostPort(hostInput, portInput)
        if (validated.error != null) {
            _connection.value = ConnectionUiState.Error(validated.error)
            emitMessage(validated.error)
            return
        }
        connectJob?.cancel()
        connectJob = viewModelScope.launch {
            stopPolling()
            heavyOperation = false
            validationInProgress = false
            _connection.value = ConnectionUiState.Connecting("Menghubungkan ke ${validated.host}:${validated.port}...")
            val started = System.currentTimeMillis()
            try {
                settingsStore.rememberLastConnection(validated.host, validated.port)
                repo.connect(validated.host, validated.port)
                _connection.value = ConnectionUiState.Connecting("Memindai perangkat STB...")
                val scan = repo.scanDevice(validated.host, validated.port)
                _device.value = scan.info
                _metrics.value = scan.metrics
                appendHistory(scan.metrics)
                _connection.value = ConnectionUiState.Connected(validated.host, validated.port)
                val existing = repo.savedDevice(validated.host, validated.port)
                if (existing != null && existing.fingerprint.isNotBlank() &&
                    scan.info.fingerprint.isNotBlank() && existing.fingerprint != scan.info.fingerprint
                ) {
                    _identityMismatch.value = existing
                } else {
                    repo.saveDevice(validated.host, validated.port, scan.info)
                }
                repo.log(
                    "${scan.info.displayName} (${validated.host})",
                    "Koneksi ADB",
                    "SELESAI",
                    "Terhubung",
                    System.currentTimeMillis() - started,
                    "Android ${scan.info.androidVersion}; root=${scan.info.rootAvailable}; shell_v2=${scan.info.shellV2}",
                )
                emitMessage("Terhubung ke ${scan.info.displayName}")
                startPolling()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                runCatching { repo.disconnect() }
                val msg = friendlyMessage(e)
                _connection.value = ConnectionUiState.Error(msg)
                _device.value = null
                _metrics.value = null
                emitMessage(msg)
                repo.log("${validated.host}:${validated.port}", "Koneksi ADB", "GAGAL", "Gagal terhubung", System.currentTimeMillis() - started, msg)
            }
        }
    }

    fun disconnect() {
        stopPolling()
        connectJob?.cancel()
        metricsJob?.cancel()
        optimizeJob?.cancel()
        packagesJob?.cancel()
        bluetoothJob?.cancel()
        partitionsJob?.cancel()
        validationJob?.cancel()
        if (!_restore.value.restoring) {
            backupJob?.cancel()
            restoreJob?.cancel()
        }
        viewModelScope.launch {
            if (repo.isConnected()) {
                repo.log(deviceLabel(), "Koneksi ADB", "SELESAI", "Diputus", 0, "Koneksi diputus pengguna")
            }
            runCatching { repo.disconnect() }
            clearDeviceState()
            _connection.value = ConnectionUiState.Disconnected
        }
    }

    private fun clearDeviceState() {
        _device.value = null
        _metrics.value = null
        _thermalHistory.value = emptyList()
        _packages.value = emptyList()
        _selectedPackages.value = emptySet()
        _partitions.value = emptyList()
        _bluetooth.value = null
        _optimize.value = OptimizeUiState()
        _backup.value = BackupUiState()
        _restore.value = RestoreUiState()
        _identityMismatch.value = null
        heavyOperation = false
        validationInProgress = false
    }

    private fun handleConnectionLost(message: String) {
        stopPolling()
        _connection.value = ConnectionUiState.Error("Koneksi terputus: $message")
        _device.value = null
        _metrics.value = null
        _packagesLoading.value = false
        _bluetoothLoading.value = false
        _backup.update { it.copy(running = false, loadingPartitions = false) }
        _restore.update { it.copy(restoring = false, validating = false, hashing = false) }
        _packageActionInProgress.value = null
        _optimize.update { it.copy(running = false, currentAction = null) }
        emitMessage("Koneksi terputus: $message")
    }

    fun acceptIdentityChange() {
        val host = _device.value?.connectedHost ?: return
        val port = _device.value?.connectedPort ?: 5555
        val info = _device.value ?: return
        _identityMismatch.value = null
        viewModelScope.launch {
            repo.saveDevice(host, port, info)
            emitMessage("Identitas perangkat diperbarui.")
        }
    }

    fun rejectIdentityChange() {
        _identityMismatch.value = null
        disconnect()
    }

    private fun startPolling() {
        stopPolling()
        pollingJob = viewModelScope.launch {
            while (isActive) {
                val interval = settings.value.pollIntervalSec.coerceAtLeast(2)
                delay(interval * 1000L)
                if (_connection.value is ConnectionUiState.Connected && !heavyOperation && !validationInProgress) {
                    refreshMetrics(silent = true)
                }
            }
        }
    }

    private fun stopPolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private fun appendHistory(metrics: Metrics) {
        val sample = ThermalSample(
            timestamp = metrics.capturedAt,
            temperatureC = metrics.temperatureC,
            cpuPercent = metrics.cpuLoadPercent,
            ramPercent = metrics.ramPercent,
        )
        _thermalHistory.update { current -> (current + sample).takeLast(80) }
    }

    fun refreshMetrics(silent: Boolean = false) {
        if (!repo.isConnected()) {
            if (!silent) emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        if (metricsJob?.isActive == true) return
        if (heavyOperation || validationInProgress) return
        metricsJob = viewModelScope.launch {
            try {
                val m = repo.collectMetrics()
                _metrics.value = m
                appendHistory(m)
                if (!silent) emitMessage("Metrik diperbarui.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!repo.isConnected()) handleConnectionLost(friendlyMessage(e))
                else if (!silent) emitMessage(friendlyMessage(e))
            }
        }
    }

    fun rescanDevice() {
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        if (heavyOperation || validationInProgress) return
        val current = _device.value ?: return
        viewModelScope.launch {
            heavyOperation = true
            try {
                val scan = repo.scanDevice(current.connectedHost, current.connectedPort)
                _device.value = scan.info
                _metrics.value = scan.metrics
                appendHistory(scan.metrics)
                emitMessage("Data perangkat diperbarui.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitMessage(friendlyMessage(e))
                if (!repo.isConnected()) handleConnectionLost(friendlyMessage(e))
            } finally {
                heavyOperation = false
            }
        }
    }

    // ---- Optimasi 1 Klik ----

    fun toggleOptimizeAction(action: OptimizeAction) {
        _optimize.update { state ->
            if (state.running) state
            else state.copy(
                selected = if (action in state.selected) state.selected - action else state.selected + action,
                finished = false,
                error = null,
            )
        }
    }

    fun resetOptimize() {
        if (_optimize.value.running) return
        _optimize.value = OptimizeUiState()
    }

    fun startOptimize() {
        val state = _optimize.value
        if (state.running) return
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        if (state.selected.isEmpty()) {
            emitMessage("Pilih minimal satu tindakan optimasi.")
            return
        }
        if (heavyOperation) {
            emitMessage("Operasi lain sedang berjalan.")
            return
        }
        optimizeJob?.cancel()
        optimizeJob = viewModelScope.launch {
            heavyOperation = true
            val started = System.currentTimeMillis()
            _optimize.update {
                it.copy(running = true, finished = false, error = null, steps = emptyList(), after = null, before = _metrics.value)
            }
            try {
                val before = runCatching { repo.collectMetrics() }.getOrNull() ?: _metrics.value
                if (before != null) {
                    _optimize.update { it.copy(before = before) }
                    _metrics.value = before
                }
                val steps = mutableListOf<OptimizeStepResult>()
                for (action in state.selected) {
                    _optimize.update { it.copy(currentAction = action) }
                    val step = repo.runOptimizeAction(action)
                    steps.add(step)
                    _optimize.update { it.copy(steps = steps.toList()) }
                    repo.log(
                        deviceLabel(),
                        "Optimasi: ${action.title}",
                        step.status,
                        if (step.status == "SELESAI") "Berhasil" else "Gagal",
                        step.durationMs,
                        step.message,
                    )
                }
                val after = runCatching { repo.collectMetrics() }.getOrNull()
                if (after != null) {
                    _metrics.value = after
                    appendHistory(after)
                }
                val okCount = steps.count { it.status == "SELESAI" }
                repo.log(
                    deviceLabel(),
                    "Optimasi 1 Klik",
                    if (okCount == steps.size) "SELESAI" else "SEBAGIAN",
                    "$okCount/${steps.size} tindakan berhasil",
                    System.currentTimeMillis() - started,
                    "Optimasi selesai",
                )
                _optimize.update { it.copy(running = false, currentAction = null, after = after, finished = true) }
                emitMessage("Optimasi selesai: $okCount/${steps.size} tindakan berhasil")
            } catch (e: CancellationException) {
                _optimize.update { it.copy(running = false, currentAction = null) }
                throw e
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                _optimize.update { it.copy(running = false, currentAction = null, error = msg, finished = true) }
                emitMessage(msg)
                if (!repo.isConnected()) handleConnectionLost(msg)
            } finally {
                heavyOperation = false
            }
        }
    }

    // ---- Debloat ----

    fun setPackageQuery(query: String) {
        _packageQuery.value = query
    }

    fun setPackageFilter(filter: PackageFilter) {
        _packageFilter.value = filter
    }

    fun loadPackages() {
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        if (_packagesLoading.value) return
        packagesJob?.cancel()
        packagesJob = viewModelScope.launch {
            _packagesLoading.value = true
            try {
                val list = repo.scanPackages().sortedWith(
                    compareBy<StbAppPackage> { if (it.enabled) 0 else 1 }
                        .thenBy { riskOrder(it.risk) }
                        .thenBy { it.label.lowercase() }
                )
                _packages.value = list
                _selectedPackages.value = emptySet()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                emitMessage(msg)
                if (!repo.isConnected()) handleConnectionLost(msg)
            } finally {
                _packagesLoading.value = false
            }
        }
    }

    private fun riskOrder(risk: RiskLevel): Int = when (risk) {
        RiskLevel.AMAN -> 0
        RiskLevel.HATI_HATI -> 1
        RiskLevel.DILINDUNGI -> 2
    }

    fun togglePackageSelection(packageName: String) {
        val pkg = _packages.value.firstOrNull { it.packageName == packageName } ?: return
        if (pkg.risk == RiskLevel.DILINDUNGI) {
            emitMessage("${pkg.label} dilindungi dan tidak dapat dinonaktifkan.")
            return
        }
        _selectedPackages.update { current ->
            if (packageName in current) current - packageName else current + packageName
        }
    }

    fun clearPackageSelection() {
        _selectedPackages.value = emptySet()
    }

    fun selectRecommendedPackages() {
        val recommended = _packages.value.filter {
            it.enabled && it.risk == RiskLevel.AMAN && it.recommendation.startsWith("Direkomendasikan")
        }
        _selectedPackages.value = recommended.map { it.packageName }.toSet()
        if (recommended.isEmpty()) emitMessage("Tidak ada rekomendasi debloat yang aktif.")
        else emitMessage("${recommended.size} package direkomendasikan dipilih.")
    }

    fun applyPackageChanges(disable: List<String>, enable: List<String>) {
        if (disable.isEmpty() && enable.isEmpty()) return
        if (_packageActionInProgress.value != null) return
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        if (heavyOperation) {
            emitMessage("Operasi lain sedang berjalan.")
            return
        }
        packagesJob?.cancel()
        packagesJob = viewModelScope.launch {
            heavyOperation = true
            var ok = 0
            var fail = 0
            val failures = mutableListOf<String>()
            try {
                for (pkg in disable) {
                    _packageActionInProgress.value = "Menonaktifkan ${PackageClassifier.friendlyLabel(pkg)}..."
                    val started = System.currentTimeMillis()
                    try {
                        val message = repo.setPackageEnabled(pkg, false)
                        ok++
                        repo.log(deviceLabel(), "Debloat: nonaktifkan $pkg", "SELESAI", "Nonaktif", System.currentTimeMillis() - started, message)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        fail++
                        val msg = friendlyMessage(e)
                        failures.add("$pkg: $msg")
                        repo.log(deviceLabel(), "Debloat: nonaktifkan $pkg", "GAGAL", "Gagal", System.currentTimeMillis() - started, msg)
                        if (!repo.isConnected()) break
                    }
                }
                for (pkg in enable) {
                    _packageActionInProgress.value = "Mengaktifkan ${PackageClassifier.friendlyLabel(pkg)}..."
                    val started = System.currentTimeMillis()
                    try {
                        val message = repo.setPackageEnabled(pkg, true)
                        ok++
                        repo.log(deviceLabel(), "Debloat: aktifkan $pkg", "SELESAI", "Aktif", System.currentTimeMillis() - started, message)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        fail++
                        val msg = friendlyMessage(e)
                        failures.add("$pkg: $msg")
                        repo.log(deviceLabel(), "Debloat: aktifkan $pkg", "GAGAL", "Gagal", System.currentTimeMillis() - started, msg)
                        if (!repo.isConnected()) break
                    }
                }
                _packageActionInProgress.value = null
                val suffix = if (failures.isEmpty()) "" else " • ${failures.first().take(120)}"
                emitMessage("$ok berhasil, $fail gagal$suffix")
            } finally {
                _packageActionInProgress.value = null
                heavyOperation = false
            }
            if (repo.isConnected()) loadPackages()
            else handleConnectionLost("Koneksi ADB terputus.")
        }
    }

    // ---- Thermal / Bluetooth ----

    fun loadBluetoothUsb() {
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        if (_bluetoothLoading.value) return
        bluetoothJob?.cancel()
        bluetoothJob = viewModelScope.launch {
            _bluetoothLoading.value = true
            val started = System.currentTimeMillis()
            try {
                val info = repo.scanBluetoothUsb()
                _bluetooth.value = info
                repo.log(
                    deviceLabel(),
                    "Scan USB/Bluetooth",
                    "SELESAI",
                    "Selesai",
                    System.currentTimeMillis() - started,
                    "${info.usbDevices.size} perangkat USB; adapter ${info.adapterState}",
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                emitMessage(msg)
                if (!repo.isConnected()) handleConnectionLost(msg)
            } finally {
                _bluetoothLoading.value = false
            }
        }
    }

    // ---- Partisi & Backup ----

    fun loadPartitions() {
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        val dev = _device.value
        if (dev == null || !dev.rootAvailable) {
            _partitions.value = emptyList()
            emitMessage("Root diperlukan untuk membaca daftar partisi STB.")
            return
        }
        if (_backup.value.loadingPartitions || _backup.value.running) return
        partitionsJob?.cancel()
        partitionsJob = viewModelScope.launch {
            _backup.update { it.copy(loadingPartitions = true) }
            try {
                val list = repo.listPartitions(true)
                _partitions.value = list
                _backup.update { state ->
                    val validNames = list.filter { it.readable }.map { it.name }.toSet()
                    state.copy(selectedPartitions = state.selectedPartitions.intersect(validNames))
                }
                if (list.isEmpty()) emitMessage("Daftar partisi by-name tidak ditemukan atau akses root ditolak.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                emitMessage(msg)
                if (!repo.isConnected()) handleConnectionLost(msg)
            } finally {
                _backup.update { it.copy(loadingPartitions = false) }
            }
        }
    }

    fun togglePartitionSelection(name: String) {
        val partition = _partitions.value.firstOrNull { it.name == name } ?: return
        if (!partition.readable) {
            emitMessage("Partisi ${partition.name} tidak dapat dibaca.")
            return
        }
        _backup.update { state ->
            state.copy(
                selectedPartitions = if (name in state.selectedPartitions) state.selectedPartitions - name
                else state.selectedPartitions + name,
            )
        }
    }

    fun selectAllReadablePartitions() {
        _backup.update { state ->
            state.copy(selectedPartitions = _partitions.value.filter { it.readable }.map { it.name }.toSet())
        }
    }

    fun clearPartitionSelection() {
        _backup.update { it.copy(selectedPartitions = emptySet()) }
    }

    fun setBackupFolder(uri: Uri?) {
        if (uri == null) {
            settingsStore.setBackupFolder(null, "Belum dipilih")
            emitMessage("Folder backup dihapus.")
        } else {
            val label = storage.treeLabel(uri)
            settingsStore.setBackupFolder(uri.toString(), label)
            emitMessage("Folder backup: $label")
        }
    }

    fun cancelBackup() {
        if (_backup.value.running) {
            _backup.update { it.copy(cancelRequested = true, stage = "Membatalkan backup...") }
        }
    }

    fun startBackup() {
        val state = _backup.value
        if (state.running) return
        if (!repo.isConnected()) {
            emitMessage("Hubungkan STB terlebih dahulu.")
            return
        }
        val dev = _device.value ?: return
        if (!dev.rootAvailable) {
            emitMessage("Root diperlukan untuk backup partisi.")
            return
        }
        val folderUri = settings.value.backupFolderUri?.let { Uri.parse(it) }
        if (folderUri == null) {
            emitMessage("Pilih folder backup terlebih dahulu.")
            return
        }
        val selected = _partitions.value.filter { it.name in state.selectedPartitions }
        if (selected.isEmpty()) {
            emitMessage("Pilih minimal satu partisi.")
            return
        }
        if (selected.any { !it.readable }) {
            emitMessage("Ada partisi yang tidak dapat dibaca.")
            return
        }
        if (heavyOperation) {
            emitMessage("Operasi lain sedang berjalan.")
            return
        }
        val totalBytes = selected.sumOf { it.sizeBytes }
        val available = storage.availableBytes(folderUri)
        val reserveBytes = settings.value.storageReminderMb.coerceAtLeast(64).toLong() * 1024 * 1024
        if (available != null && available < totalBytes + reserveBytes) {
            val msg = "Ruang penyimpanan tidak cukup. Butuh ${formatBytes(totalBytes)} + ruang cadangan ${formatBytes(reserveBytes)}, tersedia ${formatBytes(available)}."
            _backup.update { it.copy(error = msg) }
            emitMessage(msg)
            viewModelScope.launch { repo.log(deviceLabel(), "Backup Partisi", "GAGAL", "Ruang tidak cukup", 0, msg) }
            return
        }
        backupJob?.cancel()
        backupJob = viewModelScope.launch {
            heavyOperation = true
            _backup.update {
                it.copy(
                    running = true,
                    cancelRequested = false,
                    error = null,
                    currentPartition = null,
                    progressBytes = 0,
                    totalBytes = totalBytes,
                    stage = "Menyiapkan backup...",
                    results = emptyList(),
                )
            }
            val results = mutableListOf<BackupResultItem>()
            val startedAll = System.currentTimeMillis()
            var cancelled = false
            try {
                for (partition in selected) {
                    if (_backup.value.cancelRequested) {
                        cancelled = true
                        break
                    }
                    val started = System.currentTimeMillis()
                    _backup.update {
                        it.copy(
                            currentPartition = partition.name,
                            progressBytes = 0,
                            totalBytes = partition.sizeBytes,
                            stage = "Membuat file image ${partition.name}...",
                        )
                    }
                    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val safeName = partition.name.replace(Regex("[^A-Za-z0-9_.-]"), "_")
                    val fileName = "stb_${safeName}_${stamp}.img"
                    val imageUri = storage.createDocument(folderUri, "application/octet-stream", fileName)
                    if (imageUri == null) {
                        val msg = "Tidak dapat membuat file di folder backup. Pilih ulang folder."
                        results.add(BackupResultItem(partition.name, fileName, "", 0, "", false, msg))
                        _backup.update { it.copy(error = msg) }
                        repo.log(deviceLabel(), "Backup ${partition.name}", "GAGAL", "Gagal membuat file", System.currentTimeMillis() - started, msg)
                        break
                    }
                    val actualName = storage.displayName(imageUri)
                    try {
                        var sha = ""
                        storage.openOutput(imageUri).use { output ->
                            sha = repo.backupPartition(
                                partition = partition,
                                output = output,
                                isCancelled = { _backup.value.cancelRequested },
                                onProgress = { bytes ->
                                    _backup.update { s ->
                                        if (s.currentPartition == partition.name) s.copy(progressBytes = bytes) else s
                                    }
                                },
                            )
                        }
                        _backup.update { it.copy(stage = "Menulis metadata & checksum ${partition.name}...", progressBytes = partition.sizeBytes) }
                        val metadata = repo.buildBackupMetadata(dev, partition, partition.sizeBytes, sha)
                        val metaUri = storage.createDocument(folderUri, "application/json", "$actualName.meta.json")
                            ?: throw AppOperationException("Gagal membuat file metadata di folder backup.")
                        val metaActualName = storage.displayName(metaUri)
                        storage.writeText(metaUri, metadata.toJson())
                        repo.recordBackup(
                            partitionName = partition.name,
                            fileName = actualName,
                            imageUri = imageUri.toString(),
                            metaUri = metaUri.toString(),
                            sizeBytes = partition.sizeBytes,
                            sha256 = sha,
                            device = dev,
                        )
                        results.add(
                            BackupResultItem(
                                partitionName = partition.name,
                                fileName = actualName,
                                metaName = metaActualName,
                                sizeBytes = partition.sizeBytes,
                                sha256 = sha,
                                success = true,
                                message = "SHA-256 terverifikasi",
                            )
                        )
                        repo.log(
                            deviceLabel(),
                            "Backup ${partition.name}",
                            "SELESAI",
                            "Berhasil",
                            System.currentTimeMillis() - started,
                            "$actualName; ${partition.sizeBytes} byte; SHA-256 $sha",
                        )
                    } catch (e: CancellationException) {
                        storage.deleteDocument(imageUri)
                        results.add(BackupResultItem(partition.name, actualName, "", 0, "", false, "Dibatalkan pengguna"))
                        repo.log(deviceLabel(), "Backup ${partition.name}", "DIBATALKAN", "Dibatalkan", System.currentTimeMillis() - started, "Backup dibatalkan pengguna")
                        cancelled = true
                        throw e
                    } catch (e: Exception) {
                        storage.deleteDocument(imageUri)
                        val msg = friendlyMessage(e)
                        results.add(BackupResultItem(partition.name, actualName, "", 0, "", false, msg))
                        _backup.update { it.copy(error = msg) }
                        repo.log(deviceLabel(), "Backup ${partition.name}", "GAGAL", "Gagal", System.currentTimeMillis() - started, msg)
                        if (!repo.isConnected()) {
                            handleConnectionLost(msg)
                        }
                        break
                    }
                    if (_backup.value.cancelRequested) {
                        cancelled = true
                        break
                    }
                }
                _backup.update {
                    it.copy(
                        running = false,
                        currentPartition = null,
                        cancelRequested = false,
                        stage = if (cancelled) "Backup dibatalkan" else "Backup selesai",
                        results = results.toList(),
                    )
                }
                val successCount = results.count { it.success }
                repo.log(
                    deviceLabel(),
                    "Backup Partisi",
                    when {
                        cancelled -> "DIBATALKAN"
                        results.any { !it.success } -> "SEBAGIAN"
                        else -> "SELESAI"
                    },
                    "$successCount/${selected.size} partisi",
                    System.currentTimeMillis() - startedAll,
                    if (cancelled) "Dibatalkan pengguna" else "Selesai",
                )
                if (successCount > 0) emitMessage("Backup selesai: $successCount partisi tersimpan.")
                refreshMetrics(silent = true)
            } catch (e: CancellationException) {
                _backup.update {
                    it.copy(
                        running = false,
                        currentPartition = null,
                        cancelRequested = false,
                        stage = "Backup dibatalkan",
                        results = results.toList(),
                    )
                }
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                _backup.update {
                    it.copy(
                        running = false,
                        currentPartition = null,
                        cancelRequested = false,
                        error = msg,
                        stage = "Backup gagal",
                        results = results.toList(),
                    )
                }
                emitMessage(msg)
            } finally {
                heavyOperation = false
            }
        }
    }

    // ---- Restore ----

    fun setRestoreImage(uri: Uri) {
        if (_restore.value.restoring) return
        validationJob?.cancel()
        _restore.update {
            it.copy(
                imageUri = uri,
                imageName = storage.displayName(uri),
                imageSize = storage.sizeOf(uri),
                imageSha256 = null,
                hashProgress = 0,
                checks = emptyList(),
                targetPartition = null,
                validated = false,
                consent = false,
                confirmName = "",
                result = null,
                error = null,
            )
        }
        scheduleRestoreValidation()
    }

    fun setRestoreMetadata(uri: Uri) {
        if (_restore.value.restoring) return
        validationJob?.cancel()
        val text = storage.readText(uri)
        val meta = text?.let { BackupMetadata.fromJson(it) }
        if (meta == null) emitMessage("File metadata tidak valid atau rusak.")
        _restore.update {
            it.copy(
                metaUri = uri,
                metaName = storage.displayName(uri),
                meta = meta,
                checks = emptyList(),
                targetPartition = null,
                validated = false,
                consent = false,
                confirmName = "",
                result = null,
                error = null,
            )
        }
        scheduleRestoreValidation()
    }

    fun clearRestoreImage() {
        if (_restore.value.restoring) return
        validationJob?.cancel()
        _restore.update {
            it.copy(
                imageUri = null,
                imageName = "",
                imageSize = null,
                imageSha256 = null,
                checks = emptyList(),
                targetPartition = null,
                validated = false,
                consent = false,
                confirmName = "",
                result = null,
                error = null,
            )
        }
        if (_restore.value.meta != null) scheduleRestoreValidation()
    }

    fun clearRestoreMetadata() {
        if (_restore.value.restoring) return
        validationJob?.cancel()
        _restore.update {
            it.copy(
                metaUri = null,
                metaName = "",
                meta = null,
                checks = emptyList(),
                targetPartition = null,
                validated = false,
                consent = false,
                confirmName = "",
                result = null,
                error = null,
            )
        }
        if (_restore.value.imageUri != null) scheduleRestoreValidation()
    }

    fun resetRestore() {
        if (_restore.value.restoring) return
        validationJob?.cancel()
        _restore.value = RestoreUiState()
    }

    fun setRestoreConsent(enabled: Boolean) {
        if (_restore.value.restoring) return
        _restore.update { it.copy(consent = enabled) }
    }

    fun setRestoreConfirmName(value: String) {
        if (_restore.value.restoring) return
        _restore.update { it.copy(confirmName = value) }
    }

    private fun scheduleRestoreValidation() {
        validationJob?.cancel()
        val state = _restore.value
        if (state.imageUri == null && state.metaUri == null) {
            _restore.update { it.copy(checks = emptyList(), validated = false, targetPartition = null) }
            return
        }
        validationJob = viewModelScope.launch {
            validationInProgress = true
            _restore.update {
                it.copy(
                    validating = true,
                    hashing = state.imageUri != null && state.meta != null,
                    hashProgress = 0,
                    validated = false,
                    checks = preliminaryChecks(state),
                    targetPartition = null,
                    result = null,
                    error = null,
                )
            }
            try {
                if (repo.isConnected() && _device.value?.rootAvailable == true && _partitions.value.isEmpty()) {
                    runCatching { repo.listPartitions(true) }.getOrNull()?.let { list ->
                        if (list.isNotEmpty()) _partitions.value = list
                    }
                }
                val checks = evaluateRestore(state)
                val target = state.meta?.let { m -> _partitions.value.firstOrNull { it.name == m.partitionName } }
                val allPass = checks.isNotEmpty() && checks.all { it.status == ValidationStatus.PASS } && target != null
                _restore.update {
                    it.copy(
                        checks = checks,
                        targetPartition = target,
                        validated = allPass,
                        validating = false,
                        hashing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                _restore.update {
                    it.copy(
                        validating = false,
                        hashing = false,
                        validated = false,
                        checks = listOf(ValidationCheck("Validasi restore", ValidationStatus.FAIL, msg)),
                    )
                }
                emitMessage(msg)
            } finally {
                validationInProgress = false
            }
        }
    }

    private fun preliminaryChecks(state: RestoreUiState): List<ValidationCheck> {
        val checks = mutableListOf<ValidationCheck>()
        checks.add(ValidationCheck("Koneksi ADB aktif", if (repo.isConnected()) ValidationStatus.CHECKING else ValidationStatus.FAIL, if (repo.isConnected()) "Memeriksa..." else "Belum terhubung ke STB"))
        checks.add(ValidationCheck("STB merespons perintah", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Akses root tersedia", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Dukungan tulis aman (shell_v2)", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Metadata backup valid", ValidationStatus.PENDING, "Memeriksa metadata"))
        checks.add(ValidationCheck("File image dipilih", if (state.imageUri != null) ValidationStatus.PASS else ValidationStatus.FAIL, state.imageName.ifBlank { "Belum dipilih" }))
        checks.add(ValidationCheck("Ukuran image sesuai metadata", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Checksum SHA-256 image cocok", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Target perangkat cocok", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Partisi target terdeteksi", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Path block & ukuran partisi cocok", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        checks.add(ValidationCheck("Partisi diizinkan untuk restore", ValidationStatus.PENDING, "Menunggu pemeriksaan"))
        return checks
    }

    private suspend fun evaluateRestore(state: RestoreUiState): List<ValidationCheck> {
        val checks = mutableListOf<ValidationCheck>()
        val dev = _device.value
        val connected = repo.isConnected()
        checks.add(
            ValidationCheck(
                "Koneksi ADB aktif",
                if (connected) ValidationStatus.PASS else ValidationStatus.FAIL,
                if (connected && dev != null) "${dev.connectedHost}:${dev.connectedPort}" else "Belum terhubung ke STB",
            )
        )
        if (connected) {
            val pong = withContext(Dispatchers.IO) { repo.ping() }
            checks.add(
                ValidationCheck(
                    "STB merespons perintah",
                    if (pong) ValidationStatus.PASS else ValidationStatus.FAIL,
                    if (pong) "echo ok diterima" else "Tidak ada respons dari STB",
                )
            )
        } else {
            checks.add(ValidationCheck("STB merespons perintah", ValidationStatus.FAIL, "Tidak dapat diuji"))
        }
        val root = dev?.rootAvailable == true
        checks.add(
            ValidationCheck(
                "Akses root tersedia",
                if (root) ValidationStatus.PASS else ValidationStatus.FAIL,
                if (root) "su tersedia" else (dev?.rootMessage?.ifBlank { "Root tidak tersedia" } ?: "Root tidak tersedia"),
            )
        )
        val shellV2 = dev?.shellV2 == true
        checks.add(
            ValidationCheck(
                "Dukungan tulis aman (shell_v2)",
                if (shellV2) ValidationStatus.PASS else ValidationStatus.FAIL,
                if (shellV2) "shell_v2 aktif" else "STB tidak mendukung shell_v2 untuk penulisan aman",
            )
        )
        val meta = state.meta
        checks.add(
            ValidationCheck(
                "Metadata backup valid",
                if (meta != null) ValidationStatus.PASS else ValidationStatus.FAIL,
                meta?.let { "Format v${it.formatVersion} • ${it.partitionName} • ${formatBytes(it.sizeBytes)}" }
                    ?: "Pilih file metadata .meta.json yang valid",
            )
        )
        val imageUri = state.imageUri
        checks.add(
            ValidationCheck(
                "File image dipilih",
                if (imageUri != null) ValidationStatus.PASS else ValidationStatus.FAIL,
                state.imageName.ifBlank { "Belum dipilih" },
            )
        )
        if (imageUri != null && meta != null) {
            val (actualSize, actualHash) = withContext(Dispatchers.IO) {
                storage.hashUri(imageUri) { bytes ->
                    _restore.update { it.copy(hashProgress = bytes) }
                }
            }
            _restore.update { it.copy(imageSha256 = actualHash, imageSize = actualSize) }
            val sizeOk = actualSize == meta.sizeBytes
            checks.add(
                ValidationCheck(
                    "Ukuran image sesuai metadata",
                    if (sizeOk) ValidationStatus.PASS else ValidationStatus.FAIL,
                    "$actualSize byte vs metadata ${meta.sizeBytes} byte",
                )
            )
            val hashOk = actualHash.equals(meta.sha256, ignoreCase = true)
            checks.add(
                ValidationCheck(
                    "Checksum SHA-256 image cocok",
                    if (hashOk) ValidationStatus.PASS else ValidationStatus.FAIL,
                    if (hashOk) actualHash else "Image: $actualHash • Metadata: ${meta.sha256}",
                )
            )
        } else {
            checks.add(ValidationCheck("Ukuran image sesuai metadata", ValidationStatus.FAIL, "Image atau metadata belum dipilih"))
            checks.add(ValidationCheck("Checksum SHA-256 image cocok", ValidationStatus.FAIL, "Image atau metadata belum dipilih"))
        }
        if (meta != null && dev != null) {
            val fpOk = meta.fingerprint.isNotBlank() && meta.fingerprint == dev.fingerprint
            val modelOk = meta.model.isNotBlank() && meta.model == dev.model
            val boardOk = meta.board == dev.board
            val identityOk = fpOk && modelOk && boardOk
            val detail = if (identityOk) {
                "${meta.model} • ${meta.board} • fingerprint cocok"
            } else {
                "Berbeda — backup: ${meta.model}/${meta.board}/${meta.fingerprint.take(28)}… ; STB: ${dev.model}/${dev.board}/${dev.fingerprint.take(28)}…"
            }
            checks.add(
                ValidationCheck(
                    "Target perangkat cocok",
                    if (identityOk) ValidationStatus.PASS else ValidationStatus.FAIL,
                    detail,
                )
            )
        } else {
            checks.add(ValidationCheck("Target perangkat cocok", ValidationStatus.FAIL, "Metadata atau perangkat belum tersedia"))
        }
        if (meta != null) {
            val target = _partitions.value.firstOrNull { it.name == meta.partitionName }
            if (target == null) {
                checks.add(ValidationCheck("Partisi target terdeteksi", ValidationStatus.FAIL, "Partisi ${meta.partitionName} tidak ditemukan pada STB"))
                checks.add(ValidationCheck("Path block & ukuran partisi cocok", ValidationStatus.FAIL, "Tidak dapat diverifikasi"))
                checks.add(ValidationCheck("Partisi diizinkan untuk restore", ValidationStatus.FAIL, "Tidak dapat diverifikasi"))
            } else {
                checks.add(ValidationCheck("Partisi target terdeteksi", ValidationStatus.PASS, "${target.name} → ${target.blockPath}"))
                val pathOk = target.blockPath == meta.blockPath
                val sizeOk = target.sizeBytes == meta.sizeBytes
                checks.add(
                    ValidationCheck(
                        "Path block & ukuran partisi cocok",
                        if (pathOk && sizeOk) ValidationStatus.PASS else ValidationStatus.FAIL,
                        if (pathOk && sizeOk) "${target.blockPath} • ${target.sizeBytes} byte"
                        else "Target: ${target.blockPath}/${target.sizeBytes} byte • Metadata: ${meta.blockPath}/${meta.sizeBytes} byte",
                    )
                )
                checks.add(
                    ValidationCheck(
                        "Partisi diizinkan untuk restore",
                        if (target.restoreAllowed) ValidationStatus.PASS else ValidationStatus.FAIL,
                        if (target.restoreAllowed) "Bukan partisi sistem khusus" else "Partisi ${target.name} diblokir (prosedur khusus)",
                    )
                )
            }
        } else {
            checks.add(ValidationCheck("Partisi target terdeteksi", ValidationStatus.FAIL, "Metadata belum tersedia"))
            checks.add(ValidationCheck("Path block & ukuran partisi cocok", ValidationStatus.FAIL, "Metadata belum tersedia"))
            checks.add(ValidationCheck("Partisi diizinkan untuk restore", ValidationStatus.FAIL, "Metadata belum tersedia"))
        }
        return checks
    }

    fun startRestore() {
        val state = _restore.value
        if (state.restoring) return
        if (!state.validated) {
            emitMessage("Validasi restore belum lolos semua.")
            return
        }
        val meta = state.meta ?: return
        val target = state.targetPartition ?: return
        val imageUri = state.imageUri ?: return
        if (!state.consent) {
            emitMessage("Centang konfirmasi risiko sebelum restore.")
            return
        }
        if (state.confirmName.trim() != meta.partitionName) {
            emitMessage("Ketik nama partisi persis: ${meta.partitionName}")
            return
        }
        if (heavyOperation || validationInProgress) {
            emitMessage("Operasi lain sedang berjalan.")
            return
        }
        restoreJob?.cancel()
        restoreJob = viewModelScope.launch {
            heavyOperation = true
            val started = System.currentTimeMillis()
            _restore.update {
                it.copy(
                    restoring = true,
                    progressBytes = 0,
                    totalBytes = meta.sizeBytes,
                    stage = "Membuka file image...",
                    result = null,
                    error = null,
                )
            }
            try {
                val input = withContext(Dispatchers.IO) { storage.openInput(imageUri) }
                var readback = ""
                try {
                    readback = repo.restorePartition(
                        partition = target,
                        metadata = meta,
                        input = input,
                        onProgress = { bytes ->
                            _restore.update { s ->
                                if (s.restoring) s.copy(progressBytes = bytes, stage = "Menulis ${meta.partitionName}...") else s
                            }
                        },
                        onStage = { stage ->
                            _restore.update { s -> if (s.restoring) s.copy(stage = stage) else s }
                        },
                    )
                } finally {
                    runCatching { input.close() }
                }
                val elapsed = System.currentTimeMillis() - started
                _restore.update {
                    it.copy(
                        restoring = false,
                        stage = "Restore selesai & terverifikasi",
                        result = RestoreResult(true, "Partisi ${target.name} berhasil ditulis dan SHA-256 cocok.", readback),
                        consent = false,
                        confirmName = "",
                    )
                }
                repo.log(deviceLabel(), "Restore ${target.name}", "SELESAI", "Berhasil & terverifikasi", elapsed, "SHA-256 $readback; target ${target.blockPath}")
                emitMessage("Restore ${target.name} berhasil dan terverifikasi.")
                refreshMetrics(silent = true)
            } catch (e: CancellationException) {
                _restore.update { it.copy(restoring = false, stage = "Restore dihentikan") }
                throw e
            } catch (e: Exception) {
                val msg = friendlyMessage(e)
                _restore.update {
                    it.copy(
                        restoring = false,
                        stage = "Restore gagal",
                        result = RestoreResult(false, msg),
                        error = msg,
                        consent = false,
                        confirmName = "",
                    )
                }
                repo.log(deviceLabel(), "Restore ${target.name}", "GAGAL", "Gagal", System.currentTimeMillis() - started, msg)
                emitMessage(msg)
                if (!repo.isConnected()) handleConnectionLost(msg)
            } finally {
                heavyOperation = false
            }
        }
    }

    // ---- Log, laporan, pengaturan ----

    fun clearLogs() {
        viewModelScope.launch {
            runCatching { repo.clearLogs() }
            emitMessage("Riwayat log dihapus.")
        }
    }

    fun exportReport(uri: Uri) {
        viewModelScope.launch {
            try {
                val logs = repo.allLogs()
                val text = withContext(Dispatchers.IO) {
                    repo.buildReportText(
                        device = _device.value,
                        metrics = _metrics.value,
                        packages = _packages.value,
                        partitions = _partitions.value,
                        bluetooth = _bluetooth.value,
                        logs = logs,
                        backups = backups.value,
                    )
                }
                withContext(Dispatchers.IO) { storage.writeText(uri, text) }
                emitMessage("Laporan berhasil diekspor.")
                repo.log(deviceLabel(), "Ekspor laporan", "SELESAI", "TXT", 0, storage.displayName(uri))
            } catch (e: Exception) {
                emitMessage("Gagal mengekspor laporan: ${friendlyMessage(e)}")
            }
        }
    }

    fun exportLogsJson(uri: Uri) {
        viewModelScope.launch {
            try {
                val logs = repo.allLogs()
                val text = withContext(Dispatchers.IO) { repo.buildLogsJson(logs) }
                withContext(Dispatchers.IO) { storage.writeText(uri, text) }
                emitMessage("Log JSON berhasil diekspor.")
                repo.log(deviceLabel(), "Ekspor log", "SELESAI", "JSON", 0, storage.displayName(uri))
            } catch (e: Exception) {
                emitMessage("Gagal mengekspor log: ${friendlyMessage(e)}")
            }
        }
    }

    fun setTheme(mode: String) = settingsStore.setTheme(mode)

    fun setPollInterval(sec: Int) = settingsStore.setPollInterval(sec)

    fun setStorageReminder(mb: Int) = settingsStore.setStorageReminder(mb)

    fun setSaveDevices(enabled: Boolean) = settingsStore.setSaveDevices(enabled)

    fun setConfirmRisky(enabled: Boolean) = settingsStore.setConfirmRisky(enabled)

    fun clearSavedDevices() {
        viewModelScope.launch {
            runCatching { db.deviceDao().clear() }
            emitMessage("Daftar perangkat tersimpan dihapus.")
        }
    }

    fun deleteSavedDevice(host: String, port: Int) {
        viewModelScope.launch {
            runCatching { repo.deleteSavedDevice(host, port) }
        }
    }

    override fun onCleared() {
        stopPolling()
        connectJob?.cancel()
        metricsJob?.cancel()
        optimizeJob?.cancel()
        packagesJob?.cancel()
        bluetoothJob?.cancel()
        backupJob?.cancel()
        validationJob?.cancel()
        restoreJob?.cancel()
        partitionsJob?.cancel()
        client.close()
        super.onCleared()
    }
}
