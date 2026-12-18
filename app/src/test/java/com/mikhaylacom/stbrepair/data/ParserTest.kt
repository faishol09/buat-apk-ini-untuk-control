package com.mikhaylacom.stbrepair.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserTest {

    private val identityOutput = """
        __MODEL__
        B860H V5
        __MANUFACTURER__
        Amlogic
        __RELEASE__
        9
        __SDK__
        28
        __BOARD__
        mbox
        __PLATFORM__
        g12a
        __HARDWARE__
        amlogic
        __FINGERPRINT__
        Amlogic/mbox/mbox:9/PPR1/1:userdebug/test-keys
        __SERIAL__
        ABC123
        __IP__
        inet 192.168.1.100/24 brd 192.168.1.255 scope global wlan0
        __END__
    """.trimIndent()

    private val metricsOutput = """
        __LOAD__
        0.50 0.40 0.30 1/100 1234
        __CORES__
        4
        __MEM__
        MemTotal:        2036652 kB
        MemFree:          200000 kB
        MemAvailable:    1018326 kB
        Buffers:            5000 kB
        Cached:           300000 kB
        __DF__
        /data 5000000 2000000 3000000 40% 200000 100000
        __FREQ__
        1400000
        __TZ__
        type: cpu-thermal, temp: 52000
        type: gpu-thermal, temp: 48000
        type: soc-thermal, temp: 60000
        __END__
    """.trimIndent()

    private val packageOutput = """
        __ALL__
        package:/system/app/YouTube/YouTube.apk=com.google.android.youtube
        package:/system/priv-app/Settings/Settings.apk=com.android.settings
        package:/data/app/com.example.player/base.apk=com.example.player
        package:/system/app/Netflix/Netflix.apk=com.netflix.mediaclient
        __USER__
        package:com.example.player
        __SYS__
        package:com.google.android.youtube
        package:com.android.settings
        package:com.netflix.mediaclient
        __DIS__
        package:com.google.android.youtube
        __END__
    """.trimIndent()

    private val partitionOutput = """
        system|/dev/block/by-name/system|1073741824
        system|/dev/block/platform/soc/system|1073741824
        userdata|/dev/block/by-name/userdata|4294967296
        cache|/dev/block/by-name/cache|268435456
        vendor|/dev/block/by-name/vendor|268435456
        boot|/dev/block/by-name/boot|33554432
        odm|/dev/block/by-name/odm|67108864
        custom|/dev/block/by-name/custom|104857600
        denied line|/dev/block/by-name/x|1
        bad|/notdev/nope|10
    """.trimIndent()

    @Test
    fun parseMarkerSectionsSplitsByMarker() {
        val sections = Parser.parseMarkerSections(identityOutput, listOf("__MODEL__", "__BOARD__"))
        assertEquals("B860H V5", sections["__MODEL__"])
        assertEquals("mbox", sections["__BOARD__"])
    }

    @Test
    fun parseDeviceIdentityReadsAllFieldsAndIp() {
        val info = Parser.parseDeviceIdentity(identityOutput, "192.168.1.100", 5555, true, "device")
        assertEquals("B860H V5", info.model)
        assertEquals("Amlogic", info.manufacturer)
        assertEquals("9", info.androidVersion)
        assertEquals("28", info.sdk)
        assertEquals("mbox", info.board)
        assertEquals("g12a", info.platform)
        assertEquals("Amlogic/mbox/mbox:9/PPR1/1:userdebug/test-keys", info.fingerprint)
        assertEquals("ABC123", info.serial)
        assertEquals("192.168.1.100", info.deviceIp)
        assertEquals("192.168.1.100", info.connectedHost)
        assertEquals(5555, info.connectedPort)
    }

    @Test
    fun parseRootCheckRecognizesRootAndFailures() {
        assertEquals(true, Parser.parseRootCheck("uid=0(root) gid=0(root)").first)
        assertEquals(false, Parser.parseRootCheck("/system/bin/sh: su: not found").first)
        assertEquals(false, Parser.parseRootCheck("Permission denied").first)
        assertEquals(false, Parser.parseRootCheck("   ").first)
    }

    @Test
    fun parseMetricsComputesLoadRamAndTemperature() {
        val metrics = Parser.parseMetrics(metricsOutput)
        assertEquals(4, metrics.coreCount)
        assertEquals(0.5, metrics.loadAverage1!!, 0.0001)
        assertEquals(12.5, metrics.cpuLoadPercent!!, 0.0001)
        assertEquals(2036652L, metrics.ramTotalKb)
        assertEquals(1018326L, metrics.ramUsedKb)
        assertEquals(1400.0, metrics.cpuFrequencyMhz!!, 0.0001)
        assertEquals(40.0, metrics.storagePercent!!, 0.01)
        assertEquals(3, metrics.thermalZones.size)
        assertNotNull(metrics.temperatureC)
        assertEquals(60.0, metrics.temperatureC!!, 0.0001)
        assertEquals("soc-thermal", metrics.primaryThermalType)
    }

    @Test
    fun parseMetricsFallsBackWhenMemAvailableMissing() {
        val fallback = metricsOutput.replace("MemAvailable:    1018326 kB", "")
        val metrics = Parser.parseMetrics(fallback)
        assertEquals(505000L, (metrics.ramTotalKb - metrics.ramUsedKb))
    }

    @Test
    fun parsePackagesClassifiesAndDeduplicates() {
        val packages = Parser.parsePackages(packageOutput)
        assertEquals(4, packages.size)
        val settings = packages.first { it.packageName == "com.android.settings" }
        assertEquals(RiskLevel.DILINDUNGI, settings.risk)
        assertTrue(settings.isSystem)
        assertTrue(settings.enabled)
        val youtube = packages.first { it.packageName == "com.google.android.youtube" }
        assertFalse(youtube.enabled)
        assertEquals(RiskLevel.AMAN, youtube.risk)
        val player = packages.first { it.packageName == "com.example.player" }
        assertFalse(player.isSystem)
        assertTrue(player.enabled)
    }

    @Test
    fun parsePartitionsKeepsBestPathFiltersBlockedAndSorts() {
        val partitions = Parser.parsePartitions(partitionOutput, rootAvailable = true)
        assertEquals(partitions.map { it.name }.sorted(), partitions.map { it.name })
        assertFalse(partitions.any { it.name == "x" })
        assertFalse(partitions.any { it.blockPath.startsWith("/notdev") })

        val system = partitions.first { it.name == "system" }
        assertFalse(system.restoreAllowed)
        assertTrue(system.readable)
        assertTrue(system.note.contains("diblokir", ignoreCase = true))

        val userdata = partitions.first { it.name == "userdata" }
        assertFalse(userdata.restoreAllowed)

        val custom = partitions.first { it.name == "custom" }
        assertTrue(custom.restoreAllowed)
        assertEquals(104857600L, custom.sizeBytes)
    }

    @Test
    fun parsePartitionsWithoutRootIsNotReadable() {
        val partitions = Parser.parsePartitions(partitionOutput, rootAvailable = false)
        assertTrue(partitions.all { !it.readable })
        assertTrue(partitions.first { it.name == "custom" }.note.contains("butuh root"))
    }

    @Test
    fun restoreBlockedForCriticalPartitionNames() {
        listOf("system", "vendor", "userdata", "data", "bootloader", "preloader", "lk", "lk2", "tee1", "vbmeta_system", "misc", "frp", "persist").forEach {
            assertFalse("Seharusnya diblokir: $it", PartitionClassifier.isRestoreAllowed(it))
        }
        listOf("boot", "recovery", "custom", "dtbo", "logo_a").forEach {
            assertTrue("Seharusnya diizinkan: $it", PartitionClassifier.isRestoreAllowed(it))
        }
    }

    @Test
    fun parseUsbBluetoothDetectsDongleChipsetAndAdapterState() {
        val usb = """
            DEV|/sys/bus/usb/devices/1-1|0a12|0001|CSR8510 A10|Cambridge Silicon Radio|e0|btusb
            DEV|/sys/bus/usb/devices/1-2|0bda|b811|802.11ac NIC|Realtek|00|rtl88x2bu
            DEV|/sys/bus/usb/devices/usb1|1d6b|0002|xHCI Host Controller|Linux|09|hub
        """.trimIndent()
        val bluetooth = Parser.parseUsbBluetooth(
            usbSection = usb,
            btSection = "Address: 11:22:33:44:55:66\nName: Remote",
            settingsSection = "1",
            serviceSection = "42 bluetooth (pid 123)",
            otgSection = "OTG detected",
        )
        assertTrue(bluetooth.adapterEnabled == true)
        assertEquals("Aktif", bluetooth.adapterState)
        assertEquals(listOf("11:22:33:44:55:66"), bluetooth.pairedDevices)
        assertEquals(2, bluetooth.usbDevices.size)
        assertTrue(bluetooth.bluetoothServicePresent)
        assertTrue(bluetooth.otgDetected)
        assertTrue(bluetooth.usbDevices.first().chipset.isNotBlank())
    }

    @Test
    fun parseUsbBluetoothUnknownAdapterStateIsNull() {
        val bluetooth = Parser.parseUsbBluetooth("", "", "", "", "")
        assertNull(bluetooth.adapterEnabled)
        assertEquals("Tidak diketahui", bluetooth.adapterState)
        assertTrue(bluetooth.usbDevices.isEmpty())
        assertFalse(bluetooth.otgDetected)
    }

    @Test
    fun hostValidationAcceptsLocalAndRejectsInvalid() {
        val ok = com.mikhaylacom.stbrepair.ui.validateHostPort("192.168.1.100", "5555")
        assertNull(ok.error)
        assertEquals("192.168.1.100", ok.host)
        assertEquals(5555, ok.port)

        val invalid = com.mikhaylacom.stbrepair.ui.validateHostPort("8.8.8.8", "5555")
        assertNotNull(invalid.error)
        assertNotNull(com.mikhaylacom.stbrepair.ui.validateHostPort("192.168.1.300", "5555").error)
        assertNotNull(com.mikhaylacom.stbrepair.ui.validateHostPort("192.168.1.10", "70000").error)
    }
}
