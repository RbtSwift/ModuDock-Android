package com.modudock.app.data

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.modudockDataStore: DataStore<Preferences> by preferencesDataStore(name = "modudock")

/**
 * Persistência local do app: identidade do celular, computadores pareados
 * (com a chave compartilhada), histórico e preferências. Tudo em DataStore,
 * nada sai do aparelho.
 */
class Store(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme")
        val MODULES = stringPreferencesKey("modules")
        val PAIRED = stringPreferencesKey("paired_devices")
        val HISTORY = stringPreferencesKey("history")
        val DEVICE_ID = stringPreferencesKey("device_id")
        val DEVICE_NAME = stringPreferencesKey("device_name")
        val ACTIVE = stringPreferencesKey("active_device")
        val CLIPBOARD_SYNC = booleanPreferencesKey("clipboard_sync")
        val BATTERY_REPORT = booleanPreferencesKey("battery_report")
        val AUTO_ACCEPT = booleanPreferencesKey("auto_accept_files")
    }

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val preferences: Flow<Preferences> = context.modudockDataStore.data
        .catch { emit(emptyPreferences()) }

    val settings: Flow<Settings> = preferences.map { prefs ->
        Settings(
            theme = prefs[Keys.THEME] ?: "system",
            modules = decodeModules(prefs[Keys.MODULES]),
            deviceId = prefs[Keys.DEVICE_ID].orEmpty(),
            deviceName = prefs[Keys.DEVICE_NAME] ?: defaultName(),
            activeDeviceId = prefs[Keys.ACTIVE],
            clipboardSync = prefs[Keys.CLIPBOARD_SYNC] ?: false,
            batteryReporting = prefs[Keys.BATTERY_REPORT] ?: true,
            autoAcceptFiles = prefs[Keys.AUTO_ACCEPT] ?: true,
        )
    }

    val paired: Flow<List<PairedDevice>> = preferences.map { prefs ->
        decodeList(prefs[Keys.PAIRED])
    }

    val history: Flow<List<HistoryEntry>> = preferences.map { prefs ->
        decodeList(prefs[Keys.HISTORY])
    }

    /** Cria (uma vez) o id estável do aparelho e o nome que aparece no PC. */
    suspend fun ensureIdentity(): Identity {
        val prefs = preferences.first()
        val id = prefs[Keys.DEVICE_ID]?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString()
        val name = prefs[Keys.DEVICE_NAME]?.takeIf { it.isNotBlank() } ?: defaultName()

        if (prefs[Keys.DEVICE_ID] != id || prefs[Keys.DEVICE_NAME] != name) {
            context.modudockDataStore.edit { editable ->
                editable[Keys.DEVICE_ID] = id
                editable[Keys.DEVICE_NAME] = name
            }
        }

        return Identity(id, name)
    }

    suspend fun setTheme(theme: String) {
        context.modudockDataStore.edit { it[Keys.THEME] = theme }
    }

    suspend fun setModule(key: String, enabled: Boolean) {
        val current = decodeModules(preferences.first()[Keys.MODULES]).toMutableMap()
        current[key] = enabled
        context.modudockDataStore.edit { it[Keys.MODULES] = json.encodeToString(current) }
    }

    suspend fun resetModules() {
        context.modudockDataStore.edit { it[Keys.MODULES] = json.encodeToString(ModuleId.defaults()) }
    }

    suspend fun setActiveDevice(id: String?) {
        context.modudockDataStore.edit { prefs ->
            if (id == null) prefs.remove(Keys.ACTIVE) else prefs[Keys.ACTIVE] = id
        }
    }

    suspend fun setClipboardSync(enabled: Boolean) {
        context.modudockDataStore.edit { it[Keys.CLIPBOARD_SYNC] = enabled }
    }

    suspend fun setBatteryReporting(enabled: Boolean) {
        context.modudockDataStore.edit { it[Keys.BATTERY_REPORT] = enabled }
    }

    suspend fun setAutoAcceptFiles(enabled: Boolean) {
        context.modudockDataStore.edit { it[Keys.AUTO_ACCEPT] = enabled }
    }

    suspend fun setDeviceName(name: String) {
        val clean = name.trim().take(48)
        if (clean.isEmpty()) return
        context.modudockDataStore.edit { it[Keys.DEVICE_NAME] = clean }
    }

    /** Um pareamento por id: parear de novo atualiza a chave e o endereço. */
    suspend fun addPaired(device: PairedDevice) {
        context.modudockDataStore.edit { prefs ->
            val list = decodeList<PairedDevice>(prefs[Keys.PAIRED]).filterNot { it.id == device.id }
            prefs[Keys.PAIRED] = json.encodeToString(list + device)
            prefs[Keys.ACTIVE] = device.id
        }
    }

    suspend fun updatePaired(device: PairedDevice) {
        context.modudockDataStore.edit { prefs ->
            val list = decodeList<PairedDevice>(prefs[Keys.PAIRED])
            if (list.none { it.id == device.id }) return@edit
            prefs[Keys.PAIRED] = json.encodeToString(list.map { if (it.id == device.id) device else it })
        }
    }

    suspend fun removePaired(id: String) {
        context.modudockDataStore.edit { prefs ->
            val list = decodeList<PairedDevice>(prefs[Keys.PAIRED]).filterNot { it.id == id }
            prefs[Keys.PAIRED] = json.encodeToString(list)
            if (prefs[Keys.ACTIVE] == id) prefs.remove(Keys.ACTIVE)
        }
    }

    suspend fun addHistory(entry: HistoryEntry) {
        context.modudockDataStore.edit { prefs ->
            val list = decodeList<HistoryEntry>(prefs[Keys.HISTORY])
            prefs[Keys.HISTORY] = json.encodeToString((listOf(entry) + list).take(HISTORY_LIMIT))
        }
    }

    suspend fun clearHistory() {
        context.modudockDataStore.edit { it[Keys.HISTORY] = "[]" }
    }

    suspend fun readHistory(): List<HistoryEntry> = decodeList(preferences.first()[Keys.HISTORY])

    private fun decodeModules(raw: String?): Map<String, Boolean> {
        if (raw.isNullOrBlank()) return ModuleId.defaults()
        return try {
            val stored = json.decodeFromString<Map<String, Boolean>>(raw)
            ModuleId.defaults() + stored
        } catch (_: Exception) {
            ModuleId.defaults()
        }
    }

    private inline fun <reified T> decodeList(raw: String?): List<T> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            json.decodeFromString<List<T>>(raw)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun defaultName(): String {
        val model = Build.MODEL?.trim().orEmpty()
        return if (model.isEmpty() || model.equals("unknown", true)) "Celular" else model.take(48)
    }

    private companion object {
        const val HISTORY_LIMIT = 200
    }
}
