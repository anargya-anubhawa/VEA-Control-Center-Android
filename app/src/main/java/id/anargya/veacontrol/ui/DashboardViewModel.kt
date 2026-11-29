package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.anargya.veacontrol.data.ActionHistoryRepository
import id.anargya.veacontrol.core.bot.BotController
import id.anargya.veacontrol.core.console.VeaJsonConsole
import id.anargya.veacontrol.core.ssh.SshState
import id.anargya.veacontrol.core.ssh.createSshClient
import id.anargya.veacontrol.core.system.SystemMetrics
import id.anargya.veacontrol.core.system.SystemProbeRepository
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Live server dashboard: real metrics over SSH, refreshed on demand. No simulated values. */
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val history: ActionHistoryRepository,
    private val botController: BotController,
    private val session: id.anargya.veacontrol.core.session.SessionManager
) : ViewModel() {
    private var job: Job? = null

    var sshState by mutableStateOf<SshState>(SshState.Disconnected)
        private set
    var metrics by mutableStateOf<SystemMetrics?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var lastUpdatedMs by mutableStateOf<Long?>(null)
        private set

    fun load(profile: ServerProfile, password: String) {
        job?.cancel()
        loading = true
        error = null
        session.setActive(profile, password, autoConnect = true)
        job = viewModelScope.launch {
            sshState = SshState.Connecting
            // Reuse the single persistent session so dashboard status matches the app-wide
            // ConnectionBar (no more "bot on but dashboard says offline" mismatch).
            val probe = runCatching {
                SystemProbeRepository(session.ensureConnected())
            }.getOrNull()
            if (probe == null) {
                sshState = SshState.Failed("SSH tidak terhubung")
                error = "SSH tidak terhubung"
                loading = false
                return@launch
            }
            probe.probe()
                .onSuccess {
                    metrics = it
                    sshState = SshState.Connected
                    lastUpdatedMs = System.currentTimeMillis()
                    runCatching { botRunning = botController.isRunning(profile) }
                }
                .onFailure {
                    error = it.message ?: "Could not read server metrics."
                    sshState = SshState.Failed(error ?: "")
                }
            loading = false
        }
    }

    var actionBusy by mutableStateOf(false)
        private set
    var actionMessage by mutableStateOf<String?>(null)
        private set

    /** Whether the bot's tmux session currently exists; drives Start vs Stop on the dashboard. */
    var botRunning by mutableStateOf<Boolean?>(null)
        private set

    /** Detects bot running state (and refreshes metrics) for the active profile. */
    fun refreshBotState(profile: ServerProfile) {
        viewModelScope.launch {
            botRunning = runCatching { botController.isRunning(profile) }.getOrNull()
        }
    }

    /** Starts the bot in tmux with the profile's configured start command. */
    fun startBot(profile: ServerProfile) {
        if (actionBusy) return
        actionBusy = true
        actionMessage = null
        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            val result = botController.start(profile)
            actionMessage = result.message
            botRunning = result.success || botController.isRunning(profile)
            runCatching {
                history.record(profile, "Start bot", result.success, System.currentTimeMillis() - startMs)
            }
            actionBusy = false
        }
    }

    /** Restart or stop the bot through its control socket (quick action from the dashboard). */
    fun botAction(profile: ServerProfile, password: String, restart: Boolean) {
        if (actionBusy) return
        actionBusy = true
        actionMessage = null
        viewModelScope.launch {
            val startMs = System.currentTimeMillis()
            this@DashboardViewModel.session.setActive(profile, password, autoConnect = true)
            val conn = runCatching { this@DashboardViewModel.session.ensureConnected() }.getOrNull()
            if (conn == null) {
                actionMessage = "SSH tidak terhubung."
                actionBusy = false
                return@launch
            }
            val session = VeaJsonConsole(conn, profile.console.socketPath, ownsConnection = false)
            var ok = false
            try {
                val connected = runCatching {
                    session.connect()
                    session.state.first {
                        it is id.anargya.veacontrol.core.console.ConsoleState.Connected ||
                            it is id.anargya.veacontrol.core.console.ConsoleState.Failed
                    } is id.anargya.veacontrol.core.console.ConsoleState.Connected
                }.getOrDefault(false)
                actionMessage = if (!connected) {
                    "Bot control tidak tersambung."
                } else {
                    val result = if (restart) session.restartBot() else session.stopBot()
                    ok = result.isSuccess
                    result.fold(
                        onSuccess = { if (restart) "Restart diminta." else "Stop diminta." },
                        onFailure = { "Gagal: ${it.message}" }
                    )
                }
            } finally {
                runCatching { session.disconnect() }
                actionBusy = false
                runCatching {
                    history.record(
                        profile = profile,
                        action = if (restart) "Restart bot" else "Stop bot",
                        success = ok,
                        durationMs = System.currentTimeMillis() - startMs
                    )
                }
                runCatching { botRunning = botController.isRunning(profile) }
            }
        }
    }

    fun clearActionMessage() { actionMessage = null }

    fun stop() {
        job?.cancel()
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }
}
