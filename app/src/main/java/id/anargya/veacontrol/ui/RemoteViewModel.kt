package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import id.anargya.veacontrol.core.console.ConsoleState
import id.anargya.veacontrol.core.console.VeaJsonConsole
import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.core.terminal.AnsiStream
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Remote ops for the active server, over the shared SessionManager connection:
 *  - eval JS: runs in the bot process via its control socket (`eval` RPC).
 *  - shell: runs a command over an SSH exec channel (the VPS shell).
 */
@HiltViewModel
class RemoteViewModel @Inject constructor(
    private val session: SessionManager
) : ViewModel() {

    val log = mutableStateListOf<String>()
    var busy by mutableStateOf(false)
        private set

    fun append(line: String) {
        log.add(line)
        if (log.size > 2000) log.removeAt(0)
    }

    fun clear() = log.clear()

    fun evalJs(profile: ServerProfile, password: String, code: String) {
        if (busy || code.isBlank()) return
        busy = true
        append("» eval: ${code.lineSequence().first()}")
        session.setActive(profile, password, autoConnect = true)
        viewModelScope.launch {
            val console = runCatching {
                VeaJsonConsole(session.ensureConnected(), profile.console.socketPath, ownsConnection = false)
            }.getOrNull()
            if (console == null) {
                append("! SSH connection failed")
                busy = false
                return@launch
            }
            try {
                console.connect()
                val ok = console.state.first {
                    it is ConsoleState.Connected || it is ConsoleState.Failed
                } is ConsoleState.Connected
                if (!ok) {
                    append("! bot control socket not connected")
                } else {
                    console.evalJs(code).fold(
                        onSuccess = { append(it.optString("result", it.toString())) },
                        onFailure = { append("! ${it.message}") }
                    )
                }
            } catch (e: Exception) {
                append("! ${e.message}")
            } finally {
                runCatching { console.disconnect() }
                busy = false
            }
        }
    }

    /** Removes ANSI escapes for one-shot command output, preserving line structure. */
    private fun stripAnsi(text: String): String {
        val stream = AnsiStream()
        stream.feed(text.toByteArray(Charsets.UTF_8))
        return stream.snapshot().joinToString("\n")
    }

    fun runCommand(profile: ServerProfile, password: String, command: String) {
        if (busy || command.isBlank()) return
        busy = true
        append("$ ${command}")
        session.setActive(profile, password, autoConnect = true)
        viewModelScope.launch {
            try {
                val channel = session.openExec(command)
                try {
                    val out = StringBuilder()
                    while (true) {
                        val chunk = channel.read() ?: break
                        out.append(chunk.toString(Charsets.UTF_8))
                        if (out.length > 512 * 1024) break
                    }
                    val err = channel.errors()
                    val clean = stripAnsi(out.toString()).trimEnd()
                    clean.takeIf { it.isNotBlank() }?.let { append(it) }
                    stripAnsi(err).trim().takeIf { it.isNotBlank() }?.let { append(it) }
                    channel.exitStatusOrNull()?.let { append("[exit $it]") }
                } finally {
                    channel.close()
                }
            } catch (e: Exception) {
                append("! ${e.message}")
            } finally {
                busy = false
            }
        }
    }
}
