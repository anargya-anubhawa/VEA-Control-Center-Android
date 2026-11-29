package id.anargya.veacontrol.core.management

import id.anargya.veacontrol.core.ssh.SshState

enum class StatusValue {
    OK,
    DOWN,
    UNKNOWN
}

data class StatusCheck(val value: StatusValue, val detail: String)

data class ServerStatus(
    val ssh: StatusCheck,
    val console: StatusCheck,
    val tmux: StatusCheck,
    val process: StatusCheck,
    val whatsApp: StatusCheck
)

data class ActionOutcome(
    val success: Boolean,
    val exitCode: Int?,
    val output: String,
    val error: String?
)

/** Shared names for configured session/process that must never be interpolated loosely. */
object Names {
    private val PATTERN = Regex("^[A-Za-z0-9_.-]{1,64}$")

    fun isValid(name: String): Boolean = name.matches(PATTERN)

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}

/**
 * Validates user-supplied allowlisted commands. Shared by the editor and the runner so
 * the UI and the executor never disagree about what is permitted.
 */
object CommandValidator {
    /** Patterns refused outright; this is a guardrail, not a sandbox. */
    private val DENIED = listOf(
        Regex("""\brm\s+-[a-z]*[rR]"""),
        Regex("""\bmkfs\b""", RegexOption.IGNORE_CASE),
        Regex("""\bdd\s+.*of=/dev/""", RegexOption.IGNORE_CASE),
        Regex(""">\s*/dev/"""),
        Regex(""":\(\)\s*\{"""),
        Regex("""\bsudo\b""", RegexOption.IGNORE_CASE)
    )

    /** tmux session/server termination is never a generic restart/stop. */
    private val KILL_TMUX = Regex("""\btmux\s+kill-(session|server)\b""", RegexOption.IGNORE_CASE)

    fun validate(argv: String): String? {
        val trimmed = argv.trim()
        return when {
            trimmed.isEmpty() -> "Command is empty."
            trimmed.any(Char::isISOControl) -> "Command contains control characters."
            trimmed.length > 512 -> "Command is too long (max 512 characters)."
            DENIED.any { it.containsMatchIn(trimmed) } -> "Command uses a blocked pattern."
            KILL_TMUX.containsMatchIn(trimmed) ->
                "Killing the tmux session/server is not a valid restart or stop operation."
            else -> null
        }
    }

    fun isDestructive(argv: String): Boolean {
        val lower = argv.lowercase()
        return listOf("stop", "restart", "reboot", "shutdown", "kill").any(lower::contains)
    }
}

/** Maps low-level states to UI status rows. Pure and unit-testable. */
object StatusFormatter {
    fun fromSshState(state: SshState): StatusCheck = when (state) {
        SshState.Connected -> StatusCheck(StatusValue.OK, "Connected")
        SshState.Connecting, SshState.Authenticating -> StatusCheck(StatusValue.UNKNOWN, "Connecting")
        SshState.HostKeyConfirmationRequired -> StatusCheck(StatusValue.UNKNOWN, "Host key not confirmed")
        SshState.Disconnected -> StatusCheck(StatusValue.DOWN, "Disconnected")
        is SshState.Failed -> StatusCheck(StatusValue.DOWN, state.reason)
    }

    fun fromExit(configured: Boolean, exitCode: Int?, stderr: String): StatusCheck = when {
        !configured -> StatusCheck(StatusValue.UNKNOWN, "Not configured for this profile")
        exitCode == null -> StatusCheck(StatusValue.UNKNOWN, "No exit status (command not finished)")
        exitCode == 0 -> StatusCheck(StatusValue.OK, "Running")
        else -> StatusCheck(StatusValue.DOWN, stderr.ifBlank { "Exited with code $exitCode" }.take(160))
    }
}
