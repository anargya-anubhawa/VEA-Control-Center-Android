package id.anargya.veacontrol.core.console

import id.anargya.veacontrol.core.ssh.ExecChannel
import id.anargya.veacontrol.core.ssh.SshConnection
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
 * Opens one SSH exec channel running the configured socket proxy and bridges byte
 * streams. The console is only reported [ConsoleState.Connected] after the helper
 * emits its readiness marker, i.e. after the remote Unix socket accepted the session.
 */
class SocketProxyConsole(
    private val connection: SshConnection,
    private val helperCommand: String,
    private val socketPath: String,
    private val readyMarker: ByteArray = READY_MARKER,
    /** When false, the connection is shared (SessionManager) and must not be torn down. */
    private val ownsConnection: Boolean = true
) : InteractiveConsole {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<ConsoleState>(ConsoleState.Idle)
    override val state: Flow<ConsoleState> = _state.asStateFlow()
    private val _output = MutableSharedFlow<ByteArray>(extraBufferCapacity = 64)
    override val output: Flow<ByteArray> = _output.asSharedFlow()

    private var channel: ExecChannel? = null

    /**
     * Helper path comes from the profile and is executed as an argv; the socket path is
     * shell-quoted so a hostile value cannot inject commands.
     */
    val launchCommand: String
        get() = "$helperCommand ${shellQuote(socketPath)}"

    override suspend fun connect() {
        if (_state.value is ConsoleState.Connected || _state.value is ConsoleState.Connecting) return
        _state.value = ConsoleState.Connecting
        scope.launch {
            try {
                connection.connect()
                val exec = connection.openExec(launchCommand)
                channel = exec
                val found = ReadyScanner.readUntilReady(exec, readyMarker) { bytes -> _output.emit(bytes) }
                if (!found) {
                    _state.value = ConsoleState.Failed(
                        exec.errors().ifBlank { "Socket proxy did not confirm the socket." }
                    )
                    closeChannel()
                    return@launch
                }
                _state.value = ConsoleState.Connected
                stream(exec)
            } catch (error: Exception) {
                _state.value = ConsoleState.Failed(error.message ?: "Console connection failed.")
                closeChannel()
            }
        }
    }

    private suspend fun stream(exec: ExecChannel) {
        while (isActive) {
            val chunk = exec.read() ?: break
            _output.emit(chunk)
        }
        if (_state.value is ConsoleState.Connected) {
            _state.value = ConsoleState.Failed(exec.errors().ifBlank { "Remote console closed." })
        }
        closeChannel()
    }

    private val isActive: Boolean
        get() = scope.coroutineContext[Job]?.isActive == true

    override suspend fun sendInput(bytes: ByteArray) {
        if (bytes.isEmpty() || _state.value !is ConsoleState.Connected) return
        channel?.write(bytes)
    }

    override suspend fun disconnect() {
        closeChannel()
        _state.value = ConsoleState.Idle
        scope.cancel()
        if (ownsConnection) withContext(Dispatchers.IO) { runCatching { connection.disconnect() } }
    }

    private suspend fun closeChannel() {
        channel?.close()
        channel = null
    }

    companion object {
        /** Private OSC-like marker the helper writes to stdout once the socket connects. */
        val READY_MARKER: ByteArray = "\u001b]9;VEA_READY\u0007".toByteArray(Charsets.ISO_8859_1)
    }
}

/**
 * Detects the readiness marker in a byte stream that may split it across reads.
 * Bytes that are definitely console output are emitted immediately; only an
 * incomplete marker prefix (at most `marker.size - 1` bytes) is held back.
 * Payload bytes are never reordered or rewritten.
 */
internal object ReadyScanner {
    suspend fun readUntilReady(
        exec: ExecChannel,
        marker: ByteArray,
        emit: suspend (ByteArray) -> Unit
    ): Boolean = streamUntilReady({ exec.read() }, marker, emit)

    /**
     * Transport-agnostic core, unit-testable without SSH.
     *
     * Maintains a buffer, emits everything that cannot belong to a split marker, and
     * holds back only the longest suffix that is a prefix of the marker (at most
     * `marker.size - 1` bytes). Emitted bytes are in original order and never repeated.
     */
    suspend fun streamUntilReady(
        read: suspend () -> ByteArray?,
        marker: ByteArray,
        emit: suspend (ByteArray) -> Unit
    ): Boolean {
        require(marker.isNotEmpty())
        var held = ByteArray(0)
        while (true) {
            val chunk = read() ?: run {
                if (held.isNotEmpty()) emit(held)
                return false
            }
            val data = held + chunk
            val index = indexOf(data, marker)
            if (index >= 0) {
                val before = data.copyOfRange(0, index)
                val after = data.copyOfRange(index + marker.size, data.size)
                val rest = before + after
                if (rest.isNotEmpty()) emit(rest)
                return true
            }
            var hold = 0
            val max = minOf(marker.size - 1, data.size)
            for (k in max downTo 1) {
                if (suffixMatchesPrefix(data, marker, k)) {
                    hold = k
                    break
                }
            }
            val emitCount = data.size - hold
            if (emitCount > 0) emit(data.copyOfRange(0, emitCount))
            held = data.copyOfRange(emitCount, data.size)
        }
    }

    private fun indexOf(data: ByteArray, marker: ByteArray): Int {
        outer@ for (start in 0..data.size - marker.size) {
            for (k in marker.indices) if (data[start + k] != marker[k]) continue@outer
            return start
        }
        return -1
    }

    private fun suffixMatchesPrefix(data: ByteArray, marker: ByteArray, k: Int): Boolean {
        val start = data.size - k
        for (i in 0 until k) if (data[start + i] != marker[i]) return false
        return true
    }
}

internal fun shellQuote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
