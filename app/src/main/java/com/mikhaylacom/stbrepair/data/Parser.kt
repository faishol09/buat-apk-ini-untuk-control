package com.mikhaylacom.stbrepair.data

object Parser {

    fun parseMarkerSections(output: String, markers: List<String>): Map<String, String> {
        val map = markers.associateWith { StringBuilder() }
        var current: String? = null
        for (rawLine in output.lines()) {
            val line = rawLine.trimEnd('\r')
            if (markers.contains(line)) {
                current = line
                continue
            }
            val key = current ?: continue
            val sb = map[key] ?: continue
            if (sb.isNotEmpty()) sb.append('\n')
            sb.append(line)
        }
        return map.mapValues { it.value.toString().trim() }
    }

    fun parseDeviceIdentity(
        output: String,
        host: String,
        port: Int,
        shellV2: Boolean,
        banner: String,
    ): DeviceInfo {
        val markers = listOf(
            "__MODEL__", "__MANUFACTURER__", "__RELEASE__", "__SDK__", "__BOARD__",
            "__PLATFORM__", "__HARDWARE__", "__FINGERPRINT__", "__SERIAL__", "__IP__", "__END__",
        )
        val sections = parseMarkerSections(output, markers)
        return DeviceInfo(
            model = sections["__MODEL__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            manufacturer = sections["__MANUFACTURER__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            androidVersion = sections["__RELEASE__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            sdk = sections["__SDK__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            board = sections["__BOARD__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            platform = sections["__PLATFORM__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            hardware = sections["__HARDWARE__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            fingerprint = sections["__FINGERPRINT__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            serial = sections["__SERIAL__"].orEmpty().lines().firstOrNull().orEmpty().trim(),
            deviceIp = parseFirstIp(sections["__IP__"].orEmpty()),
            connectedHost = host,
            connectedPort = port,
            shellV2 = shellV2,
            banner = banner,
        )
    }

    fun parseRootCheck(output: String): Pair<Boolean, String> {
        val text = output.trim()
        return if (text.contains("uid=0")) {
            true to text.lineSequence().firstOrNull { it.contains("uid=0") }?.trim().orEmpty()
        } else {
            false to when {
                text.contains("not found", ignoreCase = true) -> "su tidak ditemukan di STB"
                text.contains("denied", ignoreCase = true) || text.contains("permission", ignoreCase = true) ->
                    "akses su ditolak"
                text.isBlank() -> "tidak ada respons dari su"
                else -> text.lines().firstOrNull()?.take(80).orEmpty()
            }
        }
    }

    fun parseMetrics(output: String): Metrics {
        val markers = listOf("__LOAD__", "__CORES__", "__MEM__", "__DF__", "__FREQ__", "__TZ__", "__END__")
        val sections = parseMarkerSections(output, markers)

        val loadAvg = sections["__LOAD__"].orEmpty().lineSequence().firstOrNull()
            ?.trim()?.split(Regex("\\s+"))?.firstOrNull()?.toDoubleOrNull()
        val cores = sections["__CORES__"].orEmpty().lineSequence()
            .firstOrNull()?.trim()?.toIntOrNull() ?: 0

        var ramTotalKb = 0L
        var ramAvailableKb = 0L
        for (line in sections["__MEM__"].orEmpty().lines()) {
            val parts = line.split(":")
            if (parts.size < 2) continue
            val value = parts[1].trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull() ?: continue
            when (parts[0].trim()) {
                "MemTotal" -> ramTotalKb = value
                "MemAvailable" -> ramAvailableKb = value
            }
        }
        if (ramAvailableKb == 0L) {
            var free = 0L
            var buffers = 0L
            var cached = 0L
            for (line in sections["__MEM__"].orEmpty().lines()) {
                val parts = line.split(":")
                if (parts.size < 2) continue
                val value = parts[1].trim().split(Regex("\\s+")).firstOrNull()?.toLongOrNull() ?: continue
                when (parts[0].trim()) {
                    "MemFree" -> free = value
                    "Buffers" -> buffers = value
                    "Cached" -> cached = value
                }
            }
            ramAvailableKb = free + buffers + cached
        }

        val df = parseDf(sections["__DF__"].orEmpty())

        val freqMhz = sections["__FREQ__"].orEmpty().lineSequence()
            .firstOrNull()?.trim()?.toLongOrNull()?.div(1000.0)

        val zones = parseThermalZones(sections["__TZ__"].orEmpty())
        val cpuLoad = if (cores > 0 && loadAvg != null) {
            (loadAvg / cores * 100.0).coerceIn(0.0, 100.0)
        } else null

        val primary = pickPrimaryZone(zones)
        return Metrics(
            temperatureC = primary?.temperatureC,
            primaryThermalType = primary?.type.orEmpty(),
            cpuLoadPercent = cpuLoad,
            cpuFrequencyMhz = freqMhz,
            loadAverage1 = loadAvg,
            coreCount = cores,
            ramTotalKb = ramTotalKb,
            ramUsedKb = (ramTotalKb - ramAvailableKb).coerceAtLeast(0),
            storageTotalKb = df?.first ?: 0,
            storageUsedKb = df?.second ?: 0,
            thermalZones = zones,
        )
    }

    fun parseThermalZones(section: String): List<ThermalZone> {
        val values = mutableMapOf<String, Pair<String, String>>()
        for (line in section.lines()) {
            val trimmed = line.trim()
            if (trimmed.isBlank()) continue
            val parts = trimmed.split("|")
            if (parts.size < 2) continue
            val type = parts[0].trim()
            val raw = parts[1].trim()
            if (type.isBlank() || raw.isBlank()) continue
            values[type] = type to raw
        }
        return values.values.map { (type, raw) ->
            val numeric = raw.toDoubleOrNull()
            val celsius = when {
                numeric == null -> null
                numeric > 1000 -> numeric / 1000.0
                numeric > 200 -> numeric / 10.0
                else -> numeric
            }
            val valid = celsius != null && celsius in -20.0..150.0
            ThermalZone(type, if (valid) celsius else null, raw)
        }.sortedBy { it.type }
    }

    private fun pickPrimaryZone(zones: List<ThermalZone>): ThermalZone? {
        val valid = zones.filter { it.temperatureC != null }
        if (valid.isEmpty()) return null
        val preferred = valid.filter {
            val t = it.type.lowercase()
            listOf("cpu", "soc", "core", "tsensor", "tsens", "ap_thermal", "gpu_thermal", "thermal").any { key -> t.contains(key) }
        }
        return (preferred.ifEmpty { valid }).maxByOrNull { it.temperatureC ?: 0.0 }
    }

    private fun parseDf(section: String): Pair<Long, Long>? {
        val rows = section.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (rows.size < 2) return null
        val last = rows.last().split(Regex("\\s+"))
        if (last.size < 3) return null
        val total = last.getOrNull(1)?.toLongOrNull() ?: return null
        val used = last.getOrNull(2)?.toLongOrNull() ?: return null
        if (total <= 0) return null
        return total to used
    }

    fun parseFirstIp(section: String): String {
        val regex = Regex("""inet\s+(\d{1,3}(?:\.\d{1,3}){3})""")
        for (line in section.lines()) {
            val match = regex.find(line) ?: continue
            val ip = match.groupValues[1]
            if (!ip.startsWith("127.")) return ip
        }
        return ""
    }

    fun parsePackages(output: String): List<StbAppPackage> {
        val markers = listOf("__ALL__", "__USER__", "__SYS__", "__DIS__", "__END__")
        val sections = parseMarkerSections(output, markers)
        data class Row(val pkg: String, val path: String?)
        val rows = mutableListOf<Row>()
        for (line in sections["__ALL__"].orEmpty().lines()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("package:")) continue
            val body = trimmed.removePrefix("package:")
            val pkg = body.substringAfterLast('=', "").trim()
            if (pkg.isBlank()) continue
            val path = if (body.contains('=')) body.substringBeforeLast('=').trim() else null
            rows.add(Row(pkg, path))
        }
        if (rows.isEmpty()) {
            for (line in sections["__SYS__"].orEmpty().lines() + sections["__USER__"].orEmpty().lines()) {
                val pkg = line.trim().removePrefix("package:").trim()
                if (pkg.isNotBlank()) rows.add(Row(pkg, null))
            }
        }
        val userSet = sections["__USER__"].orEmpty().lines()
            .map { it.trim().removePrefix("package:").trim() }.toHashSet()
        val disabledSet = sections["__DIS__"].orEmpty().lines()
            .map { it.trim().removePrefix("package:").trim() }.toHashSet()
        val systemSet = sections["__SYS__"].orEmpty().lines()
            .map { it.trim().removePrefix("package:").trim() }.toHashSet()

        return rows.distinctBy { it.pkg }.map { row ->
            val isSystem = if (systemSet.contains(row.pkg)) true else !userSet.contains(row.pkg)
            PackageClassifier.classify(
                packageName = row.pkg,
                isSystem = isSystem,
                enabled = !disabledSet.contains(row.pkg),
                apkPath = row.path,
            )
        }
    }

    fun parsePartitions(output: String, rootAvailable: Boolean): List<PartitionInfo> {
        val rows = mutableListOf<Triple<String, String, Long>>()
        for (line in output.lines()) {
            val trimmed = line.trim()
            if (trimmed.isBlank() || trimmed.contains("denied") || trimmed.contains("not found")) continue
            val parts = trimmed.split("|")
            if (parts.size < 3) continue
            val name = parts[0].trim()
            val path = parts[1].trim()
            val size = parts.getOrNull(2)?.trim()?.toLongOrNull() ?: -1L
            if (name.isBlank() || path.isBlank() || !path.startsWith("/dev/")) continue
            rows.add(Triple(name, path, size))
        }
        return rows
            .groupBy { it.first }
            .map { (name, group) ->
                val best = group.maxByOrNull { it.third } ?: group.first()
                PartitionInfo(
                    name = name,
                    blockPath = best.second,
                    sizeBytes = best.third,
                    readable = rootAvailable && best.third > 0,
                    restoreAllowed = PartitionClassifier.isRestoreAllowed(name),
                    note = PartitionClassifier.noteFor(name, best.third, rootAvailable),
                )
            }
            .sortedBy { it.name }
    }

    fun parseUsbBluetooth(
        usbSection: String,
        btSection: String,
        settingsSection: String,
        serviceSection: String,
        otgSection: String,
    ): BluetoothInfo {
        val devices = mutableListOf<UsbDeviceInfo>()
        for (line in usbSection.lines()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("DEV|")) continue
            val parts = trimmed.split("|")
            if (parts.size < 8) continue
            val vid = parts[2].trim()
            val pid = parts[3].trim()
            if (vid.isBlank() || pid.isBlank()) continue
            if (vid.equals("1d6b", ignoreCase = true)) continue
            devices.add(
                UsbDeviceInfo(
                    sysfsPath = parts[1].trim(),
                    vendorId = vid,
                    productId = pid,
                    productName = parts[4].trim(),
                    manufacturer = parts[5].trim(),
                    chipset = ChipsetDetector.chipsetFor(vid, pid),
                    driver = parts[7].trim(),
                    deviceClass = parts[6].trim(),
                )
            )
        }
        val settingRaw = settingsSection.trim()
        val adapterEnabled = when (settingRaw) {
            "1" -> true
            "0" -> false
            else -> null
        }
        val paired = Regex("""([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}""")
            .findAll(btSection)
            .map { it.value.uppercase() }
            .distinct()
            .toList()
        val servicePresent = serviceSection.lineSequence().any { it.contains("bluetooth", ignoreCase = true) }
        return BluetoothInfo(
            adapterEnabled = adapterEnabled,
            adapterState = when (adapterEnabled) {
                true -> "Aktif"
                false -> "Nonaktif"
                null -> "Tidak diketahui"
            },
            pairedDevices = paired,
            otgDetected = devices.isNotEmpty(),
            otgDetail = otgSection.lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty(),
            usbDevices = devices,
            bluetoothServicePresent = servicePresent,
        )
    }
}

object PartitionClassifier {
    private val blocked = setOf(
        "system", "vendor", "product", "odm", "system_ext", "vendor_dlkm", "odm_dlkm",
        "super", "userdata", "data", "cache", "metadata", "misc", "frp", "persist",
        "persistbak", "param", "bootloader", "preloader", "lk", "lk2", "tee", "tee1", "tee2",
        "vbmeta", "vbmeta_system", "vbmeta_vendor", "splash", "logo", "factory", "reserved", "expdb",
    )

    fun isRestoreAllowed(name: String): Boolean {
        val lower = name.lowercase()
        if (blocked.contains(lower)) return false
        if (lower.startsWith("vbmeta")) return false
        if (lower.startsWith("tee")) return false
        if (lower.startsWith("lk")) return false
        return true
    }

    fun noteFor(name: String, sizeBytes: Long, rootAvailable: Boolean): String {
        val allowed = isRestoreAllowed(name)
        val sizeNote = when {
            sizeBytes > 0 -> ""
            else -> " • ukuran tidak terbaca"
        }
        val accessNote = if (rootAvailable) "" else " • butuh root"
        return when {
            !allowed -> "Restore diblokir (prosedur khusus)$sizeNote$accessNote"
            sizeBytes <= 0 -> "Tidak dapat dibaca$accessNote"
            else -> "Dapat dibackup dan di-restore$accessNote"
        }
    }
}

object PackageClassifier {
    private val protectedExact = setOf(
        "android", "com.android.systemui", "com.android.settings", "com.android.phone",
        "com.android.shell", "com.android.keychain", "com.android.providers.settings",
        "com.android.packageinstaller", "com.google.android.packageinstaller",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        "com.android.externalstorage", "com.android.documentsui", "com.android.bluetooth",
        "com.android.networkstack", "com.android.networkstack.inprocess",
        "com.android.wifi", "com.android.wifi.dialog", "com.android.inputmethod.latin",
        "com.android.inputmethod.pinyin", "com.android.inputdevices", "com.android.server.telecom",
        "com.android.se", "com.android.statementservice", "com.android.localtransport",
        "com.android.timezone.data", "com.android.cts.privileged.cts", "com.android.tv.settings",
        "com.google.android.tvlauncher", "com.android.launcher3", "com.android.deskclock",
        "com.android.webview", "com.google.android.webview", "com.android.webkit",
    )

    private val protectedPrefix = listOf(
        "com.android.providers.",
        "com.android.launcher",
        "com.android.inputmethod",
        "com.android.systemui",
        "com.droidlogic",
        "com.amlogic",
        "com.android.settings",
        "com.android.system",
    )

    private val cautiousKeywords = listOf(
        "gms", "vending", "gsf", "webview", "media", "download", "sharedstorage",
        "musicfx", "soundpicker", "camera", "messaging", "contacts", "dialer", "telecom",
        "print", "partnerbookmarks", "bookmark", "setupwizard", "partnersetup",
        "wellbeing", "gmsconfig", " CarrierConfig", "carrierconfig", "mtp", "usb",
    )

    private val safeKeywords = listOf(
        "youtube", "netflix", "chrome", "gmail", "maps", "photos", "play.games", "play.music",
        "play.movies", "play.videos", "youtube.music", "youtube.kids", "talk", "duo", "meet",
        "hangouts", "spotify", "facebook", "instagram", "tiktok", "twitter", "hulu",
        "amazon", "primevideo", "disney", "iqiyi", "viu", "wetv", "vidio", "dreams",
        "wallpaper", "livewallpaper", "printspooler", "bips", "egg", "htmlviewer",
        "docs", "drive", "sheets", "slides", "keep", "tango", "vpnclient", "preinstaller",
        "games", "arcore", "vr", "daydream", "fitness", "wearable", "wear",
    )

    private val labelMap = mapOf(
        "com.google.android.youtube" to "YouTube",
        "com.google.android.youtube.tv" to "YouTube for Android TV",
        "com.google.android.apps.youtube.music" to "YouTube Music",
        "com.google.android.apps.youtube.kids" to "YouTube Kids",
        "com.google.android.apps.photos" to "Google Photos",
        "com.google.android.apps.maps" to "Google Maps",
        "com.google.android.apps.docs" to "Google Drive",
        "com.google.android.apps.tachyon" to "Google Meet",
        "com.google.android.gm" to "Gmail",
        "com.google.android.gms" to "Google Play services",
        "com.google.android.gsf" to "Google Services Framework",
        "com.google.android.vending" to "Google Play Store",
        "com.google.android.tvlauncher" to "Android TV Launcher",
        "com.google.android.play.games" to "Google Play Games",
        "com.google.android.videos" to "Google TV / Play Movies",
        "com.google.android.music" to "Google Play Music",
        "com.google.android.tts" to "Google Text-to-Speech",
        "com.google.android.inputmethod.latin" to "Gboard",
        "com.google.android.webview" to "Android System WebView",
        "com.android.chrome" to "Chrome",
        "com.netflix.ninja" to "Netflix",
        "com.netflix.mediaclient" to "Netflix",
        "com.spotify.tv.android" to "Spotify",
        "com.spotify.music" to "Spotify",
        "com.amazon.amazonvideo.livingroom" to "Prime Video",
        "com.amazon.avod.thirdpartyclient" to "Prime Video",
        "com.hulu.livingroomplus" to "Hulu",
        "com.android.vending" to "Google Play Store",
        "com.android.systemui" to "System UI",
        "com.android.settings" to "Pengaturan",
        "com.android.deskclock" to "Jam",
        "com.android.email" to "Email",
        "com.android.calendar" to "Kalender",
        "com.android.gallery3d" to "Galeri",
        "com.droidlogic.tvinput" to "TV Input (DroidLogic)",
        "com.droidlogic" to "DroidLogic TV",
    )

    fun friendlyLabel(pkg: String): String {
        labelMap[pkg]?.let { return it }
        val last = pkg.substringAfterLast('.')
        val spaced = last.replace('_', ' ').replace('-', ' ').trim()
        if (spaced.isBlank()) return pkg
        return spaced.split(' ').joinToString(" ") { word ->
            word.replaceFirstChar { c -> c.uppercaseChar() }
        }
    }

    fun classify(packageName: String, isSystem: Boolean, enabled: Boolean, apkPath: String?): StbAppPackage {
        val lower = packageName.lowercase()
        val isProtected = protectedExact.contains(lower) ||
            protectedPrefix.any { lower.startsWith(it) } ||
            lower.endsWith(".launcher") ||
            lower.contains("inputmethod") ||
            lower.contains("systemui")
        val isCautious = !isProtected && cautiousKeywords.any { lower.contains(it.trim().lowercase()) }
        val isKnownSafe = safeKeywords.any { lower.contains(it) }
        val recommendation: String
        val reason: String
        val risk: RiskLevel
        when {
            isProtected -> {
                risk = RiskLevel.DILINDUNGI
                recommendation = "Jangan dinonaktifkan"
                reason = "Komponen inti sistem/TV; menonaktifkannya bisa membuat STB tidak stabil atau bootloop."
            }
            isCautious -> {
                risk = RiskLevel.HATI_HATI
                recommendation = "Periksa fungsi sebelum menonaktifkan"
                reason = "Layanan pendukung sistem; dinonaktifkan sementara dan diaktifkan kembali bila ada gejala."
            }
            isKnownSafe -> {
                risk = RiskLevel.AMAN
                recommendation = if (enabled) "Direkomendasikan untuk dinonaktifkan" else "Sudah dinonaktifkan"
                reason = "Bloat umum; menonaktifkan tidak memengaruhi fungsi inti STB."
            }
            !isSystem -> {
                risk = RiskLevel.AMAN
                recommendation = if (enabled) "Aplikasi pengguna; dinonaktifkan bila tidak dipakai" else "Sudah dinonaktifkan"
                reason = "Aplikasi yang diinstal pengguna; dapat diaktifkan kembali kapan saja."
            }
            else -> {
                risk = RiskLevel.HATI_HATI
                recommendation = "Periksa fungsi sebelum menonaktifkan"
                reason = "Aplikasi sistem; menonaktifkan bisa memengaruhi fitur tertentu."
            }
        }
        return StbAppPackage(
            packageName = packageName,
            apkPath = apkPath,
            isSystem = isSystem,
            enabled = enabled,
            label = friendlyLabel(packageName),
            risk = risk,
            recommendation = recommendation,
            reason = reason,
            rebuildAfterDisable = isSystem,
        )
    }
}

object ChipsetDetector {
    private val map = mapOf(
        "0a12:0001" to "CSR (Cambridge Silicon Radio)",
        "0a12:0040" to "CSR 8510",
        "0bda:8771" to "Realtek RTL8761B",
        "0bda:8761" to "Realtek RTL8761B",
        "0bda:c811" to "Realtek 8821CU WiFi-BT",
        "0bda:b812" to "Realtek 8812BU",
        "0a5c:21e8" to "Broadcom BCM20702",
        "0a5c:216f" to "Broadcom BCM43142",
        "0a5c:6412" to "Broadcom BCM2045",
        "0e8d:0608" to "MediaTek MT7662/MTK BT",
        "0e8d:7612" to "MediaTek MT7612U",
        "8087:0026" to "Intel AX201 Bluetooth",
        "8087:0a2a" to "Intel Bluetooth",
        "0cf3:3004" to "Qualcomm Atheros AR3012",
        "0cf3:e300" to "Qualcomm QCA61x4",
        "0489:e00d" to "Foxconn / Qualcomm",
        "1286:2046" to "Marvell Bluetooth",
    )

    fun chipsetFor(vid: String, pid: String): String {
        val key = "${vid.lowercase().removePrefix("0x")}:${pid.lowercase().removePrefix("0x")}"
        map[key]?.let { return it }
        return when (vid.lowercase()) {
            "0a12" -> "CSR Bluetooth (umum di dongle OTG)"
            "0bda" -> "Realtek"
            "0a5c" -> "Broadcom"
            "0e8d" -> "MediaTek"
            "8087" -> "Intel"
            "0cf3" -> "Qualcomm Atheros"
            "1d6b" -> "Linux Foundation (root hub)"
            else -> "Tidak dikenal"
        }
    }
}
