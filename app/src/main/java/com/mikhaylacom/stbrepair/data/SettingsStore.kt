package com.mikhaylacom.stbrepair.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("stb_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        return AppSettings(
            themeMode = prefs.getString(KEY_THEME, "light") ?: "light",
            pollIntervalSec = prefs.getInt(KEY_POLL, 5),
            backupFolderUri = prefs.getString(KEY_BACKUP_URI, null),
            backupFolderLabel = prefs.getString(KEY_BACKUP_LABEL, "Belum dipilih") ?: "Belum dipilih",
            storageReminderMb = prefs.getInt(KEY_REMINDER, 1024),
            saveDevices = prefs.getBoolean(KEY_SAVE_DEVICES, false),
            confirmRisky = prefs.getBoolean(KEY_CONFIRM, true),
            lastHost = prefs.getString(KEY_LAST_HOST, "192.168.1.100") ?: "192.168.1.100",
            lastPort = prefs.getString(KEY_LAST_PORT, "5555") ?: "5555",
        )
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString(KEY_THEME, next.themeMode)
            .putInt(KEY_POLL, next.pollIntervalSec)
            .putString(KEY_BACKUP_URI, next.backupFolderUri)
            .putString(KEY_BACKUP_LABEL, next.backupFolderLabel)
            .putInt(KEY_REMINDER, next.storageReminderMb)
            .putBoolean(KEY_SAVE_DEVICES, next.saveDevices)
            .putBoolean(KEY_CONFIRM, next.confirmRisky)
            .putString(KEY_LAST_HOST, next.lastHost)
            .putString(KEY_LAST_PORT, next.lastPort)
            .apply()
    }

    fun setTheme(mode: String) = update { it.copy(themeMode = mode) }

    fun setPollInterval(sec: Int) = update { it.copy(pollIntervalSec = sec) }

    fun setBackupFolder(uri: String?, label: String) = update {
        it.copy(backupFolderUri = uri, backupFolderLabel = label)
    }

    fun setStorageReminder(mb: Int) = update { it.copy(storageReminderMb = mb) }

    fun setSaveDevices(enabled: Boolean) = update { it.copy(saveDevices = enabled) }

    fun setConfirmRisky(enabled: Boolean) = update { it.copy(confirmRisky = enabled) }

    fun rememberLastConnection(host: String, port: Int) = update {
        it.copy(lastHost = host, lastPort = port.toString())
    }

    private companion object {
        const val KEY_THEME = "theme_mode"
        const val KEY_POLL = "poll_interval_sec"
        const val KEY_BACKUP_URI = "backup_folder_uri"
        const val KEY_BACKUP_LABEL = "backup_folder_label"
        const val KEY_REMINDER = "storage_reminder_mb"
        const val KEY_SAVE_DEVICES = "save_devices"
        const val KEY_CONFIRM = "confirm_risky"
        const val KEY_LAST_HOST = "last_host"
        const val KEY_LAST_PORT = "last_port"
    }
}
