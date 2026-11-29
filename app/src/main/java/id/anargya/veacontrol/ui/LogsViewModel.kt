package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.anargya.veacontrol.core.ssh.SshConnection
import id.anargya.veacontrol.core.ssh.SshState
import id.anargya.veacontrol.core.ssh.collect
import id.anargya.veacontrol.core.ssh.createSshClient
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Log source; each builds a fixed, allowlisted remote command. */
enum class LogSource(val label: String) {
    TMUX("tmux pane"),
    FILE("log file"),
    JOURNAL("systemd journal"),
    CUSTOM("custom command")
}

data class LogLine(val level: String, val text: String)

/**
 * Polls a configurable log source over SSH. Polling is cancellable and stops when the
 * screen leaves composition. Every source command is validated before use.
 */
class LogsViewModel : ViewModel() {
    private val sshFactory = createSshClient()
    private var connection: SshConnection? = null
    private var pollJob: Job? = null

    val lines = mutableStateListOf<LogLine>()
    var source by mutableStateOf(LogSource.TMUX)
        private set
    var paused by mutableStateOf(false)
        private set
    var autoScroll by mutableStateOf(true)
        private set
    var query by mutableStateOf("")
        private set
    var levelFilter by mutableStateOf<String?>(null)
        private set
    var status by mutableStateOf<String?>(null)
        private set
    var customCommand by mutableStateOf("")
        private set
    var logFilePath by mutableStateOf("")
        private set
    var pollSeconds by mutableStateOf(3)

    private var profile: ServerProfile? = null
    private var password: String? = null

    fun start(profile: ServerProfile, password: String, pollSeconds: Int = 3, autoScrollDefault: Boolean = true) {
        stop()
        this.profile = profile
        this.password = password
        this.pollSeconds = pollSeconds.coerceIn(2, 60)
        autoScroll = autoScrollDefault
        logFilePath = "/home/${profile.username}/bot.log"
        connection = sshFactory.open(profile, password)
        lines.clear()
        beginPolling()
    }

    private fun beginPolling() {
        val current = connection ?: return
        val profile = profile ?: return
        paused = false
        pollJob = viewModelScope.launch {
            while (isActive && !paused) {
                runCatching { fetchOnce(current, profile) }
                    .onSuccess { status = null }
                    .onFailure { status = it.message ?: "Could not read logs." }
                delay(pollSeconds * 1000L)
            }
        }
    }

    private suspend fun fetchOnce(current: SshConnection, profile: ServerProfile) {
        if (current.state.value !is SshState.Connected) current.connect()
        val command = buildCommand(profile) ?: run { status = commandError(); return }
        val channel = current.openExec(command)
        try {
            val result = channel.collect(limitBytes = 512 * 1024)
            val stdout = result.first
            val stderr = result.second
            val text = stdout.ifBlank { stderr }
            if (text.isBlank()) return
            val parsed = text.lineSequence().filter { it.isNotBlank() }.map(::classify).toList()
            if (parsed.isEmpty()) return
            lines.clear()
            lines.addAll(parsed)
        } finally {
            channel.close()
        }
    }

    private fun buildCommand(profile: ServerProfile): String? = when (source) {
        LogSource.TMUX -> {
            val session = profile.logs.sessionName
            if (!id.anargya.veacontrol.core.tmux.TmuxCommand.isValidSessionName(session)) null
            else id.anargya.veacontrol.core.tmux.TmuxCommand.capturePane(session, profile.logs.captureLines)
        }
        LogSource.FILE -> {
            val path = logFilePath.trim()
            "tail -n ${profile.logs.captureLines} ${quoteIfSafe(path)} 2>&1".takeIf {
                path.startsWith("/") && !path.contains('\n')
            }
        }
        LogSource.JOURNAL -> {
            val unit = profile.logs.sessionName.trim()
            if (unit.isEmpty()) null
            else "journalctl -u ${quoteIfSafe(unit)} -n ${profile.logs.captureLines} --no-pager 2>&1"
        }
        LogSource.CUSTOM -> {
            val custom = customCommand.trim()
            if (id.anargya.veacontrol.core.management.CommandValidator.validate(custom) != null) null
            else custom
        }
    }

    private fun commandError(): String = when (source) {
        LogSource.TMUX -> "Set a valid tmux session on the profile."
        LogSource.FILE -> "Use an absolute log file path."
        LogSource.JOURNAL -> "Enter a systemd unit name (tmux field) or choose another source."
        LogSource.CUSTOM -> "Custom command is empty or blocked."
    }

    fun updateSource(value: LogSource) = refresh { source = value }
    fun updateQuery(value: String) { query = value }
    fun updateLevelFilter(value: String?) { levelFilter = value }
    fun updateCustomCommand(value: String) = refresh { customCommand = value }
    fun updateLogFilePath(value: String) = refresh { logFilePath = value }

    fun togglePause() {
        if (paused) {
            beginPolling()
        } else {
            paused = true
            pollJob?.cancel()
            pollJob = null
        }
    }

    fun toggleAutoScroll() { autoScroll = !autoScroll }
    fun clear() = lines.clear()

    fun refreshNow() {
        val current = connection ?: return
        val profile = profile ?: return
        viewModelScope.launch {
            runCatching { fetchOnce(current, profile) }.onFailure { status = it.message }
        }
    }

    private fun refresh(block: () -> Unit) {
        block()
        if (!paused) refreshNow()
    }

    fun stop() {
        pollJob?.cancel()
        pollJob = null
        profile = null
        password = null
        connection = null
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }

    private fun quoteIfSafe(value: String): String =
        id.anargya.veacontrol.core.tmux.TmuxCommand.quote(value)
}

/** Heuristic level classification for colouring (kept in one place, unit-tested). */
internal fun classify(line: String): LogLine {
    val upper = line.uppercase()
    val level = when {
        Regex("\\b(ERROR|ERR|FATAL|EXCEPTION|TRACEBACK)\\b").containsMatchIn(upper) -> "ERROR"
        Regex("\\b(WARN|WARNING)\\b").containsMatchIn(upper) -> "WARN"
        Regex("\\b(SUCCESS|OK|CONNECTED|READY)\\b").containsMatchIn(upper) -> "SUCCESS"
        Regex("\\b(DEBUG|TRACE)\\b").containsMatchIn(upper) -> "DEBUG"
        else -> "INFO"
    }
    return LogLine(level, line)
}
