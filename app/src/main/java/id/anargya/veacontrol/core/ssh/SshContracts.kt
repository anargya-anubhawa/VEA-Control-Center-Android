package id.anargya.veacontrol.core.ssh

import kotlinx.coroutines.flow.StateFlow

sealed interface SshState {
    data object Disconnected : SshState
    data object Connecting : SshState
    data object HostKeyConfirmationRequired : SshState
    data object Authenticating : SshState
    data object Connected : SshState
    data class Failed(val reason: String) : SshState
}

interface SshConnection {
    val state: StateFlow<SshState>
    suspend fun connect()
    suspend fun openExec(command: String): ExecChannel

    /** Opens an interactive login shell (PTY), like `ssh host` in a real terminal. */
    suspend fun openShell(term: String = "xterm-256color", cols: Int = 80, rows: Int = 24): ShellChannel
    suspend fun disconnect()
}

/** Interactive PTY-backed shell: byte stream both ways plus remote resize. */
interface ShellChannel {
    suspend fun write(bytes: ByteArray)
    suspend fun read(bufferSize: Int = 8192): ByteArray?
    suspend fun resize(cols: Int, rows: Int)
    suspend fun close()
}

interface ExecChannel {
    suspend fun write(bytes: ByteArray)
    suspend fun read(bufferSize: Int = 8192): ByteArray?

    /** Remote stderr; never contains console payload bytes. */
    suspend fun errors(): String

    /** Remote exit status, or null while unknown/unavailable. */
    suspend fun exitStatusOrNull(): Int?

    suspend fun close()
}
