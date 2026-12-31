package com.multidl.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.multidl.app.core.AppLanguage
import com.multidl.app.core.BrowserPreferences
import com.multidl.app.core.DownloadTask
import com.multidl.app.core.GlobalSettings
import com.multidl.app.core.SaveMode
import com.multidl.app.core.SiteId
import com.multidl.app.core.SiteSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.multiDlDataStore: DataStore<Preferences> by preferencesDataStore(name = "multidl_prefs")

class AppPreferencesRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val settingsKey = stringPreferencesKey("global_settings_json")
    private val tasksKey = stringPreferencesKey("download_tasks_json")
    private val browserKey = stringPreferencesKey("browser_prefs_json")

    val settingsFlow: Flow<GlobalSettings> = context.multiDlDataStore.data.map { prefs ->
        val raw = prefs[settingsKey] ?: return@map GlobalSettings()
        runCatching { json.decodeFromString<GlobalSettings>(raw) }.getOrDefault(GlobalSettings())
    }

    val tasksFlow: Flow<List<DownloadTask>> = context.multiDlDataStore.data.map { prefs ->
        val raw = prefs[tasksKey] ?: return@map emptyList()
        runCatching { json.decodeFromString<List<DownloadTask>>(raw) }.getOrDefault(emptyList())
    }

    val browserPrefsFlow: Flow<BrowserPreferences> = context.multiDlDataStore.data.map { prefs ->
        val raw = prefs[browserKey] ?: return@map BrowserPreferences()
        runCatching { json.decodeFromString<BrowserPreferences>(raw) }.getOrDefault(BrowserPreferences())
    }

    suspend fun updateSettings(transform: (GlobalSettings) -> GlobalSettings) {
        context.multiDlDataStore.edit { prefs ->
            val current = prefs[settingsKey]?.let {
                runCatching { json.decodeFromString<GlobalSettings>(it) }.getOrNull()
            } ?: GlobalSettings()
            prefs[settingsKey] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateBrowserPrefs(transform: (BrowserPreferences) -> BrowserPreferences) {
        context.multiDlDataStore.edit { prefs ->
            val current = prefs[browserKey]?.let {
                runCatching { json.decodeFromString<BrowserPreferences>(it) }.getOrNull()
            } ?: BrowserPreferences()
            prefs[browserKey] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateSiteSettings(siteId: SiteId, transform: (SiteSettings) -> SiteSettings) {
        updateSettings { global ->
            val existing = global.perSiteSettings[siteId] ?: SiteSettings(
                preferNoWatermark = (siteId == SiteId.TIKTOK),
                preferCompactSize = true,
                codecPreference = com.multidl.app.core.CodecPreference.COMPACT_VP9
            )
            val updatedMap = global.perSiteSettings.toMutableMap().apply {
                put(siteId, transform(existing))
            }
            global.copy(perSiteSettings = updatedMap)
        }
    }

    suspend fun setLanguage(language: AppLanguage) {
        updateSettings { it.copy(language = language) }
    }

    suspend fun setDefaultSaveFolder(uri: String?, label: String, setAutoMode: Boolean) {
        updateSettings {
            it.copy(
                defaultFolderUri = uri,
                defaultFolderLabel = label,
                lastUsedFolderUri = uri,
                lastUsedFolderLabel = label,
                defaultSaveMode = if (setAutoMode) SaveMode.AUTO_DEFAULT else it.defaultSaveMode
            )
        }
    }

    suspend fun rememberLastUsedFolder(uri: String?, label: String) {
        updateSettings {
            it.copy(
                lastUsedFolderUri = uri,
                lastUsedFolderLabel = label
            )
        }
    }

    suspend fun saveTasks(tasks: List<DownloadTask>) {
        context.multiDlDataStore.edit { prefs ->
            prefs[tasksKey] = json.encodeToString(tasks.take(200))
        }
    }
}
