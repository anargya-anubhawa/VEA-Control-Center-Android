package id.anargya.veacontrol.core.session

import id.anargya.veacontrol.core.common.AppError
import id.anargya.veacontrol.core.common.ErrorMapper
import id.anargya.veacontrol.core.ssh.ExecChannel
import id.anargya.veacontrol.core.ssh.HostKeyMismatchException
import id.anargya.veacontrol.core.ssh.HostKeyNotPinnedException
import id.anargya.veacontrol.core.ssh.ShellChannel
import id.anargya.veacontrol.core.ssh.SshClient
import id.anargya.veacontrol.core.ssh.SshConnection
import id.anargya.veacontrol.core.ssh.SshState
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Single source of truth for the active server's SSH connection status. */
sealed interface ConnectionState {
    data object Idle : ConnectionState
    data object Connecting : ConnectionState
    data class Connected(val latencyMs: Long?) : ConnectionState
    data class Reconnecting(val attempt: Int) : ConnectionState
    data class HostKeyRequired(val fingerprint: String) : ConnectionState
    data class Failed(val error: AppError) : ConnectionState
}

/**
 * Owns ONE persistent SSH connection for the active server, multiplexing exec/shell
 * channels on top of it (PRD v2 §3.4). All features share this instead of opening a fresh
 * connection per operation. Auto-reconnects with backoff while the profile stays active.
 */
@Singleton
class SessionManager @Inject constructor(
    private val sshClient: SshClient
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val stateLock = Mutex()

    private val _state = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    val state: StateFlow<ConnectionState> = _state.asStateFlow()

    private var connection: SshConnection? = null
    private var profile: ServerProfile? = null
    private var password: String? = null
    private var reconnectJob: Job? = null

    /** Current active profile id, or null. */
    val activeProfileId: String? get() = profile?.id

    /** Switches (or sets) the active server and connects. */
    fun setActive(target: ServerProfile, secret: String, autoConnect: Boolean = true) {
        val same = profile?.id == target.id && password == secret
        profile = target
        password = secret
        if (same && _state.value is ConnectionState.Connected) return
        if (same && _state.value is ConnectionState.Connecting) return
        runCatching { connection?.let { scope.launch { it.disconnect() } } }
        connection = null
        if (autoConnect) connect()
    }

    fun clear() {
        reconnectJob?.cancel()
        runCatching { connection?.let { scope.launch { it.disconnect() } } }
        connection = null
        profile = null
        password = null
        _state.value = ConnectionState.Idle
    }

    fun connect() {
        val target = profile ?: return
        val secret = password ?: return
        reconnectJob?.cancel()
        _state.value = ConnectionState.Connecting
        reconnectJob = scope.launch {
            attemptConnect(target, secret)
        }
    }

    /** Builds the auth material for a profile: private key when set, else password. */
    private fun authFor(target: ServerProfile, secret: String): id.anargya.veacontrol.core.ssh.SshAuth =
        if (target.authMethod == id.anargya.veacontrol.data.AuthMethod.PRIVATE_KEY) {
            id.anargya.veacontrol.core.ssh.SshAuth(privateKeyPem = secret)
        } else {
            id.anargya.veacontrol.core.ssh.SshAuth(password = secret)
        }

    private suspend fun attemptConnect(target: ServerProfile, secret: String) {
        val conn = connection ?: sshClient.open(target, authFor(target, secret)).also { connection = it }
        val start = System.currentTimeMillis()
        try {
            conn.connect()
            val latency = withContext(Dispatchers.IO) { System.currentTimeMillis() - start }
            _state.value = ConnectionState.Connected(latency)
            watchDisconnect(conn)
        } catch (e: HostKeyNotPinnedException) {
            _state.value = ConnectionState.HostKeyRequired(e.fingerprint)
        } catch (e: HostKeyMismatchException) {
            _state.value = ConnectionState.Failed(AppError.HostKey(changed = true, technical = e.message))
        } catch (e: Exception) {
            _state.value = ConnectionState.Failed(ErrorMapper.map(e))
            scheduleReconnect()
        }
    }

    /** Watches the underlying connection so a drop triggers reconnect. */
    private suspend fun watchDisconnect(conn: SshConnection) {
        // The SshConnection exposes a state flow; block-scan for a Failed terminal.
        conn.state.collect { st ->
            if (st is SshState.Failed) {
                _state.value = ConnectionState.Failed(ErrorMapper.map(IllegalStateException(st.reason)))
                scheduleReconnect()
            }
        }
    }

    private fun scheduleReconnect() {
        val target = profile ?: return
        val secret = password ?: return
        reconnectJob?.cancel()
        reconnectJob = scope.launch {
            for (attempt in 1..ReconnectBackoff.attempts) {
                _state.value = ConnectionState.Reconnecting(attempt = attempt)
                delay(ReconnectBackoff.delayFor(attempt))
                connection?.let { runCatching { it.disconnect() } }
                connection = null
                val conn = sshClient.open(target, authFor(target, secret)).also { connection = it }
                val start = System.currentTimeMillis()
                try {
                    conn.connect()
                    _state.value = ConnectionState.Connected(System.currentTimeMillis() - start)
                    watchDisconnect(conn)
                    return@launch
                } catch (e: HostKeyNotPinnedException) {
                    _state.value = ConnectionState.HostKeyRequired(e.fingerprint)
                    return@launch
                } catch (e: HostKeyMismatchException) {
                    _state.value = ConnectionState.Failed(AppError.HostKey(changed = true, technical = e.message))
                    return@launch
                } catch (_: Exception) {
                    // keep retrying with the next backoff step
                }
            }
            _state.value = ConnectionState.Failed(
                ErrorMapper.map(IllegalStateException("Reconnect gave up after backoff"))
            )
        }
    }

    /** Ensures a live connection, connecting if needed; throws on failure. */
    suspend fun ensureConnected(): SshConnection = stateLock.withLock {
        val target = requireNotNull(profile)
        val conn = connection ?: sshClient.open(target, authFor(target, requireNotNull(password)))
            .also { connection = it }
        val current = conn.state.value
        if (current !is SshState.Connected) {
            conn.connect()
        }
        conn
    }

    suspend fun openExec(command: String): ExecChannel = ensureConnected().openExec(command)

    suspend fun openShell(term: String = "xterm-256color", cols: Int = 80, rows: Int = 24): ShellChannel =
        ensureConnected().openShell(term, cols, rows)

    /** Manual reconnect (e.g. from the connection detail sheet). */
    fun reconnectNow() {
        runCatching { connection?.let { scope.launch { it.disconnect() } } }
        connection = null
        connect()
    }
}
