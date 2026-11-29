package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import id.anargya.veacontrol.core.console.ConsoleState
import id.anargya.veacontrol.core.console.VeaEvent
import id.anargya.veacontrol.core.console.VeaJsonConsole
import id.anargya.veacontrol.core.console.VeaStatus
import id.anargya.veacontrol.core.console.VeaTarget
import id.anargya.veacontrol.core.console.SocketProxyConsole
import dagger.hilt.android.lifecycle.HiltViewModel
import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.data.ConsoleTransport
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Owns one bot console session. Dispatches on the profile's transport:
 *  - [ConsoleTransport.VEA_JSON]: JSON RPC console (status, targets, send, broadcast, logs).
 *  - [ConsoleTransport.SSH_EXEC_SOCKET_PROXY]: raw byte bridge with a scrollable transcript.
 */
@HiltViewModel
class ConsoleViewModel @Inject constructor(
    private val session: SessionManager
) : ViewModel() {
    private var veaConsole: VeaJsonConsole? = null
    private var raw: SocketProxyConsole? = null
    private var lineAccumulator = LineAccumulator()
    private var lastKey: String? = null

    var state by mutableStateOf<ConsoleState>(ConsoleState.Idle)
        private set
    val lines = mutableStateListOf<String>()
    var autoScroll by mutableStateOf(true)
        private set

    // Structured console (VEA_JSON)
    var isJsonConsole by mutableStateOf(false)
        private set
    var status by mutableStateOf<VeaStatus?>(null)
        private set
    var targets = mutableStateListOf<VeaTarget>()
    var selectedJid by mutableStateOf<String?>(null)
    var lastPing by mutableStateOf<String?>(null)
        private set

    fun connect(profile: ServerProfile, password: String, proxyCommand: String) {
        if (state is ConsoleState.Connecting || state is ConsoleState.Connected) return
        lastKey = "${profile.id}:${profile.host}:${profile.port}:${password.hashCode()}"
        lines.clear()
        lineAccumulator = LineAccumulator()
        status = null
        targets.clear()
        state = ConsoleState.Connecting
        // Share the single persistent SSH connection managed by SessionManager.
        session.setActive(profile, password, autoConnect = true)
        viewModelScope.launch {
            val connection = runCatching { session.ensureConnected() }.getOrNull()
            if (connection == null) {
                state = ConsoleState.Failed("SSH connection failed.")
                return@launch
            }
            when (profile.console.transport) {
                ConsoleTransport.VEA_JSON -> connectJson(connection, profile)
                ConsoleTransport.SSH_EXEC_SOCKET_PROXY -> connectRaw(connection, proxyCommand, profile)
            }
        }
    }

    private fun connectJson(connection: id.anargya.veacontrol.core.ssh.SshConnection, profile: ServerProfile) {
        isJsonConsole = true
        val console = VeaJsonConsole(connection, profile.console.socketPath, ownsConnection = false)
        veaConsole = console
        viewModelScope.launch {
            launch {
                var loaded = false
                console.state.collect { current ->
                    state = current
                    if (current is ConsoleState.Connected && !loaded) {
                        loaded = true
                        loadStatusAndTargets()
                    }
                }
            }
            launch {
                console.eventStream().collect { event ->
                    when (event) {
                        is VeaEvent.Hello -> appendLine("[${event.bot}] connected, v${event.version}")
                        is VeaEvent.Log -> appendLine("[${event.tag}] ${event.message}")
                        is VeaEvent.Incoming -> appendLine("${event.from} › ${event.body}")
                        is VeaEvent.BroadcastProgress ->
                            appendLine("broadcast ${if (event.ok) "ok" else "fail"} ${event.jid} (${event.sent}✓ ${event.failed}✗)")
                        is VeaEvent.Reply -> Unit
                    }
                }
            }
            console.connect()
        }
    }

    private fun connectRaw(
        connection: id.anargya.veacontrol.core.ssh.SshConnection,
        proxyCommand: String,
        profile: ServerProfile
    ) {
        isJsonConsole = false
        val console = SocketProxyConsole(
            connection = connection,
            helperCommand = proxyCommand,
            socketPath = profile.console.socketPath,
            ownsConnection = false
        )
        raw = console
        viewModelScope.launch {
            launch {
                console.output.collect { bytes ->
                    lineAccumulator.append(bytes.toString(Charsets.UTF_8))
                    while (lineAccumulator.lines.isNotEmpty()) {
                        lines.add(lineAccumulator.lines.removeAt(0))
                    }
                }
            }
            launch { console.state.collect { state = it } }
            console.connect()
        }
    }

    fun refreshStatus() {
        val session = veaConsole ?: return
        viewModelScope.launch {
            session.status()
                .onSuccess {
                    status = it
                    lastPing = it.pingMs?.let { ms -> "${ms}ms" } ?: "timeout"
                }
                .onFailure { appendLine("status failed: ${it.message}") }
        }
    }

    private fun loadStatusAndTargets() {
        val session = veaConsole ?: return
        viewModelScope.launch {
            session.status().onSuccess { status = it }.onFailure { appendLine("status failed: ${it.message}") }
            session.targets()
                .onSuccess { list ->
                    targets.clear()
                    targets.addAll(list)
                    if (selectedJid == null) selectedJid = list.firstOrNull { it.registered }?.jid
                }
                .onFailure { appendLine("targets failed: ${it.message}") }
        }
    }

    fun selectTarget(jid: String) {
        selectedJid = jid
        val session = veaConsole ?: return
        viewModelScope.launch { session.watch(jid) }
    }

    fun sendMedia(base64: String, mediaType: String, caption: String) {
        val session = veaConsole ?: return
        val jid = selectedJid ?: run { appendLine("no chat selected"); return }
        viewModelScope.launch {
            session.sendMedia(jid, base64, null, mediaType, caption)
                .onSuccess { appendLine("you › [$mediaType] ${caption.ifBlank { "(media)" }}") }
                .onFailure { appendLine("media send failed: ${it.message}") }
        }
    }

    fun sendToSelected(text: String) {
        val session = veaConsole ?: return
        val jid = selectedJid ?: run { appendLine("no chat selected"); return }
        viewModelScope.launch {
            session.sendMessage(jid, text)
                .onSuccess { appendLine("you › $text") }
                .onFailure { appendLine("send failed: ${it.message}") }
        }
    }

    fun broadcast(text: String, jids: List<String> = emptyList()) {
        val session = veaConsole ?: return
        viewModelScope.launch {
            appendLine(if (jids.isEmpty()) "broadcasting…" else "broadcasting to ${jids.size} target…")
            session.broadcast(text, jids)
                .onSuccess { appendLine("broadcast done: ${it.optInt("sent")} sent, ${it.optInt("failed")} failed") }
                .onFailure { appendLine("broadcast failed: ${it.message}") }
        }
    }

    fun restartBot(onDone: (String) -> Unit) {
        val session = veaConsole ?: return
        viewModelScope.launch {
            session.restartBot()
                .onSuccess { onDone("Restart requested.") }
                .onFailure { onDone("Restart failed: ${it.message}") }
        }
    }

    fun stopBot(onDone: (String) -> Unit) {
        val session = veaConsole ?: return
        viewModelScope.launch {
            session.stopBot()
                .onSuccess { onDone("Stop requested.") }
                .onFailure { onDone("Stop failed: ${it.message}") }
        }
    }

    fun send(text: String) {
        if (isJsonConsole) {
            sendToSelected(text)
            return
        }
        val session = raw ?: return
        viewModelScope.launch { session.sendInput((text + "\n").toByteArray(Charsets.UTF_8)) }
    }

    private fun appendLine(line: String) {
        lines.add(line)
    }

    fun disconnect() {
        val partial = lineAccumulator.flush()
        if (partial != null) lines.add(partial)
        viewModelScope.launch {
            raw?.disconnect()
            veaConsole?.disconnect()
            raw = null
            veaConsole = null
        }
        lastKey = null
    }

    fun reportError(message: String) {
        lines.add(message)
    }

    fun clear() {
        lines.clear()
        lineAccumulator = LineAccumulator()
    }

    fun toggleAutoScroll() {
        autoScroll = !autoScroll
    }

    override fun onCleared() {
        viewModelScope.launch {
            raw?.disconnect()
            veaConsole?.disconnect()
        }
        super.onCleared()
    }
}

/** Splits arbitrary console bytes into display lines without interpreting ANSI codes. */
internal class LineAccumulator {
    private val current = StringBuilder()
    val lines = mutableListOf<String>()

    fun append(text: String) {
        for (ch in text) {
            when {
                ch == '\n' -> flush()
                ch == '\r' -> current.setLength(0)
                ch == '\u0000' || ch.isISOControl() && ch != '\t' -> Unit
                else -> current.append(ch)
            }
        }
        if (current.length > MAX_PARTIAL) flush()
    }

    fun flush(): String? {
        val line = current.toString()
        current.setLength(0)
        if (line.isEmpty() && lines.isEmpty()) return null
        lines.add(line)
        return line
    }

    private companion object {
        const val MAX_PARTIAL = 8192
    }
}
