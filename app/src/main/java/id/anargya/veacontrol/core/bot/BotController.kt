package id.anargya.veacontrol.core.bot

import id.anargya.veacontrol.core.management.CommandValidator
import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.core.tmux.TmuxCommand
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Result of a bot lifecycle operation. */
data class BotActionResult(val success: Boolean, val message: String)

/**
 * Starts/stops the bot on the VPS via tmux (PRD: dashboard Stop→Start, start with the
 * configured command). All remote commands are fixed argv with quoted, validated values.
 */
@Singleton
class BotController @Inject constructor(
    private val session: SessionManager
) {
    /** True when the bot's tmux session exists (or, if unset, the status probe exits 0). */
    suspend fun isRunning(profile: ServerProfile): Boolean = withContext(Dispatchers.IO) {
        // Most reliable signal: the bot's control socket answers. If it does, the bot runs.
        val viaSocket = runCatching { BotStatsRepository(session).load(profile).reachable }.getOrDefault(false)
        if (viaSocket) return@withContext true
        val sessionName = profile.logs.sessionName
        val command = when {
            sessionName.isNotBlank() && TmuxCommand.isValidSessionName(sessionName) ->
                "tmux has-session -t ${TmuxCommand.quote(sessionName)} 2>/dev/null"
            profile.status.processStatusCommand.isNotBlank() ->
                profile.status.processStatusCommand
            else -> return@withContext false
        }
        runCatching {
            val channel = session.openExec(command)
            try {
                while (channel.read() != null) { /* drain */ }
                (channel.exitStatusOrNull() ?: 1) == 0
            } finally {
                channel.close()
            }
        }.getOrDefault(false)
    }

    /**
     * Starts the bot inside a detached tmux session using [ServerProfile.startCommand].
     * Returns a human message; never throws.
     */
    suspend fun start(profile: ServerProfile): BotActionResult = withContext(Dispatchers.IO) {
        val sessionName = profile.logs.sessionName
        val start = profile.startCommand.trim()
        when {
            start.isEmpty() -> BotActionResult(false, "Start command belum diatur di Server setting.")
            sessionName.isBlank() || !TmuxCommand.isValidSessionName(sessionName) ->
                BotActionResult(false, "tmux session belum diatur/nama tidak valid di Server setting.")
            CommandValidator.validate(start) != null ->
                BotActionResult(false, "Start command tidak valid.")
            else -> runCatching {
                val command = "tmux new-session -d -s ${TmuxCommand.quote(sessionName)} " +
                    TmuxCommand.quote(start)
                val channel = session.openExec(command)
                try {
                    while (channel.read() != null) { /* drain */ }
                    val exit = channel.exitStatusOrNull()
                    if (exit == 0) BotActionResult(true, "Bot dijalankan di tmux '$sessionName'.")
                    else BotActionResult(false, channel.errors().ifBlank { "tmux exit $exit" })
                } finally {
                    channel.close()
                }
            }.getOrElse { BotActionResult(false, it.message ?: "Gagal start bot.") }
        }
    }
}
