package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.anargya.veacontrol.core.management.ActionOutcome
import id.anargya.veacontrol.core.management.ManagementAdapter
import id.anargya.veacontrol.core.management.ServerStatus
import id.anargya.veacontrol.core.ssh.createSshClient
import id.anargya.veacontrol.data.RemoteAction
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class ManagementViewModel : ViewModel() {
    private val sshFactory = createSshClient()
    private var adapter: ManagementAdapter? = null
    private var lastProfile: ServerProfile? = null
    private var lastPassword: String? = null
    private var refreshJob: Job? = null

    var status by mutableStateOf<ServerStatus?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var statusError by mutableStateOf<String?>(null)
        private set
    var runningActionId by mutableStateOf<String?>(null)
        private set
    var lastOutcome by mutableStateOf<Pair<RemoteAction, ActionOutcome>?>(null)
        private set

    fun start(profile: ServerProfile, password: String) {
        if (lastProfile?.id == profile.id && lastPassword == password && adapter != null) return
        stop()
        lastProfile = profile
        lastPassword = password
        adapter = ManagementAdapter(sshFactory.open(profile, password))
        refresh()
    }

    fun refresh() {
        val profile = lastProfile ?: return
        val current = adapter ?: return
        refreshJob?.cancel()
        loading = true
        statusError = null
        refreshJob = viewModelScope.launch {
            runCatching { current.status(profile) }
                .onSuccess { status = it }
                .onFailure { statusError = it.message ?: "Could not read status." }
            loading = false
        }
    }

    fun run(action: RemoteAction) {
        val profile = lastProfile ?: return
        val current = adapter ?: return
        runningActionId = action.id
        viewModelScope.launch {
            val outcome = current.run(action)
            lastOutcome = action to outcome
            runningActionId = null
            refreshJob?.cancel()
            runCatching { current.status(profile) }.onSuccess { status = it }
        }
    }

    fun dismissOutcome() {
        lastOutcome = null
    }

    fun stop() {
        refreshJob?.cancel()
        refreshJob = null
        adapter = null
        status = null
        loading = false
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
