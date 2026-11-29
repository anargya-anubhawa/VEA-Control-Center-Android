package id.anargya.veacontrol.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** User-facing preferences (PRD2 §4.7). Stored in DataStore, never secrets. */
data class AppSettings(
    val darkTheme: Boolean = true,
    val terminalFontSize: Float = 12f,
    val monoFontEnabled: Boolean = true,
    val autoScroll: Boolean = true,
    val logPollingSeconds: Int = 3,
    val connectTimeoutSeconds: Int = 10,
    val keepScreenAwake: Boolean = false,
    val defaultServerId: String? = null
)

private val Context.settingsStore by preferencesDataStore("app_settings")

class SettingsRepository(private val context: Context) {
    private object Keys {
        val dark = booleanPreferencesKey("dark_theme")
        val font = floatPreferencesKey("terminal_font_size")
        val mono = booleanPreferencesKey("mono_font")
        val autoScroll = booleanPreferencesKey("auto_scroll")
        val interval = intPreferencesKey("log_interval")
        val timeout = intPreferencesKey("connect_timeout")
        val awake = booleanPreferencesKey("keep_awake")
        val defaultServer = stringPreferencesKey("default_server")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data.map { prefs ->
        val defaults = AppSettings()
        AppSettings(
            darkTheme = prefs[Keys.dark] ?: defaults.darkTheme,
            terminalFontSize = prefs[Keys.font] ?: defaults.terminalFontSize,
            monoFontEnabled = prefs[Keys.mono] ?: defaults.monoFontEnabled,
            autoScroll = prefs[Keys.autoScroll] ?: defaults.autoScroll,
            logPollingSeconds = prefs[Keys.interval] ?: defaults.logPollingSeconds,
            connectTimeoutSeconds = prefs[Keys.timeout] ?: defaults.connectTimeoutSeconds,
            keepScreenAwake = prefs[Keys.awake] ?: defaults.keepScreenAwake,
            defaultServerId = prefs[Keys.defaultServer]?.ifBlank { null }
        )
    }

    suspend fun setDarkTheme(value: Boolean) = edit { it[Keys.dark] = value }
    suspend fun setTerminalFontSize(value: Float) = edit { it[Keys.font] = value.coerceIn(9f, 20f) }
    suspend fun setMonoFont(value: Boolean) = edit { it[Keys.mono] = value }
    suspend fun setAutoScroll(value: Boolean) = edit { it[Keys.autoScroll] = value }
    suspend fun setLogPollingSeconds(value: Int) = edit { it[Keys.interval] = value.coerceIn(2, 60) }
    suspend fun setConnectTimeoutSeconds(value: Int) = edit { it[Keys.timeout] = value.coerceIn(5, 60) }
    suspend fun setKeepScreenAwake(value: Boolean) = edit { it[Keys.awake] = value }
    suspend fun setDefaultServer(id: String?) = edit {
        if (id == null) it.remove(Keys.defaultServer) else it[Keys.defaultServer] = id
    }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.settingsStore.edit(block)
    }
}
