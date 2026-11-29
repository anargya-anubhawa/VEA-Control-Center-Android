package id.anargya.veacontrol.core.management

import id.anargya.veacontrol.core.ssh.ExecChannel
import id.anargya.veacontrol.core.ssh.SshConnection
import id.anargya.veacontrol.core.ssh.SshState
import id.anargya.veacontrol.core.tmux.TmuxCommand
import id.anargya.veacontrol.data.RemoteAction
import id.anargya.veacontrol.data.ServerProfile
import id.anargya.veacontrol.data.WhatsAppStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Runs per-profile, explicitly allowlisted actions and independent status probes over
 * one SSH connection. It never derives WhatsApp status from the process or tmux and never
 * kills a tmux session/server (see [CommandValidator]).
 */
class ManagementAdapter(
    private val connection: SshConnection,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    suspend fun ensureConnected() {
        if (connection.state.value !is SshState.Connected) connection.connect()
    }

    /** Runs the status probes in parallel; every row is independent. */
    suspend fun status(profile: ServerProfile): ServerStatus = withContext(ioDispatcher) {
        ensureConnected()
        val ssh = StatusFormatter.fromSshState(connection.state.value)
        val tmux = probe("tmux has-session -t ${Names.quote(profile.logs.sessionName)}") { profile.logs.sessionName.isNotBlank() }
        val process = probe(profile.status.processStatusCommand) { profile.status.processStatusCommand.isNotBlank() }
        val whatsApp = when (val config = profile.status.whatsApp) {
            WhatsAppStatus.UNCONFIGURED -> StatusCheck(StatusValue.UNKNOWN, "Not configured; not inferred from process")
            is WhatsAppStatus.Command -> probe(config.argv) { true }
        }
        ServerStatus(
            ssh = ssh,
            console = StatusCheck(
                StatusValue.UNKNOWN,
                if (profile.console.socketPath.isNotBlank()) "Open the console to check" else "No socket configured"
            ),
            tmux = tmux,
            process = process,
            whatsApp = whatsApp
        )
    }

    private suspend fun probe(command: String, configured: () -> Boolean): StatusCheck {
        if (!configured()) return StatusFormatter.fromExit(false, null, "")
        if (command.isBlank()) return StatusFormatter.fromExit(false, null, "")
        CommandValidator.validate(command)?.let { return StatusCheck(StatusValue.UNKNOWN, it) }
        val channel = connection.openExec(command)
        return try {
            channel.drain()
            val exit = channel.exitStatusOrNull()
            StatusFormatter.fromExit(true, exit, channel.errors())
        } catch (error: Exception) {
            StatusCheck(StatusValue.UNKNOWN, error.message ?: "Probe failed")
        } finally {
            channel.close()
        }
    }

    /** Executes one allowlisted action, after re-validating it against the same rules. */
    suspend fun run(action: RemoteAction): ActionOutcome = withContext(ioDispatcher) {
        CommandValidator.validate(action.argv)?.let { message ->
            return@withContext ActionOutcome(false, null, "", message)
        }
        try {
            ensureConnected()
            val channel = connection.openExec(action.argv)
            try {
                val output = channel.drain()
                val error = channel.errors()
                val exit = channel.exitStatusOrNull()
                ActionOutcome(
                    success = exit == 0,
                    exitCode = exit,
                    output = output,
                    error = if (exit != 0) error.ifBlank { "Exited with code ${exit ?: "?"}" } else null
                )
            } finally {
                channel.close()
            }
        } catch (error: Exception) {
            ActionOutcome(false, null, "", error.message ?: "Action failed")
        }
    }

    private suspend fun ExecChannel.drain(limit: Int = 512 * 1024): String {
        val builder = StringBuilder()
        withTimeoutOrNull(15_000) {
            while (builder.length < limit) {
                val chunk = read() ?: break
                builder.append(chunk.toString(Charsets.UTF_8))
            }
        }
        return builder.toString()
    }

}

internal fun isValidAction(action: RemoteAction): Boolean =
    action.id.isNotBlank() && action.label.isNotBlank() && CommandValidator.validate(action.argv) == null
