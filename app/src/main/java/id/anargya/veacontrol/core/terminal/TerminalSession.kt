package id.anargya.veacontrol.core.terminal

import id.anargya.veacontrol.core.ssh.ShellChannel
import id.anargya.veacontrol.core.ssh.SshConnection
import id.anargya.veacontrol.core.console.ConsoleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Live interactive shell over SSH with a PTY, like typing `ssh user@host` in a terminal.
 *
 * Output bytes are pushed to [output] untouched; the UI renders them through
 * [AnsiStream] which drops escape sequences and honours carriage returns. A real
 * cursor-addressing terminal emulator is intentionally not implemented.
 * ponytail: upgrade to a VT100 emulator only if full-screen TUIs must be pixel-exact.
 */
class TerminalSession(
    private val connection: SshConnection,
    private val cols: Int = 100,
    private val rows: Int = 40
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<ConsoleState>(ConsoleState.Idle)
    val state: Flow<ConsoleState> = _state.asStateFlow()
    private val _output = MutableSharedFlow<ByteArray>(extraBufferCapacity = 256)
    val output: Flow<ByteArray> = _output.asSharedFlow()

    private var channel: ShellChannel? = null

    fun launch() {
        if (_state.value is ConsoleState.Connecting || _state.value is ConsoleState.Connected) return
        _state.value = ConsoleState.Connecting
        scope.launch {
            try {
                connection.connect()
                val shell = connection.openShell(cols = cols, rows = rows)
                channel = shell
                _state.value = ConsoleState.Connected
                while (isActive) {
                    val chunk = shell.read() ?: break
                    _output.emit(chunk)
                }
                if (_state.value is ConsoleState.Connected) {
                    _state.value = ConsoleState.Failed("Remote shell closed.")
                }
            } catch (error: Exception) {
                _state.value = ConsoleState.Failed(error.message ?: "Shell connection failed.")
            } finally {
                closeChannel()
            }
        }
    }

    suspend fun send(bytes: ByteArray) {
        if (bytes.isEmpty() || _state.value !is ConsoleState.Connected) return
        channel?.write(bytes)
    }

    suspend fun resize(newCols: Int, newRows: Int) {
        channel?.resize(newCols, newRows)
    }

    suspend fun disconnect() {
        closeChannel()
        _state.value = ConsoleState.Idle
        scope.cancel()
        withContext(Dispatchers.IO) { runCatching { connection.disconnect() } }
    }

    private suspend fun closeChannel() {
        channel?.close()
        channel = null
    }

    private val isActive: Boolean
        get() = scope.coroutineContext[Job]?.isActive == true
}
