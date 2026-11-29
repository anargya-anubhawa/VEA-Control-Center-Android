package id.anargya.veacontrol.data

import id.anargya.veacontrol.core.management.Names
import id.anargya.veacontrol.core.management.isValidAction
import id.anargya.veacontrol.core.tmux.TmuxCommand
import id.anargya.veacontrol.data.db.HostKeyPinDao
import id.anargya.veacontrol.data.db.LegacyProfileMigrator
import id.anargya.veacontrol.data.db.ProfileConfigCodec
import id.anargya.veacontrol.data.db.ProfileDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.json.JSONObject

/**
 * Profile persistence on Room. Keeps the original synchronous `load()`/`save()` API used by
 * existing ViewModels (one small blocking call at startup / on explicit save) while adding
 * a reactive [observe] for the new UI. Replaces the v1 single-row Base64 blob; a one-time
 * migrator imports old rows on first read.
 */
class ProfileRepository(
    private val dao: ProfileDao,
    private val pinDao: HostKeyPinDao,
    private val migrator: LegacyProfileMigrator
) {
    private var migrated = false

    private fun ensureMigrated() {
        if (migrated) return
        runBlocking { migrator.migrateIfNeeded() }
        migrated = true
    }

    /** Never throws: bad data is dropped, not fatal (read inside composition). */
    fun load(): List<ServerProfile> = runCatching {
        ensureMigrated()
        runBlocking { dao.all() }.map { ProfileConfigCodec.toDomain(it) }
    }.getOrElse { emptyList() }

    fun observe(): Flow<List<ServerProfile>> =
        dao.observeAll().map { rows -> rows.map { ProfileConfigCodec.toDomain(it) } }

    @Synchronized
    fun save(profiles: List<ServerProfile>) {
        require(profiles.map { it.id }.distinct().size == profiles.size) { "Profile IDs must be unique." }
        profiles.forEach { profile ->
            val error = profile.validationError()
            require(error == null) { "Invalid profile ${profile.id}: $error" }
        }
        ensureMigrated()
        runBlocking {
            // Replace-all semantics of the v1 blob: delete rows not in the new set.
            val keep = profiles.map { it.id }.toSet()
            dao.all().filter { it.id !in keep }.forEach { dao.delete(it.id) }
            dao.upsertAll(profiles.map { ProfileConfigCodec.toEntity(it) })
            profiles.forEach { profile ->
                val fp = profile.hostKeyFingerprint
                if (fp != null) {
                    pinDao.upsert(
                        id.anargya.veacontrol.data.db.HostKeyPinEntity(
                            profileId = profile.id,
                            sha256Fingerprint = fp,
                            pinnedAtMillis = System.currentTimeMillis()
                        )
                    )
                } else {
                    pinDao.delete(profile.id)
                }
            }
        }
    }

    companion object {
        /** Parses a v1 profile JSON object. Shared with the Room legacy migrator. */
        fun parseLegacyProfile(obj: JSONObject, credentialRef: String?): ServerProfile? = runCatching {
            ServerProfile(
                id = obj.getString("id"),
                displayName = obj.getString("displayName"),
                host = obj.getString("host"),
                port = obj.getInt("port"),
                username = obj.getString("username"),
                authMethod = AuthMethod.valueOf(obj.optString("authMethod", AuthMethod.PASSWORD.name)),
                credentialRef = credentialRef,
                hostKeyFingerprint = if (obj.isNull("hostKeyFingerprint")) null else obj.getString("hostKeyFingerprint"),
                console = obj.optJSONObject("console")?.let {
                    ConsoleConfig(
                        transport = ConsoleTransport.fromStored(
                            it.optString("transport", ConsoleTransport.SSH_EXEC_SOCKET_PROXY.name)
                        ),
                        socketPath = it.optString("socketPath", ConsoleConfig().socketPath),
                        helperCommand = it.optString("helperCommand", ConsoleConfig().helperCommand)
                    )
                } ?: ConsoleConfig(),
                logs = obj.optJSONObject("logs")?.let {
                    TmuxConfig(
                        sessionName = it.optString("sessionName", ""),
                        captureLines = it.optInt("captureLines", TmuxConfig().captureLines),
                        pollingIntervalSeconds = it.optInt("pollingIntervalSeconds", TmuxConfig().pollingIntervalSeconds)
                    )
                } ?: TmuxConfig(),
                status = obj.optJSONObject("status")?.let {
                    StatusConfig(
                        processName = it.optString("processName", ""),
                        tmuxStatusCommand = it.optString("tmuxStatusCommand", ""),
                        processStatusCommand = it.optString("processStatusCommand", ""),
                        whatsApp = when (it.optString("whatsAppType", "UNCONFIGURED")) {
                            "COMMAND" -> WhatsAppStatus.Command(it.optString("whatsAppCommand", ""))
                            else -> WhatsAppStatus.UNCONFIGURED
                        }
                    )
                } ?: StatusConfig(),
                actions = obj.optJSONArray("actions")?.let { array ->
                    List(array.length()) { index ->
                        array.getJSONObject(index).let {
                            RemoteAction(
                                id = it.getString("id"),
                                label = it.getString("label"),
                                argv = it.optString("argv", ""),
                                requiresConfirmation = it.optBoolean("requiresConfirmation", false)
                            )
                        }
                    }
                } ?: emptyList(),
                startCommand = obj.optString("startCommand", "")
            )
        }.getOrNull()
    }
}

fun ServerProfile.validationError(): String? = when {
    id.isBlank() -> "Profile ID is required."
    displayName.isBlank() || displayName.any(Char::isISOControl) -> "Enter a valid profile name."
    host.isBlank() || host.any { it.isWhitespace() || it.isISOControl() } -> "Enter a valid hostname or IP."
    port !in 1..65535 -> "SSH port must be from 1 to 65535."
    username.isBlank() || username.any { it.isWhitespace() || it.isISOControl() } -> "Enter a valid SSH username."
    !console.socketPath.startsWith('/') || console.socketPath.any(Char::isISOControl) ->
        "Socket path must be absolute and contain no control characters."
    logs.captureLines !in 1..5000 -> "Log capture limit must be from 1 to 5000 lines."
    logs.pollingIntervalSeconds !in 2..300 -> "Log polling interval must be from 2 to 300 seconds."
    hostKeyFingerprint != null && !hostKeyFingerprint.matches(Regex("SHA256:[A-Za-z0-9+/]{43}")) ->
        "Host fingerprint must use OpenSSH SHA256 format."
    logs.sessionName.isNotEmpty() && !TmuxCommand.isValidSessionName(logs.sessionName) ->
        "tmux session may only contain letters, digits, dot, dash, underscore."
    status.processName.isNotEmpty() && !Names.isValid(status.processName) ->
        "Process name may only contain letters, digits, dot, dash, underscore."
    actions.any { !isValidAction(it) } ->
        "Every management action needs a label and a valid command."
    else -> null
}
