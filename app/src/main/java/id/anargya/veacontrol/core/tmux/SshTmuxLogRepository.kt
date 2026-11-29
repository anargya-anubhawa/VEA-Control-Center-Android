package id.anargya.veacontrol.core.tmux

import id.anargya.veacontrol.core.ssh.SshConnection
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * MVP log snapshot: one SSH exec running a fixed, allowlisted `tmux capture-pane` argv.
 * No PTY attachment and no shell concatenation of untrusted values.
 */
class SshTmuxLogRepository(
    private val connection: SshConnection,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : TmuxLogRepository {
    override suspend fun capturePane(sessionName: String, lines: Int): Result<String> =
        runCatching {
            if (!TmuxCommand.isValidSessionName(sessionName)) {
                return@runCatching "No valid tmux session configured for this profile."
            }
            withContext(ioDispatcher) {
                if (connection.state.value !is id.anargya.veacontrol.core.ssh.SshState.Connected) {
                    connection.connect()
                }
                val channel = connection.openExec(TmuxCommand.capturePane(sessionName, lines))
                try {
                    val buffer = ByteArrayOutputStream()
                    while (true) {
                        val chunk = channel.read() ?: break
                        buffer.write(chunk)
                        if (buffer.size() > MAX_BYTES) break
                    }
                    val output = buffer.toString(Charsets.UTF_8.name())
                    if (output.isBlank()) {
                        val error = channel.errors()
                        if (error.isNotBlank()) throw IllegalStateException(error)
                        "No output. Confirm the tmux session '${sessionName}' exists."
                    } else {
                        output
                    }
                } finally {
                    channel.close()
                }
            }
        }

    private companion object {
        const val MAX_BYTES = 4 * 1024 * 1024
    }
}
