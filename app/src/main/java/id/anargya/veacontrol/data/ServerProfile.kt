package id.anargya.veacontrol.data

/**
 * Non-secret server configuration.
 * Passwords/private keys must live in encrypted storage, referenced by credentialRef.
 */
data class ServerProfile(
    val id: String,
    val displayName: String,
    val host: String,
    val port: Int = 22,
    val username: String,
    val authMethod: AuthMethod = AuthMethod.PASSWORD,
    val credentialRef: String? = null,
    val hostKeyFingerprint: String? = null,
    val console: ConsoleConfig = ConsoleConfig(),
    val logs: TmuxConfig = TmuxConfig(),
    val status: StatusConfig = StatusConfig(),
    val actions: List<RemoteAction> = emptyList(),
    /** Command to (re)start the bot inside tmux, e.g. `npm start`. Empty = not configured. */
    val startCommand: String = ""
)

enum class AuthMethod {
    PASSWORD,
    PRIVATE_KEY
}

data class ConsoleConfig(
    val transport: ConsoleTransport = ConsoleTransport.SSH_EXEC_SOCKET_PROXY,
    val socketPath: String = "/tmp/vea-console.sock",
    val helperCommand: String = "node /opt/vea-control/socket-proxy.js"
)

enum class ConsoleTransport {
    /** Raw byte-transparent bridge to a socket proxy helper. */
    SSH_EXEC_SOCKET_PROXY,

    /**
     * VEA's control console: newline-delimited JSON RPC over the bot's Unix socket.
     * Requires a small `node -e` bridge because SSH exec cannot open a Unix socket directly.
     */
    VEA_JSON;

    companion object {
        /**
         * Resolves a stored transport name, tolerating values written before the
         * GX-ID → VEA rename. Profiles saved as `GXID_JSON` keep working instead of
         * silently falling back to the wrong transport.
         */
        fun fromStored(value: String?): ConsoleTransport = when (value) {
            null, "" -> SSH_EXEC_SOCKET_PROXY
            "GXID_JSON" -> VEA_JSON
            else -> runCatching { enumValueOf<ConsoleTransport>(value) }
                .getOrDefault(SSH_EXEC_SOCKET_PROXY)
        }
    }
}

data class TmuxConfig(
    val sessionName: String = "",
    val captureLines: Int = 300,
    val pollingIntervalSeconds: Int = 3
)

/**
 * Independent, per-profile status sources.
 * WhatsApp status is never inferred from process/tmux presence; it requires its own
 * explicit [WhatsAppStatus] probe command.
 */
data class StatusConfig(
    val processName: String = "",
    val tmuxStatusCommand: String = "",
    val processStatusCommand: String = "",
    val whatsApp: WhatsAppStatus = WhatsAppStatus.UNCONFIGURED
)

sealed interface WhatsAppStatus {
    /** No probe configured; the app refuses to guess. */
    data object UNCONFIGURED : WhatsAppStatus

    /** Fixed allowlisted argv; non-zero exit means "not connected". */
    data class Command(val argv: String) : WhatsAppStatus
}

/**
 * An explicitly allowlisted management action. [argv] is a fixed command line the user
 * configured for this profile; it is validated and executed verbatim, never built from
 * other untrusted profile fields.
 */
data class RemoteAction(
    val id: String,
    val label: String,
    val argv: String,
    val requiresConfirmation: Boolean = false
)
