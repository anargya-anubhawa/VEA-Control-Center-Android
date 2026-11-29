package id.anargya.veacontrol.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.anargya.veacontrol.data.AppSettings
import id.anargya.veacontrol.data.SettingsRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Exposes DataStore-backed settings to the whole UI. */
class AppSettingsViewModel(private val repository: SettingsRepository) : ViewModel() {
    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppSettings())

    fun setDarkTheme(value: Boolean) = viewModelScope.launch { repository.setDarkTheme(value) }
    fun setTerminalFontSize(value: Float) = viewModelScope.launch { repository.setTerminalFontSize(value) }
    fun setMonoFont(value: Boolean) = viewModelScope.launch { repository.setMonoFont(value) }
    fun setAutoScroll(value: Boolean) = viewModelScope.launch { repository.setAutoScroll(value) }
    fun setLogPollingSeconds(value: Int) = viewModelScope.launch { repository.setLogPollingSeconds(value) }
    fun setConnectTimeoutSeconds(value: Int) = viewModelScope.launch { repository.setConnectTimeoutSeconds(value) }
    fun setKeepScreenAwake(value: Boolean) = viewModelScope.launch { repository.setKeepScreenAwake(value) }
    fun setDefaultServer(id: String?) = viewModelScope.launch { repository.setDefaultServer(id) }
}
