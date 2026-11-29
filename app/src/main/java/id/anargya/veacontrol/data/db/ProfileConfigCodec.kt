package id.anargya.veacontrol.data.db

import id.anargya.veacontrol.data.ConsoleConfig
import id.anargya.veacontrol.data.ConsoleTransport
import id.anargya.veacontrol.data.RemoteAction
import id.anargya.veacontrol.data.ServerProfile
import id.anargya.veacontrol.data.StatusConfig
import id.anargya.veacontrol.data.TmuxConfig
import id.anargya.veacontrol.data.AuthMethod
import id.anargya.veacontrol.data.WhatsAppStatus
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Serializable shape of a profile's nested configuration (console/logs/status/actions). */
@Serializable
data class ProfileConfig(
    val transport: String = ConsoleTransport.SSH_EXEC_SOCKET_PROXY.name,
    val socketPath: String = "/tmp/vea-console.sock",
    val helperCommand: String = "node /opt/vea-remote/socket-proxy.js",
    val sessionName: String = "",
    val captureLines: Int = 300,
    val pollingIntervalSeconds: Int = 3,
    val processName: String = "",
    val processStatusCommand: String = "",
    val whatsAppType: String = "UNCONFIGURED",
    val whatsAppCommand: String = "",
    val startCommand: String = "",
    val actions: List<ActionConfig> = emptyList()
)

@Serializable
data class ActionConfig(
    val id: String,
    val label: String,
    val argv: String,
    val requiresConfirmation: Boolean = false
)

/** Converts between domain [ServerProfile] and Room rows using kotlinx.serialization. */
object ProfileConfigCodec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encodeConfig(profile: ServerProfile): String = json.encodeToString(
        ProfileConfig.serializer(),
        ProfileConfig(
            transport = profile.console.transport.name,
            socketPath = profile.console.socketPath,
            helperCommand = profile.console.helperCommand,
            sessionName = profile.logs.sessionName,
            captureLines = profile.logs.captureLines,
            pollingIntervalSeconds = profile.logs.pollingIntervalSeconds,
            processName = profile.status.processName,
            processStatusCommand = profile.status.processStatusCommand,
            whatsAppType = when (profile.status.whatsApp) {
                WhatsAppStatus.UNCONFIGURED -> "UNCONFIGURED"
                is WhatsAppStatus.Command -> "COMMAND"
            },
            whatsAppCommand = (profile.status.whatsApp as? WhatsAppStatus.Command)?.argv.orEmpty(),
            startCommand = profile.startCommand,
            actions = profile.actions.map {
                ActionConfig(it.id, it.label, it.argv, it.requiresConfirmation)
            }
        )
    )

    fun toEntity(profile: ServerProfile): ServerProfileEntity = ServerProfileEntity(
        id = profile.id,
        displayName = profile.displayName,
        host = profile.host,
        port = profile.port,
        username = profile.username,
        authMethod = profile.authMethod.name,
        credentialRef = profile.credentialRef,
        configJson = encodeConfig(profile),
        hostKeyFingerprint = profile.hostKeyFingerprint
    )

    fun toDomain(entity: ServerProfileEntity): ServerProfile {
        val config = runCatching { json.decodeFromString(ProfileConfig.serializer(), entity.configJson) }
            .getOrElse { ProfileConfig() }
        return ServerProfile(
            id = entity.id,
            displayName = entity.displayName,
            host = entity.host,
            port = entity.port,
            username = entity.username,
            authMethod = runCatching { AuthMethod.valueOf(entity.authMethod) }.getOrDefault(AuthMethod.PASSWORD),
            credentialRef = entity.credentialRef,
            hostKeyFingerprint = entity.hostKeyFingerprint,
            console = ConsoleConfig(
                transport = ConsoleTransport.fromStored(config.transport),
                socketPath = config.socketPath,
                helperCommand = config.helperCommand
            ),
            logs = TmuxConfig(
                sessionName = config.sessionName,
                captureLines = config.captureLines,
                pollingIntervalSeconds = config.pollingIntervalSeconds
            ),
            status = StatusConfig(
                processName = config.processName,
                processStatusCommand = config.processStatusCommand,
                whatsApp = if (config.whatsAppType == "COMMAND")
                    WhatsAppStatus.Command(config.whatsAppCommand) else WhatsAppStatus.UNCONFIGURED
            ),
            actions = config.actions.map {
                RemoteAction(it.id, it.label, it.argv, it.requiresConfirmation)
            },
            startCommand = config.startCommand
        )
    }
}
