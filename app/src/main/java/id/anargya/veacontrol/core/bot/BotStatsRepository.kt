package id.anargya.veacontrol.core.bot

import id.anargya.veacontrol.core.console.VeaJsonConsole
import id.anargya.veacontrol.core.console.VeaStatus
import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Aggregated bot stats coming from the bot's own database via the control socket. */
data class BotInfo(
    val reachable: Boolean,
    val botName: String?,
    val version: String?,
    val connected: Boolean,
    val groups: Int?,
    val registeredGroups: Int?,
    val owners: Int?,
    val plugins: Int?,
    val totalCommands: Int?,
    val commandCount: Int?,
    val eventLogCount: Int?,
    /** OWNER_NUMBER from the bot's .env (digits only), when readable. */
    val ownerNumbers: List<String> = emptyList(),
    /** Bot version from config/package (e.g. "2.0.0"). */
    val botVersion: String? = null,
    /** BOT_DEVELOPER from the bot's .env. */
    val developer: String? = null,
    val topCommand: String?,
    val uptimeMs: Long?,
    val pingMs: Long?,
    val memoryBytes: Long?,
    val error: String? = null
) {
    companion object {
        fun unreachable(error: String? = null) = BotInfo(
            reachable = false, botName = null, version = null, connected = false,
            groups = null, registeredGroups = null, owners = null, plugins = null,
            totalCommands = null, commandCount = null, eventLogCount = null,
            ownerNumbers = emptyList(), botVersion = null, developer = null,
            topCommand = null, uptimeMs = null, pingMs = null, memoryBytes = null,
            error = error
        )
    }
}

/**
 * Reads bot statistics from the bot's database through its control socket. Values are real
 * or null — never fabricated. Uses the shared [SessionManager] connection.
 */
@Singleton
class BotStatsRepository @Inject constructor(
    private val session: SessionManager
) {
    suspend fun load(profile: ServerProfile): BotInfo = withContext(Dispatchers.IO) {
        val console = runCatching {
            VeaJsonConsole(session.ensureConnected(), profile.console.socketPath, ownsConnection = false)
        }.getOrNull() ?: return@withContext BotInfo.unreachable("SSH tidak terhubung")
        return@withContext load(console)
    }

    /** Same stats, on a console the caller already manages (e.g. the Bot Control screen). */
    suspend fun load(console: VeaJsonConsole): BotInfo = withContext(Dispatchers.IO) {
        val owns = !console.isConnected()

        try {
            console.connect()
            val connected = console.state.first {
                it is id.anargya.veacontrol.core.console.ConsoleState.Connected ||
                    it is id.anargya.veacontrol.core.console.ConsoleState.Failed
            } is id.anargya.veacontrol.core.console.ConsoleState.Connected
            if (!connected) {
                return@withContext BotInfo.unreachable("Control socket tidak terjangkau")
            }

            val status: VeaStatus? = console.status().getOrNull()
            val stats = console.stats().getOrNull()?.optJSONObject("stats")
            val owners = console.ownerList().getOrNull()
                ?.optJSONArray("owners")?.length()
            val plugins = console.pluginInfo().getOrNull()
                ?.optJSONObject("info")?.optInt("count")
            val regs = console.regList().getOrNull()
                ?.optJSONArray("registrations")
            val registered = regs?.let { arr ->
                (0 until arr.length()).count { i ->
                    arr.optJSONObject(i)?.optBoolean("activated", true) == true
                }
            }
            val topCommand = stats?.optJSONArray("topCommands")?.let { arr ->
                if (arr.length() == 0) null
                else arr.optJSONObject(0)?.optString("name")?.ifBlank { null }
            }

            val system = console.systemInfo().getOrNull()?.optJSONObject("system")
            val envOwners = console.envList().getOrNull()
                ?.optJSONArray("entries")
                ?.let { arr -> ownerNumbers(arr) }
                .orEmpty()

            BotInfo(
                reachable = true,
                botName = status?.bot ?: "VEA",
                version = system?.optString("node")?.ifBlank { null },
                botVersion = system?.optString("version")?.ifBlank { null },
                developer = system?.optString("developer")?.ifBlank { null },
                ownerNumbers = envOwners.ifEmpty { ownersNumbers(console) },

                connected = status?.connected ?: false,
                groups = status?.groups,
                registeredGroups = registered,
                owners = owners,
                plugins = plugins,
                totalCommands = stats?.optInt("totalCommandUsage"),
                commandCount = stats?.optInt("commandCount"),
                eventLogCount = stats?.optInt("eventLogCount"),
                topCommand = topCommand,
                uptimeMs = status?.uptimeMs,
                pingMs = status?.pingMs ?: console.ping(),
                memoryBytes = status?.memoryBytes
            )
        } catch (e: Exception) {
            BotInfo.unreachable(e.message)
        } finally {
            if (owns) runCatching { console.disconnect() }
        }
    }

    /** Fallback when .env is unreadable: the extra owner list from the bot database. */
    private suspend fun ownersNumbers(console: VeaJsonConsole): List<String> =
        console.ownerList().getOrNull()?.optJSONArray("owners")?.let { arr ->
            List(arr.length()) { i -> arr.optString(i) }.filter { it.isNotBlank() }
        }.orEmpty()

    companion object {
        /** Accepted .env keys for the owner list, in priority order. */
        val OWNER_ENV_KEYS = listOf("OWNER_NUMBER", "OWNER_NUMBERS")

        /**
         * OWNER_NUMBER / OWNER_NUMBERS env entries -> digits. Only keys that actually name
         * an owner are read; every other .env value (secrets included) is ignored here.
         */
        fun ownerNumbers(entries: org.json.JSONArray): List<String> =
            OWNER_ENV_KEYS.flatMap { key ->
                (0 until entries.length()).firstNotNullOfOrNull { i ->
                    val entry = entries.optJSONObject(i) ?: return@firstNotNullOfOrNull null
                    if (entry.optString("key") != key) return@firstNotNullOfOrNull null
                    val raw = entry.optString("value")
                    if (raw.isBlank() || raw.startsWith("****")) return@firstNotNullOfOrNull null
                    splitOwnerNumbers(raw)
                }.orEmpty()
            }.distinct()

        /** Splits on commas/whitespace and keeps digit runs (WhatsApp numbers lack '+'). */
        fun splitOwnerNumbers(raw: String): List<String> =
            raw.split(',', ';', ' ', '\n', '\t')
                .map { it.filter(Char::isDigit) }
                .filter { it.isNotEmpty() }
    }
}
