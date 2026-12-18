package com.mikhaylacom.stbrepair.data

import com.mikhaylacom.stbrepair.BuildConfig
import com.mikhaylacom.stbrepair.adb.AdbClient
import com.mikhaylacom.stbrepair.adb.AdbShellResult
import kotlinx.coroutines.CancellationException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

open class AppOperationException(message: String, cause: Throwable? = null) : Exception(message, cause)
class RootRequiredException(message: String = "Akses root diperlukan untuk fitur ini.") : AppOperationException(message)
fun shQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

private val BLOCK_PATH_REGEX = Regex("^/dev/block/[A-Za-z0-9_./-]+$")
private val PACKAGE_REGEX = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

class StbRepository(
    private val client: AdbClient,
    private val db: AppDatabase,
    private val settings: SettingsStore,
) {
    private val logDao = db.logDao()
    private val backupDao = db.backupDao()
    private val deviceDao = db.deviceDao()

    fun isConnected(): Boolean = client.isConnected

    suspend fun connect(host: String, port: Int) {
        client.connect(host, port)
    }

    suspend fun disconnect() {
        client.disconnect()
    }

    suspend fun scanDevice(host: String, port: Int): DeviceScanResult {
        val identityCommand = buildString {
            append("echo __MODEL__; getprop ro.product.model 2>/dev/null; ")
            append("echo __MANUFACTURER__; getprop ro.product.manufacturer 2>/dev/null; ")
            append("echo __RELEASE__; getprop ro.build.version.release 2>/dev/null; ")
            append("echo __SDK__; getprop ro.build.version.sdk 2>/dev/null; ")
            append("echo __BOARD__; getprop ro.product.board 2>/dev/null; ")
            append("echo __PLATFORM__; getprop ro.board.platform 2>/dev/null; ")
            append("echo __HARDWARE__; getprop ro.hardware 2>/dev/null; ")
            append("echo __FINGERPRINT__; getprop ro.build.fingerprint 2>/dev/null; ")
            append("echo __SERIAL__; getprop ro.serialno 2>/dev/null; ")
            append("echo __IP__; ip -4 addr show scope global 2>/dev/null | grep -m1 'inet '; ")
            append("echo __END__")
        }
        val identityResult = client.execute(identityCommand, timeoutMs = 15_000)
        val identity = Parser.parseDeviceIdentity(
            output = identityResult.stdout.ifBlank { identityResult.combined },
            host = host,
            port = port,
            shellV2 = client.deviceFeatures.contains("shell_v2"),
            banner = client.deviceBanner,
        )
        val rootResult = client.execute(
            "timeout 5 su -c id 2>/dev/null || echo __NO_ROOT__",
            timeoutMs = 9_000,
        )
        val (root, rootMessage) = Parser.parseRootCheck(rootResult.combined)
        val info = identity.copy(rootAvailable = root, rootMessage = rootMessage)
        val metrics = collectMetrics()
        return DeviceScanResult(info, metrics)
    }

    suspend fun collectMetrics(): Metrics {
        val command = buildString {
            append("echo __LOAD__; cat /proc/loadavg 2>/dev/null; ")
            append("echo __CORES__; grep -c '^processor' /proc/cpuinfo 2>/dev/null; ")
            append("echo __MEM__; cat /proc/meminfo 2>/dev/null; ")
            append("echo __DF__; df -k /data 2>/dev/null; ")
            append("echo __FREQ__; cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null; ")
            append("echo __TZ__; for z in /sys/class/thermal/thermal_zone*; do ")
            append("t=\$(cat \"\$z/type\" 2>/dev/null); v=\$(cat \"\$z/temp\" 2>/dev/null); ")
            append("[ -n \"\$t\" ] && echo \"\$t|\$v\"; done; ")
            append("echo __END__")
        }
        val result = client.execute(command, timeoutMs = 12_000)
        return Parser.parseMetrics(result.stdout.ifBlank { result.combined })
    }

    suspend fun ping(): Boolean {
        return try {
            val result = client.execute("echo __PONG__", timeoutMs = 5_000)
            result.combined.contains("__PONG__")
        } catch (_: Exception) {
            false
        }
    }

    suspend fun scanPackages(): List<StbAppPackage> {
        val command = buildString {
            append("echo __ALL__; pm list packages -f 2>/dev/null; ")
            append("echo __USER__; pm list packages -3 2>/dev/null; ")
            append("echo __SYS__; pm list packages -s 2>/dev/null; ")
            append("echo __DIS__; pm list packages -d 2>/dev/null; ")
            append("echo __END__")
        }
        val result = client.execute(command, timeoutMs = 30_000, maxOutputBytes = 4 * 1024 * 1024)
        return Parser.parsePackages(result.stdout.ifBlank { result.combined })
    }

    suspend fun setPackageEnabled(pkg: String, enable: Boolean): String {
        if (!PACKAGE_REGEX.matches(pkg)) throw AppOperationException("Nama package tidak valid.")
        val classified = PackageClassifier.classify(pkg, true, true, null)
        if (!enable && classified.risk == RiskLevel.DILINDUNGI) {
            throw AppOperationException("Package ini dilindungi dan tidak boleh dinonaktifkan: $pkg")
        }
        val command = if (enable) {
            "pm enable --user 0 $pkg"
        } else {
            "pm disable-user --user 0 $pkg"
        }
        var result = client.execute(command, timeoutMs = 15_000)
        if (!result.success && !result.combined.contains("new state", ignoreCase = true)) {
            val rootResult = client.execute("su -c ${shQuote(command)}", timeoutMs = 15_000)
            if (rootResult.success || rootResult.combined.contains("new state", ignoreCase = true)) {
                result = rootResult
            }
        }
        val ok = result.success || result.combined.contains("new state", ignoreCase = true)
        if (!ok) {
            throw AppOperationException(
                "Gagal ${if (enable) "mengaktifkan" else "menonaktifkan"} $pkg: ${result.combined.ifBlank { "tanpa pesan" }.take(240)}"
            )
        }
        return result.combined.ifBlank { if (enable) "Aktif" else "Nonaktif" }.lines().first().take(160)
    }

    suspend fun runOptimizeAction(action: OptimizeAction): OptimizeStepResult {
        val start = System.currentTimeMillis()
        val command = when (action) {
            OptimizeAction.TRIM_CACHE -> "pm trim-caches 512M"
            OptimizeAction.KILL_BACKGROUND -> "am kill-all"
            OptimizeAction.REDUCE_ANIMATION ->
                "settings put global window_animation_scale 0.5; " +
                    "settings put global transition_animation_scale 0.5; " +
                    "settings put global animator_duration_scale 0.5"
        }
        var result = client.execute(command, timeoutMs = 20_000)
        if (action == OptimizeAction.TRIM_CACHE && !result.success) {
            val rootResult = client.execute("su -c ${shQuote(command)}", timeoutMs = 20_000)
            if (rootResult.success) result = rootResult
        }
        val duration = System.currentTimeMillis() - start
        val text = result.combined.trim()
        val failed = !result.success || text.contains("Error", ignoreCase = true) ||
            text.contains("Exception", ignoreCase = true) || text.contains("denied", ignoreCase = true)
        return OptimizeStepResult(
            action = action,
            status = if (failed) "GAGAL" else "SELESAI",
            message = text.ifBlank { if (failed) "Perintah ditolak STB" else "Berhasil dijalankan" }.lines().take(3).joinToString(" ").take(240),
            durationMs = duration,
        )
    }

    suspend fun scanBluetoothUsb(): BluetoothInfo {
        val command = buildString {
            append("echo __USB__; grep -H . /sys/bus/usb/devices/*/idVendor /sys/bus/usb/devices/*/idProduct ")
            append("/sys/bus/usb/devices/*/product /sys/bus/usb/devices/*/manufacturer /sys/bus/usb/devices/*/bDeviceClass 2>/dev/null; ")
            append("echo __USBDRV__; ls -l /sys/bus/usb/devices/*/driver 2>/dev/null; ")
            append("echo __BT__; dumpsys bluetooth_manager 2>/dev/null | grep -iE 'Bonded devices|^[[:space:]]*[0-9A-Fa-f]{2}:[0-9A-Fa-f]{2}:|enabled:|state:' | head -40; ")
            append("echo __SET__; settings get global bluetooth_on 2>/dev/null; ")
            append("echo __SVC__; service list 2>/dev/null | grep -i bluetooth | head -10; ")
            append("echo __OTG__; dumpsys usb 2>/dev/null | grep -iE 'otg|connected|function' | head -12; ")
            append("echo __END__")
        }
        val result = client.execute(command, timeoutMs = 20_000)
        val sections = Parser.parseMarkerSections(
            result.stdout.ifBlank { result.combined },
            listOf("__USB__", "__USBDRV__", "__BT__", "__SET__", "__SVC__", "__OTG__", "__END__"),
        )
        val usbSection = buildUsbSection(sections["__USB__"].orEmpty(), sections["__USBDRV__"].orEmpty())
        return Parser.parseUsbBluetooth(
            usbSection = usbSection,
            btSection = sections["__BT__"].orEmpty(),
            settingsSection = sections["__SET__"].orEmpty(),
            serviceSection = sections["__SVC__"].orEmpty(),
            otgSection = sections["__OTG__"].orEmpty(),
        )
    }

    private fun buildUsbSection(usbRaw: String, driverRaw: String): String {
        val fields = linkedMapOf<String, MutableMap<String, String>>()
        val pathRegex = Regex("""/sys/bus/usb/devices/([^/]+)/([^/]+)$""")
        for (line in usbRaw.lines()) {
            val separator = line.indexOf(':')
            if (separator <= 0) continue
            val path = line.substring(0, separator).trim()
            val value = line.substring(separator + 1).trim()
            val match = pathRegex.find(path) ?: continue
            fields.getOrPut(match.groupValues[1]) { linkedMapOf() }[match.groupValues[2]] = value
        }
        val drivers = mutableMapOf<String, String>()
        val driverRegex = Regex("""/sys/bus/usb/devices/([^/]+)/driver\s*->\s*(.+)$""")
        for (line in driverRaw.lines()) {
            val match = driverRegex.find(line) ?: continue
            drivers[match.groupValues[1]] = match.groupValues[2].trim().substringAfterLast('/')
        }
        return fields.entries.joinToString("\n") { (device, map) ->
            "DEV|$device|${map["idVendor"].orEmpty()}|${map["idProduct"].orEmpty()}|" +
                "${map["product"].orEmpty()}|${map["manufacturer"].orEmpty()}|" +
                "${map["bDeviceClass"].orEmpty()}|${drivers[device].orEmpty()}"
        }
    }

    suspend fun listPartitions(rootAvailable: Boolean): List<PartitionInfo> {
        if (!rootAvailable) return emptyList()
        val inner = "for d in /dev/block/by-name /dev/block/platform/*/by-name; do " +
            "if [ -d \"\$d\" ]; then for f in \"\$d\"/*; do [ -e \"\$f\" ] || continue; " +
            "n=\$(basename \"\$f\" 2>/dev/null); p=\$(readlink -f \"\$f\" 2>/dev/null); " +
            "s=\$(blockdev --getsize64 \"\$f\" 2>/dev/null); " +
            "if [ -z \"\$s\" ]; then s=\$(cat \"/sys/class/block/\$n/size\" 2>/dev/null); [ -n \"\$s\" ] && s=\$((s*512)); fi; " +
            "echo \"\$n|\$p|\$s\"; done; fi; done"
        val result = client.execute("su -c ${shQuote(inner)}", timeoutMs = 20_000)
        val parsed = Parser.parsePartitions(result.stdout.ifBlank { result.combined }, rootAvailable)
        if (parsed.isEmpty()) {
            val fallback = client.execute(
                "su -c ${shQuote("ls -l /dev/block/by-name /dev/block/platform/*/by-name 2>/dev/null")}",
                timeoutMs = 15_000,
            )
            val rows = fallback.combined.lines().mapNotNull { line ->
                val match = Regex("""(?:.*/)?([A-Za-z0-9_.-]+)\s*->\s*(.+)$""").find(line) ?: return@mapNotNull null
                val name = match.groupValues[1]
                val target = match.groupValues[2].trim()
                val resolved = if (target.startsWith("/")) target else target
                "$name|$resolved|0"
            }
            if (rows.isNotEmpty()) {
                return Parser.parsePartitions(rows.joinToString("\n"), rootAvailable)
            }
        }
        return parsed
    }

    suspend fun backupPartition(
        partition: PartitionInfo,
        output: OutputStream,
        isCancelled: () -> Boolean = { false },
        onProgress: (Long) -> Unit = {},
    ): String {
        if (!partition.readable) throw AppOperationException("Partisi ${partition.name} tidak dapat dibaca (butuh root atau ukuran tidak diketahui).")
        validateBlockPath(partition.blockPath)
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val command = "su -c ${shQuote("cat ${partition.blockPath}")}"
        client.readService("exec:$command", timeoutMs = 120_000) { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                if (isCancelled()) throw CancellationException("Backup dibatalkan")
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                try {
                    output.write(buffer, 0, read)
                } catch (e: IOException) {
                    throw AppOperationException("Gagal menulis file backup: ${e.message ?: "penyimpanan tidak dapat ditulis"}", e)
                }
                digest.update(buffer, 0, read)
                total += read
                onProgress(total)
            }
            try {
                output.flush()
            } catch (e: IOException) {
                throw AppOperationException("Gagal menyelesaikan file backup: ${e.message ?: "penyimpanan penuh"}", e)
            }
        }
        if (total <= 0L) throw AppOperationException("Backup kosong: tidak ada data yang terbaca dari ${partition.name}.")
        if (partition.sizeBytes > 0 && total != partition.sizeBytes) {
            throw AppOperationException(
                "Ukuran backup ($total byte) tidak sama dengan ukuran partisi (${partition.sizeBytes} byte). Backup tidak lengkap."
            )
        }
        return digest.digest().toHex()
    }

    suspend fun hashPartition(
        blockPath: String,
        expectedSize: Long = 0,
        onProgress: (Long) -> Unit = {},
    ): String {
        validateBlockPath(blockPath)
        val command = "su -c ${shQuote("sha256sum $blockPath")}"
        val result = runCatching { client.execute(command, timeoutMs = 60_000) }.getOrNull()
        if (result != null) {
            val candidate = result.stdout.trim().split(Regex("\\s+")).firstOrNull()?.lowercase().orEmpty()
            if (result.success && Regex("^[0-9a-f]{64}$").matches(candidate)) {
                if (expectedSize > 0) onProgress(expectedSize)
                return candidate
            }
        }
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        val readCommand = "su -c ${shQuote("cat $blockPath")}"
        client.readService("exec:$readCommand", timeoutMs = 120_000) { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (read == 0) continue
                digest.update(buffer, 0, read)
                total += read
                onProgress(total)
            }
        }
        if (expectedSize > 0 && total != expectedSize) {
            throw AppOperationException("Verifikasi baca gagal: ukuran partisi ($total) berbeda dari backup ($expectedSize).")
        }
        return digest.digest().toHex()
    }

    suspend fun restorePartition(
        partition: PartitionInfo,
        metadata: BackupMetadata,
        input: InputStream,
        onProgress: (Long) -> Unit = {},
        onStage: (String) -> Unit = {},
    ): String {
        if (!partition.restoreAllowed) {
            throw AppOperationException("Restore ke partisi ${partition.name} diblokir karena termasuk partisi sistem khusus.")
        }
        validateBlockPath(partition.blockPath)
        if (metadata.blockPath != partition.blockPath) {
            throw AppOperationException("Path block target berbeda dari metadata backup.")
        }
        if (metadata.sizeBytes != partition.sizeBytes) {
            throw AppOperationException("Ukuran partisi target berbeda dari metadata backup.")
        }
        val inner = "dd of=${partition.blockPath} bs=4096 2>&1 && sync"
        val result = client.writeCommandWithInput(
            command = "su -c ${shQuote(inner)}",
            inputStream = input,
            totalBytes = metadata.sizeBytes,
            timeoutMs = 180_000,
            onProgress = onProgress,
        )
        if (!result.success) {
            throw AppOperationException(
                "Penulisan partisi gagal (exit ${result.exitCode}): ${result.combined.trim().takeLast(300).ifBlank { "tanpa pesan" }}"
            )
        }
        onStage("Memverifikasi SHA-256 partisi...")
        val readback = hashPartition(partition.blockPath, partition.sizeBytes) {}
        if (!readback.equals(metadata.sha256, ignoreCase = true)) {
            throw AppOperationException(
                "Verifikasi setelah restore gagal: SHA-256 partisi ($readback) tidak sama dengan backup (${metadata.sha256})."
            )
        }
        return readback
    }

    suspend fun log(
        device: String,
        action: String,
        status: String,
        result: String,
        durationMs: Long,
        message: String,
    ) {
        runCatching {
            logDao.insert(
                LogEntity(
                    timestamp = System.currentTimeMillis(),
                    device = device,
                    action = action,
                    result = result,
                    status = status,
                    durationMs = durationMs,
                    message = message.take(1000),
                )
            )
        }
    }

    suspend fun clearLogs() = logDao.clear()

    suspend fun allLogs(): List<LogEntity> = logDao.allLogs()

    suspend fun recordBackup(
        partitionName: String,
        fileName: String,
        imageUri: String,
        metaUri: String,
        sizeBytes: Long,
        sha256: String,
        device: DeviceInfo,
    ) {
        runCatching {
            backupDao.insert(
                BackupEntity(
                    createdAt = System.currentTimeMillis(),
                    partitionName = partitionName,
                    fileName = fileName,
                    metaUri = metaUri,
                    imageUri = imageUri,
                    sizeBytes = sizeBytes,
                    sha256 = sha256,
                    deviceModel = device.model,
                    deviceFingerprint = device.fingerprint,
                    status = "BERHASIL",
                )
            )
        }
    }

    fun buildBackupMetadata(device: DeviceInfo, partition: PartitionInfo, sizeBytes: Long, sha256: String): BackupMetadata {
        return BackupMetadata(
            formatVersion = 1,
            appVersion = BuildConfig.VERSION_NAME,
            createdAt = System.currentTimeMillis(),
            partitionName = partition.name,
            blockPath = partition.blockPath,
            sizeBytes = sizeBytes,
            sha256 = sha256,
            model = device.model,
            manufacturer = device.manufacturer,
            board = device.board,
            androidVersion = device.androidVersion,
            fingerprint = device.fingerprint,
            serial = device.serial,
            sourceHost = device.connectedHost,
        )
    }

    suspend fun savedDevice(host: String, port: Int): SavedDeviceEntity? = deviceDao.find(host, port)

    suspend fun saveDevice(host: String, port: Int, info: DeviceInfo) {
        if (!settings.settings.value.saveDevices) return
        runCatching {
            deviceDao.upsert(
                SavedDeviceEntity(
                    address = host,
                    port = port,
                    label = info.displayName.ifBlank { host },
                    model = info.model,
                    fingerprint = info.fingerprint,
                    serial = info.serial,
                    lastConnectedAt = System.currentTimeMillis(),
                )
            )
        }
    }

    suspend fun deleteSavedDevice(host: String, port: Int) = deviceDao.delete(host, port)

    fun observeLogs() = logDao.observeLogs()
    fun observeBackups() = backupDao.observeBackups()
    fun observeDevices() = deviceDao.observeDevices()

    fun buildReportText(
        device: DeviceInfo?,
        metrics: Metrics?,
        packages: List<StbAppPackage>,
        partitions: List<PartitionInfo>,
        bluetooth: BluetoothInfo?,
        logs: List<LogEntity>,
        backups: List<BackupEntity>,
    ): String {
        val sb = StringBuilder()
        sb.appendLine("MIKHAYLACOMP STB REPAIR MOBILE — LAPORAN")
        sb.appendLine("Dibuat: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", java.util.Locale.US).format(java.util.Date())}")
        sb.appendLine("Versi aplikasi: ${BuildConfig.VERSION_NAME} (${BuildConfig.ADB_HOST_VERSION})")
        sb.appendLine()
        sb.appendLine("== PERANGKAT ==")
        if (device == null) {
            sb.appendLine("Belum ada perangkat terhubung.")
        } else {
            sb.appendLine("Model: ${device.model}")
            sb.appendLine("Manufacturer: ${device.manufacturer}")
            sb.appendLine("Android: ${device.androidVersion} (SDK ${device.sdk})")
            sb.appendLine("Board/Platform: ${device.board} / ${device.platform}")
            sb.appendLine("Fingerprint: ${device.fingerprint}")
            sb.appendLine("Serial: ${device.serial}")
            sb.appendLine("Alamat: ${device.connectedHost}:${device.connectedPort} (IP STB: ${device.deviceIp.ifBlank { "-" }})")
            sb.appendLine("Root: ${if (device.rootAvailable) "Tersedia" else "Tidak tersedia"} (${device.rootMessage.ifBlank { "-" }})")
            sb.appendLine("Shell v2: ${if (device.shellV2) "Ya" else "Tidak"}")
        }
        sb.appendLine()
        sb.appendLine("== METRIK TERAKHIR ==")
        if (metrics == null) {
            sb.appendLine("Belum ada data metrik.")
        } else {
            sb.appendLine("Suhu: ${metrics.temperatureC?.let { String.format(java.util.Locale.US, "%.1f°C", it) } ?: "Tidak tersedia"} (${metrics.primaryThermalType.ifBlank { "-" }})")
            sb.appendLine("Beban CPU: ${metrics.cpuLoadPercent?.let { String.format(java.util.Locale.US, "%.1f%%", it) } ?: "Tidak tersedia"}")
            sb.appendLine("RAM: ${formatKb(metrics.ramUsedKb)} / ${formatKb(metrics.ramTotalKb)}")
            sb.appendLine("Storage /data: ${formatKb(metrics.storageUsedKb)} / ${formatKb(metrics.storageTotalKb)}")
        }
        sb.appendLine()
        sb.appendLine("== RINGKASAN PACKAGE ==")
        sb.appendLine("Total: ${packages.size}, aktif: ${packages.count { it.enabled }}, nonaktif: ${packages.count { !it.enabled }}, dilindungi: ${packages.count { it.risk == RiskLevel.DILINDUNGI }}")
        for (pkg in packages.filter { !it.enabled }) {
            sb.appendLine("  [nonaktif] ${pkg.packageName} (${pkg.label})")
        }
        sb.appendLine()
        sb.appendLine("== PARTISI ==")
        if (partitions.isEmpty()) {
            sb.appendLine("Tidak ada data partisi (root diperlukan).")
        } else {
            for (p in partitions) {
                sb.appendLine("  ${p.name} | ${p.blockPath} | ${p.sizeBytes} byte | ${if (p.restoreAllowed) "restore diizinkan" else "restore diblokir"}")
            }
        }
        sb.appendLine()
        sb.appendLine("== USB / BLUETOOTH ==")
        if (bluetooth == null) {
            sb.appendLine("Belum dipindai.")
        } else {
            sb.appendLine("Bluetooth STB: ${bluetooth.adapterState}")
            sb.appendLine("OTG: ${bluetooth.otgDetail.ifBlank { if (bluetooth.otgDetected) "Perangkat USB terdeteksi" else "Tidak ada perangkat USB terdeteksi" }}")
            sb.appendLine("Perangkat USB: ${bluetooth.usbDevices.size}")
            for (u in bluetooth.usbDevices) sb.appendLine("  ${u.vidPid} | ${u.productName.ifBlank { "-" }} | ${u.chipset} | driver ${u.driver.ifBlank { "-" }}")
            sb.appendLine("Perangkat Bluetooth terpasang: ${if (bluetooth.pairedDevices.isEmpty()) "-" else bluetooth.pairedDevices.joinToString(", ")}")
        }
        sb.appendLine()
        sb.appendLine("== BACKUP TERCATAT ==")
        if (backups.isEmpty()) {
            sb.appendLine("Belum ada backup.")
        } else {
            for (b in backups) {
                sb.appendLine("  ${b.partitionName} | ${b.fileName} | ${b.sizeBytes} byte | SHA-256 ${b.sha256}")
            }
        }
        sb.appendLine()
        sb.appendLine("== RIWAYAT AKSI (${logs.size}) ==")
        val format = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        for (log in logs.takeLast(200)) {
            sb.appendLine("${format.format(java.util.Date(log.timestamp))} | ${log.device} | ${log.action} | ${log.status} | ${log.result} | ${log.durationMs} ms | ${log.message}")
        }
        return sb.toString()
    }

    fun buildLogsJson(logs: List<LogEntity>): String {
        val array = org.json.JSONArray()
        for (log in logs) {
            array.put(org.json.JSONObject().apply {
                put("timestamp", log.timestamp)
                put("device", log.device)
                put("action", log.action)
                put("status", log.status)
                put("result", log.result)
                put("duration_ms", log.durationMs)
                put("message", log.message)
            })
        }
        return array.toString(2)
    }

    private fun validateBlockPath(path: String) {
        if (!BLOCK_PATH_REGEX.matches(path)) {
            throw AppOperationException("Path block device tidak valid: $path")
        }
    }
}
