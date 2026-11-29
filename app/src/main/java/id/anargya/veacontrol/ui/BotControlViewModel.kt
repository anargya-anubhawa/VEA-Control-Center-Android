package id.anargya.veacontrol.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import id.anargya.veacontrol.core.bot.BotStatsRepository
import id.anargya.veacontrol.core.console.VeaJsonConsole
import id.anargya.veacontrol.core.console.VeaTarget
import id.anargya.veacontrol.core.session.SessionManager
import id.anargya.veacontrol.core.ssh.SshConnectionRef
import id.anargya.veacontrol.data.ServerProfile
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONObject

data class GroupSummary(
    val jid: String,
    val name: String,
    val alias: String?,
    val registered: Boolean,
    val management: Boolean = false,
    val logPanel: Boolean = false
)

/** How a registered group is used inside the bot (mirrors isManagementGroup / logPanel). */
enum class GroupRole(val wire: String, val label: String) {
    NORMAL("normal", "Biasa"),
    MANAGEMENT("management", "Manajemen"),
    LOG("log", "Log panel");

    companion object {
        fun fromWire(value: String?): GroupRole =
            entries.firstOrNull { it.wire == value } ?: NORMAL
    }
}

data class OwnerEntry(val number: String, val addedBy: String?)

data class AccessState(
    val whitelistEnabled: Boolean,
    val registrationMode: String,
    val whitelist: List<OwnerEntry>
)

data class ScheduleEntry(
    val id: String,
    val jid: String,
    val content: String,
    val sendTime: String,
    val recurrence: String,
    val recurrenceValue: String?,
    val active: Boolean
)

data class StatEntry(val name: String, val count: Int)

data class BotStats(
    val topCommands: List<StatEntry>,
    val totalUsage: Int,
    val commandCount: Int,
    val eventLogCount: Int
)

data class GroupFlags(
    val jid: String,
    val antilink: Boolean,
    val antivirtex: Boolean,
    val antinsfw: Boolean,
    val antibot: Boolean,
    val antijudol: String,
    val antijudolMode: String,
    val allowAdminCommands: Boolean,
    val registered: Boolean
)

data class NoteEntry(val name: String, val content: String)

data class FilterEntry(val trigger: String, val content: String)

data class RegistrationEntry(
    val jid: String,
    val name: String,
    val alias: String?,
    val status: String,
    val activated: Boolean,
    val role: GroupRole = GroupRole.NORMAL
)

data class FederationEntry(val id: String, val name: String, val alias: String?, val groups: List<String>)

data class PluginInfo(
    val count: Int,
    val byCategory: Map<String, List<String>>,
    val conflicts: Int,
    val loadErrors: Int
)

data class EnvEntry(val key: String, val value: String, val secret: Boolean, val set: Boolean)

data class SettingSpec(
    val key: String,
    val label: String,
    val type: String, // enum | bool | int | text | jid
    val options: List<String> = emptyList(),
    val min: Int? = null,
    val max: Int? = null
)

/**
 * Drives the Bot Control screen. Owns one [VeaJsonConsole] session started from the
 * active profile so all bot operations (groups, owners, settings, schedule, stats,
 * media) share a single SSH + socket connection.
 */
@HiltViewModel
class BotControlViewModel @Inject constructor(
    /** Shared persistent SSH connection (same one Dashboard/Remote use). */
    private val sshSession: SessionManager,
    private val botStatsRepository: BotStatsRepository
) : ViewModel() {
    private var console: VeaJsonConsole? = null
    private var startJob: Job? = null

    var connected by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var actionMessage by mutableStateOf<String?>(null)

    var groups by mutableStateOf<List<GroupSummary>>(emptyList())
        private set
    var owners by mutableStateOf<List<OwnerEntry>>(emptyList())
        private set
    var access by mutableStateOf<AccessState?>(null)
        private set
    var settings by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var schedules by mutableStateOf<List<ScheduleEntry>>(emptyList())
        private set
    var stats by mutableStateOf<BotStats?>(null)
        private set
    var banned by mutableStateOf<List<String>>(emptyList())
        private set
    var registrations by mutableStateOf<List<RegistrationEntry>>(emptyList())
        private set
    var federations by mutableStateOf<List<FederationEntry>>(emptyList())
        private set
    var notes by mutableStateOf<List<NoteEntry>>(emptyList())
        private set
    var filters by mutableStateOf<List<FilterEntry>>(emptyList())
        private set
    var blacklist by mutableStateOf<List<String>>(emptyList())
        private set
    var pluginInfo by mutableStateOf<PluginInfo?>(null)
        private set
    var envEntries by mutableStateOf<List<EnvEntry>>(emptyList())
        private set
    var envExists by mutableStateOf(false)
        private set
    // Built-in fallback so dropdowns work even before the bot exposes settings-options.
    var settingsCatalog by mutableStateOf(BUILTIN_SETTINGS_CATALOG)
        private set
    var eventLogs by mutableStateOf<List<String>>(emptyList())
        private set
    /** Bot stats incl. the real owner list from the bot's .env (falls back to db owners). */
    var botInfo by mutableStateOf<id.anargya.veacontrol.core.bot.BotInfo?>(null)
        private set
    var scopeJid by mutableStateOf<String?>(null) // selected group for scope-based tabs, null = global

    fun selectScope(jid: String?) {
        scopeJid = jid
        loadNotes(); loadFilters(); loadBlacklist()
    }

    private var lastTab: String = "Groups"
    private var lastProfile: ServerProfile? = null
    private var lastPassword: String? = null

    fun reconnect() {
        val profile = lastProfile ?: return
        val password = lastPassword ?: return
        stop()
        start(profile, password)
    }

    fun start(profile: ServerProfile, password: String) {
        if (connected || startJob?.isActive == true) return
        lastProfile = profile
        lastPassword = password
        sshSession.setActive(profile, password, autoConnect = true)
        val console = VeaJsonConsole(
            connection = SshConnectionRef(sshSession, profile, password),
            socketPath = profile.console.socketPath,
            ownsConnection = false
        )
        this.console = console
        loading = true
        error = null
        startJob = viewModelScope.launch {
            runCatching { console.connect() }
            if (console.awaitConnected()) {
                connected = true
                error = null
                loadInitial()
                // Watch for a drop so the UI can offer reconnect without leaving the screen.
                launch {
                    console.state.collect { st ->
                        if (connected && st is id.anargya.veacontrol.core.console.ConsoleState.Failed) {
                            connected = false
                            error = "Koneksi terputus: ${st.reason}. Tekan Reconnect."
                        }
                    }
                }
            } else {
                connected = false
                error = "Could not open the bot control connection."
            }
            loading = false
        }
    }

    private suspend fun VeaJsonConsole.awaitConnected(): Boolean {
        val terminal = state.first { st ->
            st is id.anargya.veacontrol.core.console.ConsoleState.Connected ||
                st is id.anargya.veacontrol.core.console.ConsoleState.Failed
        }
        return terminal is id.anargya.veacontrol.core.console.ConsoleState.Connected
    }

    fun refreshAll() { refreshFor(lastTab) }

    /**
     * Loads only what the given tab needs. Bot Control has 16 areas; refreshing all of
     * them (including the `.env` read) on every button press was slow and noisy.
     */
    fun refreshFor(tab: String) {
        lastTab = tab
        loading = true
        loadSettingsCatalog()
        when (tab) {
            "Groups" -> { loadGroups(); loadBotInfo() }
            "Security" -> loadGroups()
            "Registry" -> { loadRegistrations(); loadGroups() }
            "Notes" -> loadNotes()
            "Filters" -> loadFilters()
            "Blacklist" -> loadBlacklist()
            "Schedule" -> loadSchedules()
            "Owners" -> { loadOwners(); loadBotInfo() }
            "Access" -> loadAccess()
            "Banned" -> loadBanned()
            "Federation" -> loadFederations()
            "Settings" -> loadSettings()
            "Env" -> loadEnv()
            "Stats" -> loadStats()
            "Plugins" -> loadPluginInfo()
            "Log" -> loadEventLogs()
        }
        viewModelScope.launch {
            // loading is cleared by the *last* call finishing; these run in the same scope.
            kotlinx.coroutines.delay(400)
            if (loading) loading = false
        }
    }

    /** First connect: stats + groups + a light set most screens use immediately. */
    private fun loadInitial() {
        loadGroups(); loadBotInfo(); loadSettingsCatalog()
    }

    fun onTabSelected(tab: String) {
        lastTab = tab
        clearActionMessage()
    }

    private fun withConsole(block: suspend (VeaJsonConsole) -> Unit) {
        val session = console
        if (session == null) { error = "Not connected."; return }
        viewModelScope.launch {
            runCatching { block(session) }.onFailure { error = it.message }
        }
    }

    private fun loadBotInfo() = withConsole { s ->
        botInfo = botStatsRepository.load(s).takeIf { it.reachable }
    }

    fun setGroupRole(jid: String, role: GroupRole, onDone: (() -> Unit)? = null) = withConsole { s ->
        s.regSetRole(jid, role.wire).onSuccess {
            actionMessage = "Peran grup diubah ke ${role.label}."
            loadRegistrations(); loadGroups()
            onDone?.invoke()
        }.onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    /** Resolves a JID or WhatsApp invite link to a JID (via the bot); null on failure. */
    fun resolveJidOrLink(input: String, onResult: (String?, String?) -> Unit) {
        val session = console
        if (session == null) { actionMessage = "Belum terhubung."; onResult(null, null); return }
        viewModelScope.launch {
            session.regResolve(input).fold(
                onSuccess = {
                    val jid = it.optString("jid").ifBlank { null }
                    onResult(jid, it.optString("name").ifBlank { null })
                },
                onFailure = { actionMessage = "Gagal resolve: ${it.message}"; onResult(null, null) }
            )
        }
    }

    fun loadGroups() = withConsole { s ->
        s.groupList().onSuccess { groups = parseGroups(it) }.onFailure { error = it.message }
    }

    fun loadOwners() = withConsole { s ->
        s.ownerList().onSuccess { owners = parseOwners(it) }.onFailure { error = it.message }
    }

    fun loadAccess() = withConsole { s ->
        s.accessGet().onSuccess { access = parseAccess(it) }.onFailure { error = it.message }
    }

    fun loadSettings() = withConsole { s ->
        s.settingsGet().onSuccess { settings = parseSettings(it) }.onFailure { error = it.message }
    }

    fun loadSchedules() = withConsole { s ->
        s.scheduleList().onSuccess { schedules = parseSchedules(it) }.onFailure { error = it.message }
    }

    fun loadStats() = withConsole { s ->
        s.stats().onSuccess { stats = parseStats(it) }.onFailure { error = it.message }
    }

    fun addOwner(number: String) = withConsole { s ->
        s.ownerAdd(number).onSuccess { owners = parseOwners(it); actionMessage = "Owner ditambahkan." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun removeOwner(number: String) = withConsole { s ->
        s.ownerRemove(number).onSuccess { owners = parseOwners(it); actionMessage = "Owner dihapus." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun setWhitelist(enabled: Boolean) = withConsole { s ->
        s.accessSet(whitelistEnabled = enabled).onSuccess { access = parseAccess(it) }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun setRegistrationMode(mode: String) = withConsole { s ->
        s.accessSet(registrationMode = mode).onSuccess { access = parseAccess(it) }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun addWhitelist(number: String) = withConsole { s ->
        s.accessSet(addWhitelist = number).onSuccess { access = parseAccess(it); actionMessage = "Whitelist ditambah." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun removeWhitelist(number: String) = withConsole { s ->
        s.accessSet(removeWhitelist = number).onSuccess { access = parseAccess(it) }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun updateSetting(key: String, value: String): Boolean {
        val json = JSONObject().put(key, coerce(value))
        withConsole { s ->
            s.settingsSet(json).onSuccess {
                // Reply only carries the applied keys; merge into the current map (don't wipe it).
                settings = settings + (key to value)
                actionMessage = "Setting disimpan."
            }.onFailure { actionMessage = "Gagal: ${it.message}" }
        }
        return true
    }

    fun addSchedule(
        jid: String?,
        content: String,
        sendTime: String,
        recurrence: String,
        recurrenceValue: String?,
        global: Boolean
    ) = withConsole { s ->
        s.scheduleAdd(jid, content, sendTime, recurrence, recurrenceValue, global)
            .onSuccess { loadSchedules(); actionMessage = "Jadwal dibuat." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun deleteSchedule(id: String) = withConsole { s ->
        s.scheduleDelete(id).onSuccess { loadSchedules() }.onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun groupAction(label: String, block: suspend (VeaJsonConsole) -> Result<*>): Unit =
        withConsole { s ->
            block(s).onSuccess { actionMessage = "$label berhasil."; loadGroups() }
                .onFailure { actionMessage = "$label gagal: ${it.message}" }
        }

    fun groupInfo(jid: String, onResult: (String) -> Unit) = withConsole { s ->
        s.groupInfo(jid).onSuccess { onResult(it.optJSONObject("group")?.toString(2) ?: it.toString(2)) }
            .onFailure { onResult("Gagal: ${it.message}") }
    }

    fun loadBanned() = withConsole { s ->
        s.bannedList().onSuccess { banned = parseStringList(it, "banned") }
    }

    fun loadRegistrations() = withConsole { s ->
        s.regList().onSuccess { registrations = parseRegistrations(it) }
    }

    fun loadFederations() = withConsole { s ->
        s.fedList().onSuccess { federations = parseFederations(it) }
    }

    fun loadNotes() = withConsole { s ->
        s.noteList(scopeJid).onSuccess { notes = parseNotes(it) }
    }

    fun loadFilters() = withConsole { s ->
        s.filterList(scopeJid).onSuccess { filters = parseFilters(it) }
    }

    fun loadBlacklist() = withConsole { s ->
        s.blacklistList(scopeJid).onSuccess { blacklist = parseBlacklist(it) }
    }

    fun loadPluginInfo() = withConsole { s ->
        s.pluginInfo().onSuccess { pluginInfo = parsePluginInfo(it) }
    }

    fun loadEnv() = withConsole { s ->
        s.envList().onSuccess {
            envExists = it.optBoolean("exists")
            envEntries = parseEnv(it)
        }
    }

    fun loadSettingsCatalog() = withConsole { s ->
        s.settingsOptions().onSuccess {
            // bot catalog overrides the built-in fallback (but never removes entries)
            settingsCatalog = BUILTIN_SETTINGS_CATALOG + parseCatalog(it)
        }
    }

    fun saveEnv(values: Map<String, String>) = withConsole { s ->
        val json = JSONObject()
        values.forEach { (k, v) -> json.put(k, v) }
        s.envSet(json).onSuccess { loadEnv(); actionMessage = ".env disimpan — restart bot untuk menerapkan." }
            .onFailure { actionMessage = "Gagal simpan .env: ${it.message}" }
    }

    fun loadEventLogs() = withConsole { s ->
        s.eventLogs(60).onSuccess { eventLogs = parseEventLogs(it) }
    }

    fun addBanned(number: String) = withConsole { s ->
        s.bannedAdd(number).onSuccess { banned = parseStringList(it, "banned") }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun removeBanned(number: String) = withConsole { s ->
        s.bannedRemove(number).onSuccess { banned = parseStringList(it, "banned") }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun registerGroup(jid: String, name: String) = withConsole { s ->
        s.regRegister(jid, name).onSuccess { loadRegistrations(); actionMessage = "Grup terdaftar." }
            .onFailure { failure ->
                actionMessage = if (failure.message?.contains("not a member", ignoreCase = true) == true)
                    "Gagal: bot belum jadi anggota grup itu. Tambahkan bot ke grup dulu."
                else "Gagal: ${failure.message}"
            }
    }

    fun unregisterGroup(jid: String) = withConsole { s ->
        s.regUnregister(jid).onSuccess { loadRegistrations(); actionMessage = "Grup di-unregister." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun createFederation(name: String, id: String?) = withConsole { s ->
        s.fedCreate(name, id).onSuccess { loadFederations(); actionMessage = "Federasi dibuat." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun joinFederation(id: String, jid: String) = withConsole { s ->
        s.fedJoin(id, jid).onSuccess { loadFederations(); actionMessage = "Grup gabung federasi." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun addNote(name: String, content: String) = withConsole { s ->
        s.noteAdd(scopeJid, name, content).onSuccess { loadNotes(); actionMessage = "Note disimpan." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun deleteNote(name: String) = withConsole { s ->
        s.noteDelete(scopeJid, name).onSuccess { loadNotes() }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun addFilter(trigger: String, content: String) = withConsole { s ->
        s.filterAdd(scopeJid, trigger, content).onSuccess { loadFilters(); actionMessage = "Filter disimpan." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun deleteFilter(trigger: String) = withConsole { s ->
        s.filterDelete(scopeJid, trigger).onSuccess { loadFilters() }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun addBlacklist(entry: String) = withConsole { s ->
        s.blacklistAdd(scopeJid, entry).onSuccess { loadBlacklist(); actionMessage = "Blacklist ditambah." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun removeBlacklist(entry: String) = withConsole { s ->
        s.blacklistRemove(scopeJid, entry).onSuccess { loadBlacklist() }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun loadGroupFlags(jid: String, onResult: (GroupFlags) -> Unit) = withConsole { s ->
        s.groupFlags(jid).onSuccess { onResult(parseGroupFlags(it)) }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun setGroupFlag(jid: String, key: String, value: Any) = withConsole { s ->
        val flags = JSONObject().put(key, value)
        s.groupSetFlags(jid, flags).onSuccess { actionMessage = "Flag $key disimpan." }
            .onFailure { actionMessage = "Gagal: ${it.message}" }
    }

    fun clearActionMessage() { actionMessage = null }

    fun stop() {
        startJob?.cancel()
        startJob = null
        viewModelScope.launch { runCatching { console?.disconnect() } }
        console = null
        connected = false
    }

    override fun onCleared() {
        stop()
        super.onCleared()
    }

    // ── parsing helpers ──────────────────────────────────────────────
    private fun parseGroups(reply: JSONObject): List<GroupSummary> {
        val arr = reply.optJSONArray("groups") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            GroupSummary(
                jid = o.optString("jid"),
                name = o.optString("name", o.optString("jid")),
                alias = o.optString("alias").takeIf { it.isNotBlank() && it != "null" },
                registered = o.optBoolean("registered"),
                management = o.optBoolean("isManagementGroup", false),
                logPanel = o.optBoolean("logPanel", false)
            )
        }
    }

    private fun parseOwners(reply: JSONObject): List<OwnerEntry> {
        val arr = reply.optJSONArray("owners") ?: return emptyList()
        return List(arr.length()) { i -> OwnerEntry(arr.getString(i), null) }
    }

    private fun parseAccess(reply: JSONObject): AccessState? {
        val a = reply.optJSONObject("access") ?: return null
        val wl = a.optJSONArray("whitelist")
        val list = if (wl == null) emptyList() else List(wl.length()) { i ->
            val o = wl.getJSONObject(i)
            OwnerEntry(o.optString("number"), o.optString("addedBy").takeIf { it.isNotBlank() })
        }
        return AccessState(
            whitelistEnabled = a.optBoolean("whitelistEnabled"),
            registrationMode = a.optString("registrationMode", "open"),
            whitelist = list
        )
    }

    private fun parseSettings(reply: JSONObject): Map<String, String> {
        val obj = reply.optJSONObject("settings") ?: return emptyMap()
        return buildMap {
            obj.keys().forEach { key -> put(key, obj.opt(key)?.toString() ?: "") }
        }
    }

    private fun parseSchedules(reply: JSONObject): List<ScheduleEntry> {
        val arr = reply.optJSONArray("schedules") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            ScheduleEntry(
                id = o.optString("id"),
                jid = o.optString("jid"),
                content = o.optString("content"),
                sendTime = o.optString("sendTime"),
                recurrence = o.optString("recurrence"),
                recurrenceValue = o.optString("recurrenceValue").takeIf { it.isNotBlank() && it != "null" },
                active = o.optBoolean("active", true)
            )
        }
    }

    private fun parseStats(reply: JSONObject): BotStats? {
        val s = reply.optJSONObject("stats") ?: return null
        val arr = s.optJSONArray("topCommands")
        val top = if (arr == null) emptyList() else List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            StatEntry(o.optString("name"), o.optInt("count"))
        }
        return BotStats(
            topCommands = top,
            totalUsage = s.optInt("totalCommandUsage"),
            commandCount = s.optInt("commandCount"),
            eventLogCount = s.optInt("eventLogCount")
        )
    }

    private fun parseStringList(reply: JSONObject, field: String): List<String> {
        val arr = reply.optJSONArray(field) ?: return emptyList()
        return List(arr.length()) { i -> arr.getString(i) }
    }

    private fun parseRegistrations(reply: JSONObject): List<RegistrationEntry> {
        val arr = reply.optJSONArray("registrations") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            RegistrationEntry(
                jid = o.optString("jid"),
                name = o.optString("name"),
                alias = o.optString("alias").takeIf { it.isNotBlank() && it != "null" },
                status = o.optString("status", "active"),
                activated = o.optBoolean("activated", true),
                role = GroupRole.fromWire(o.optString("role"))
            )
        }
    }

    private fun parseFederations(reply: JSONObject): List<FederationEntry> {
        val arr = reply.optJSONArray("federations") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val g = o.optJSONArray("groups")
            val groups = if (g == null) emptyList() else List(g.length()) { j -> g.getString(j) }
            FederationEntry(
                id = o.optString("id"),
                name = o.optString("name", o.optString("id")),
                alias = o.optString("alias").takeIf { it.isNotBlank() && it != "null" },
                groups = groups
            )
        }
    }

    private fun parseNotes(reply: JSONObject): List<NoteEntry> {
        val arr = reply.optJSONArray("notes") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            NoteEntry(o.optString("name"), o.optString("content"))
        }
    }

    private fun parseFilters(reply: JSONObject): List<FilterEntry> {
        val arr = reply.optJSONArray("filters") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            FilterEntry(o.optString("trigger"), o.optString("content"))
        }
    }

    private fun parseBlacklist(reply: JSONObject): List<String> {
        val arr = reply.optJSONArray("entries") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.optJSONObject(i)
            o?.optString("entry")?.ifBlank { null } ?: arr.optString(i)
        }
    }

    private fun parseEventLogs(reply: JSONObject): List<String> {
        val arr = reply.optJSONArray("logs") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.optJSONObject(i) ?: return@List ""
            buildString {
                append(o.optString("type", o.optString("action", "event")))
                o.optString("targetId").takeIf { it.isNotBlank() }?.let { append(" → $it") }
                o.optString("reason").takeIf { it.isNotBlank() }?.let { append(" · $it") }
                o.optString("createdAt").takeIf { it.isNotBlank() }?.let { append("  ($it)") }
            }
        }.filter { it.isNotBlank() }
    }

    private fun parseGroupFlags(reply: JSONObject): GroupFlags {
        val f = reply.optJSONObject("flags") ?: JSONObject()
        return GroupFlags(
            jid = reply.optString("jid"),
            antilink = f.optBoolean("antilink"),
            antivirtex = f.optBoolean("antivirtex"),
            antinsfw = f.optBoolean("antinsfw"),
            antibot = f.optBoolean("antibot"),
            antijudol = f.optString("antijudol", "off"),
            antijudolMode = f.optString("antijudolMode", "kick"),
            allowAdminCommands = f.optBoolean("allowAdminCommands", true),
            registered = f.optBoolean("registered")
        )
    }

    private fun parsePluginInfo(reply: JSONObject): PluginInfo? {
        val info = reply.optJSONObject("info") ?: return null
        val byCatObj = info.optJSONObject("byCategory")
        val byCat = buildMap {
            byCatObj?.keys()?.forEach { cat ->
                val arr = byCatObj.optJSONArray(cat) ?: return@forEach
                put(cat, List(arr.length()) { k -> arr.getString(k) })
            }
        }
        val conflicts = info.optJSONArray("conflicts")?.length() ?: 0
        val loadErrors = info.optJSONArray("loadErrors")?.length() ?: 0
        return PluginInfo(
            count = info.optInt("count"),
            byCategory = byCat,
            conflicts = conflicts,
            loadErrors = loadErrors
        )
    }

    private fun parseEnv(reply: JSONObject): List<EnvEntry> {
        val arr = reply.optJSONArray("entries") ?: return emptyList()
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            EnvEntry(
                key = o.optString("key"),
                value = o.optString("value"),
                secret = o.optBoolean("secret"),
                set = o.optBoolean("set")
            )
        }.filter { it.key.isNotBlank() }
    }

    private fun parseCatalog(reply: JSONObject): Map<String, SettingSpec> {
        val obj = reply.optJSONObject("catalog") ?: return emptyMap()
        return buildMap {
            obj.keys().forEach { key ->
                val o = obj.optJSONObject(key) ?: return@forEach
                val opts = o.optJSONArray("options")
                val options = if (opts == null) emptyList() else List(opts.length()) { opts.getString(it) }
                put(key, SettingSpec(
                    key = key,
                    label = o.optString("label", key),
                    type = o.optString("type", "text"),
                    options = options,
                    min = if (o.has("min")) o.optInt("min") else null,
                    max = if (o.has("max")) o.optInt("max") else null
                ))
            }
        }
    }

    private fun coerce(value: String): Any = when {
        value == "true" -> true
        value == "false" -> false
        value.toIntOrNull() != null -> value.toInt()
        else -> value
    }
}

/** Known VEA settings so the panel always shows a proper control (dropdown/switch/number). */
private val BUILTIN_SETTINGS_CATALOG: Map<String, SettingSpec> = listOf(
    SettingSpec("botMode", "Bot mode", "enum", listOf("public", "self", "private", "group", "reggroup")),
    SettingSpec("regMode", "Registration gate", "enum", listOf("open", "registered")),
    SettingSpec("silentLevel", "Silent level", "enum", listOf("off", "on", "super")),
    SettingSpec("silentMode", "Silent mode", "enum", listOf("off", "on", "super")),
    SettingSpec("whitelistEnabled", "Whitelist", "bool"),
    SettingSpec("selfMode", "Self mode", "bool"),
    SettingSpec("presenceSim", "Presence simulation", "bool"),
    SettingSpec("antivirtexdm", "Anti-virtex DM report", "bool"),
    SettingSpec("anticulik", "Anti-culik (auto leave)", "bool"),
    SettingSpec("autoSholat", "Auto sholat", "bool"),
    SettingSpec("logScope", "Log scope", "enum", listOf("registered", "public")),
    SettingSpec("rvoScope", "RVO scope", "enum", listOf("registered", "public")),
    SettingSpec("rvoAccess", "RVO access", "enum", listOf("owner", "admin", "public")),
    SettingSpec("rvoDelivery", "RVO delivery", "enum", listOf("default", "private")),
    SettingSpec("backupDelivery", "Backup delivery", "enum", listOf("whatsapp", "hosting")),
    SettingSpec("backupScope", "Backup scope", "enum", listOf("full", "source")),
    SettingSpec("altheora_simak_access", "SIMAK access", "enum", listOf("owner", "public")),
    SettingSpec("logRetentionDays", "Log retention (days)", "int", min = 1, max = 365),
    SettingSpec("quoteMaxChars", "Quote max chars", "int", min = 0, max = 200),
    SettingSpec("revokeMaxBytes", "Revoke max bytes", "int", min = 0, max = 52428800),
    SettingSpec("bulkDelayMin", "Bulk delay min (ms)", "int", min = 0, max = 60000),
    SettingSpec("bulkDelayMax", "Bulk delay max (ms)", "int", min = 0, max = 60000),
    SettingSpec("presenceDelayMin", "Presence delay min (ms)", "int", min = 0, max = 60000),
    SettingSpec("presenceDelayMax", "Presence delay max (ms)", "int", min = 0, max = 60000),
    SettingSpec("timezone", "Timezone", "text"),
    SettingSpec("defaultLogPanel", "Default log panel (jid)", "jid")
).associateBy { it.key }
