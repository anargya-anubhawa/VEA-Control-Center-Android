package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.anargya.veacontrol.core.bot.BotInfo
import id.anargya.veacontrol.core.bot.BotStatsRepository
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Loads live bot stats from the bot's database (via its control socket). */
@HiltViewModel
class BotViewModel @Inject constructor(
    private val repository: BotStatsRepository
) : ViewModel() {
    var info by mutableStateOf<BotInfo?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    fun load(profile: ServerProfile) {
        loading = true
        viewModelScope.launch {
            info = repository.load(profile)
            loading = false
        }
    }
}
