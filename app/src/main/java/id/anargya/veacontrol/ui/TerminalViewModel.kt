package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.anargya.veacontrol.core.ssh.createSshClient
import id.anargya.veacontrol.core.terminal.AnsiStream
import id.anargya.veacontrol.core.terminal.TerminalSession
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.launch

/**
 * Owns one live PTY shell. [start] is idempotent for the same profile+password, so the UI
 * can auto-connect on screen open without opening duplicate sessions.
 */
class TerminalViewModel : ViewModel() {
    private val sshFactory = createSshClient()
    private var session: TerminalSession? = null
    private var stream = AnsiStream()
    private var lastKey: String? = null

    val lines = mutableStateListOf<String>()
    var connected by mutableStateOf(false)
        private set
    var status by mutableStateOf("Idle")
        private set
    var autoScroll by mutableStateOf(true)

    fun start(profile: ServerProfile, password: String) {
        val key = "${profile.id}:${profile.host}:${profile.port}:${password.hashCode()}"
        if (key == lastKey && session != null) return
        stop()
        lastKey = key
        stream = AnsiStream()
        lines.clear()
        val s = TerminalSession(sshFactory.open(profile, password))
        session = s
        viewModelScope.launch {
            launch {
                s.output.collect { bytes ->
                    stream.feed(bytes)
                    while (stream.newLines.isNotEmpty()) {
                        lines.add(stream.newLines.removeFirst())
                    }
                    if (lines.size > 4000) {
                        val drop = lines.size - 4000
                        repeat(drop) { if (lines.isNotEmpty()) lines.removeAt(0) }
                    }
                }
            }
            launch {
                s.state.collect { st ->
                    connected = st is id.anargya.veacontrol.core.console.ConsoleState.Connected
                    status = when (st) {
                        is id.anargya.veacontrol.core.console.ConsoleState.Idle -> "Idle"
                        is id.anargya.veacontrol.core.console.ConsoleState.Connecting -> "Connecting"
                        is id.anargya.veacontrol.core.console.ConsoleState.Connected -> "Connected"
                        is id.anargya.veacontrol.core.console.ConsoleState.Failed -> "Failed: ${st.reason}"
                    }
                }
            }
            s.launch()
        }
    }

    fun send(text: String) {
        val s = session ?: return
        viewModelScope.launch { s.send(text.toByteArray(Charsets.UTF_8)) }
    }

    fun sendRaw(bytes: ByteArray) {
        val s = session ?: return
        viewModelScope.launch { s.send(bytes) }
    }

    fun clear() {
        lines.clear()
        stream = AnsiStream()
    }

    fun reconnect() {
        val s = session ?: return
        stop()
        s.launch()
    }

    fun stop() {
        val s = session ?: return
        viewModelScope.launch { runCatching { s.disconnect() } }
        session = null
        lastKey = null
        connected = false
        status = "Idle"
    }

    override fun onCleared() {
        session?.let { s -> viewModelScope.launch { runCatching { s.disconnect() } } }
        super.onCleared()
    }
}
