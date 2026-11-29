package id.anargya.veacontrol.core.console

import id.anargya.veacontrol.core.ssh.ExecChannel
import id.anargya.veacontrol.core.ssh.SshConnection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayOutputStream

/** One decoded line from the VEA control socket. */
sealed interface VeaEvent {
    data class Hello(val bot: String, val version: String) : VeaEvent
    data class Log(val tag: String, val message: String) : VeaEvent
    data class Incoming(val from: String, val body: String, val fromMe: Boolean) : VeaEvent
    data class BroadcastProgress(val jid: String, val ok: Boolean, val sent: Int, val failed: Int) : VeaEvent
    data class Reply(val id: Int, val payload: JSONObject) : VeaEvent
}

data class VeaStatus(
    val connected: Boolean,
    val bot: String,
    val uptimeMs: Long,
    val pingMs: Long?,
    val memoryBytes: Long,
    val groups: Int
)

data class VeaTarget(val jid: String, val name: String, val alias: String?, val registered: Boolean)

/**
 * VEA control console over its newline-delimited JSON RPC socket.
 *
 * SSH exec cannot open a Unix socket itself, so a tiny inline Node bridge (`node -e`) is
 * used. It is fixed code supplied by the app, and the socket path is passed as an argv —
 * never interpolated into a shell string. On Android this same [VeaJsonCodec] logic is
 * shared with unit tests.
 */
class VeaJsonConsole(
    private val connection: SshConnection,
    private val socketPath: String,
    private val remoteNode: String = "node",
    /** When false, the connection is shared (SessionManager) and must not be torn down. */
    private val ownsConnection: Boolean = true
) : InteractiveConsole {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<ConsoleState>(ConsoleState.Idle)
    override val state: Flow<ConsoleState> = _state.asStateFlow()
    /** JSON consoles emit no byte stream; all data comes through [eventStream]. */
    override val output: Flow<ByteArray> = kotlinx.coroutines.flow.emptyFlow()
    private val events = Channel<VeaEvent>(capacity = 256)
    private var channel: ExecChannel? = null
    private var seq = 0
    private val pending = mutableMapOf<Int, kotlinx.coroutines.CompletableDeferred<JSONObject>>()

    /** True once the bridge handshake completed (safe to send RPCs). */
    fun isConnected(): Boolean = _state.value is ConsoleState.Connected

    fun eventStream(): Flow<VeaEvent> = kotlinx.coroutines.flow.flow {
        for (event in events) emit(event)
    }

    val launchCommand: String
        get() = "$remoteNode -e ${VeaJsonCodec.quote(BRIDGE_SCRIPT)} ${VeaJsonCodec.quote(socketPath)}"

    override suspend fun connect() {
        if (_state.value is ConsoleState.Connecting || _state.value is ConsoleState.Connected) return
        _state.value = ConsoleState.Connecting
        scope.launch {
            try {
                connection.connect()
                val exec = connection.openExec(launchCommand)
                channel = exec
                val ready = VeaJsonCodec.readFirstLine(exec, READY_HANDSHAKE)
                if (!ready) {
                    _state.value = ConsoleState.Failed(
                        exec.errors().ifBlank { "Bot control socket did not accept the connection." }
                    )
                    closeChannel()
                    return@launch
                }
                _state.value = ConsoleState.Connected
                pump(exec)
            } catch (error: Exception) {
                _state.value = ConsoleState.Failed(error.message ?: "Console connection failed.")
                closeChannel()
            }
        }
    }

    private suspend fun pump(exec: ExecChannel) {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val chunk = exec.read() ?: break
            buffer.write(chunk)
            while (true) {
                val line = VeaJsonCodec.takeLine(buffer) ?: break
                val event = VeaJsonCodec.decode(line) ?: continue
                if (event is VeaEvent.Reply) {
                    pending.remove(event.id)?.complete(event.payload)
                } else {
                    events.trySend(event)
                }
            }
        }
        if (_state.value is ConsoleState.Connected) {
            _state.value = ConsoleState.Failed(exec.errors().ifBlank { "Bot control socket closed." })
        }
        closeChannel()
        pending.values.forEach { it.cancel() }
        pending.clear()
    }

    suspend fun call(type: String, payload: JSONObject = JSONObject()): Result<JSONObject> = runCatching {
        val exec = channel ?: error("Console is not connected.")
        val id = ++seq
        val deferred = kotlinx.coroutines.CompletableDeferred<JSONObject>()
        pending[id] = deferred
        val request = JSONObject().put("id", id).put("type", type)
        payload.keys().forEach { key -> request.put(key, payload.get(key)) }
        exec.write((request.toString() + "\n").toByteArray(Charsets.UTF_8))
        withTimeoutOrNull(RPC_TIMEOUT_MS) { deferred.await() }
            ?.also { if (it.optBoolean("ok", true).not()) error(it.optString("error", "request failed")) }
            ?: error("$type timed out")
    }

    /** Round-trip latency to the bot via its `ping` RPC, or null on failure. */
    suspend fun ping(): Long? {
        val start = System.currentTimeMillis()
        return call("ping").getOrNull()?.let { System.currentTimeMillis() - start }
    }

    suspend fun status(): Result<VeaStatus> =
        call("status").map { VeaJsonCodec.status(it) }

    suspend fun targets(): Result<List<VeaTarget>> =
        call("targets").map { VeaJsonCodec.targets(it) }

    suspend fun sendMessage(jid: String, text: String): Result<Unit> =
        call("send", JSONObject().put("jid", jid).put("text", text)).map { }

    suspend fun broadcast(text: String, jids: List<String> = emptyList()): Result<JSONObject> =
        call("broadcast", JSONObject().put("text", text).apply {
            if (jids.isNotEmpty()) put("jids", org.json.JSONArray(jids))
        })

    suspend fun watch(jid: String) {
        call("watch", JSONObject().put("jid", jid))
    }

    suspend fun restartBot(): Result<Unit> = call("restart").map { }

    suspend fun stopBot(): Result<Unit> = call("shutdown").map { }

    /** Evaluates a JS expression inside the running bot (requires the bot's `eval` handler). */
    suspend fun evalJs(code: String): Result<JSONObject> =
        call("eval", JSONObject().put("code", code))

    // ── media / presence ──────────────────────────────────────────────
    suspend fun sendMedia(
        jid: String,
        base64: String?,
        url: String?,
        mediaType: String,
        caption: String
    ): Result<Unit> = call("media", JSONObject().put("jid", jid).put("caption", caption).apply {
        base64?.let { put("base64", it) }
        url?.let { put("url", it) }
        put("mediaType", mediaType)
    }).map { }

    suspend fun presence(state: String, jid: String? = null): Result<Unit> =
        call("presence", JSONObject().put("state", state).apply { jid?.let { put("jid", it) } }).map { }

    // ── groups ────────────────────────────────────────────────────────
    suspend fun groupList(): Result<JSONObject> = call("group-list")
    suspend fun groupInfo(jid: String): Result<JSONObject> =
        call("group-info", JSONObject().put("jid", jid))
    suspend fun groupAlias(jid: String, alias: String): Result<JSONObject> =
        call("group-alias", JSONObject().put("jid", jid).put("alias", alias))
    suspend fun groupRename(jid: String, name: String): Result<JSONObject> =
        call("group-rename", JSONObject().put("jid", jid).put("name", name))
    suspend fun groupDescription(jid: String, description: String): Result<JSONObject> =
        call("group-description", JSONObject().put("jid", jid).put("description", description))
    suspend fun groupInvite(jid: String, revoke: Boolean = false): Result<JSONObject> =
        call("group-invite", JSONObject().put("jid", jid).put("revoke", revoke))
    suspend fun groupAdd(jid: String, numbers: List<String>): Result<JSONObject> =
        call("group-add", JSONObject().put("jid", jid).put("numbers", org.json.JSONArray(numbers)))
    suspend fun groupRemove(jid: String, numbers: List<String>): Result<JSONObject> =
        call("group-remove", JSONObject().put("jid", jid).put("numbers", org.json.JSONArray(numbers)))
    suspend fun groupPromote(jid: String, numbers: List<String>): Result<JSONObject> =
        call("group-promote", JSONObject().put("jid", jid).put("numbers", org.json.JSONArray(numbers)))
    suspend fun groupDemote(jid: String, numbers: List<String>): Result<JSONObject> =
        call("group-demote", JSONObject().put("jid", jid).put("numbers", org.json.JSONArray(numbers)))
    suspend fun groupAnnounce(jid: String, allow: Boolean): Result<JSONObject> =
        call("group-announce", JSONObject().put("jid", jid).put("allow", allow))
    suspend fun groupSettings(jid: String, locked: Boolean?, approval: Boolean?): Result<JSONObject> =
        call("group-settings", JSONObject().put("jid", jid).apply {
            locked?.let { put("locked", it) }
            approval?.let { put("approval", it) }
        })
    suspend fun groupLeave(jid: String): Result<JSONObject> =
        call("group-leave", JSONObject().put("jid", jid))

    // ── owner / access ────────────────────────────────────────────────
    suspend fun ownerList(): Result<JSONObject> = call("owner-list")
    suspend fun ownerAdd(number: String): Result<JSONObject> =
        call("owner-add", JSONObject().put("number", number))
    suspend fun ownerRemove(number: String): Result<JSONObject> =
        call("owner-remove", JSONObject().put("number", number))
    suspend fun accessGet(): Result<JSONObject> = call("access-get")
    suspend fun accessSet(
        whitelistEnabled: Boolean? = null,
        registrationMode: String? = null,
        addWhitelist: String? = null,
        removeWhitelist: String? = null
    ): Result<JSONObject> = call("access-set", JSONObject().apply {
        whitelistEnabled?.let { put("whitelistEnabled", it) }
        registrationMode?.let { put("registrationMode", it) }
        addWhitelist?.let { put("addWhitelist", it) }
        removeWhitelist?.let { put("removeWhitelist", it) }
    })

    // ── settings ──────────────────────────────────────────────────────
    suspend fun settingsGet(): Result<JSONObject> = call("settings-get")
    suspend fun settingsSet(settings: JSONObject): Result<JSONObject> =
        call("settings-set", JSONObject().put("settings", settings))

    // ── scheduler ─────────────────────────────────────────────────────
    suspend fun scheduleList(jid: String? = null): Result<JSONObject> =
        call("schedule-list", JSONObject().apply { jid?.let { put("jid", it) } })
    suspend fun scheduleAdd(
        jid: String?,
        content: String,
        sendTime: String,
        recurrence: String,
        recurrenceValue: String? = null,
        global: Boolean = false
    ): Result<JSONObject> = call("schedule-add", JSONObject().apply {
        jid?.let { put("jid", it) }
        if (global) put("global", true)
        put("content", content)
        put("sendTime", sendTime)
        put("recurrence", recurrence)
        recurrenceValue?.let { put("recurrenceValue", it) }
    })
    suspend fun scheduleDelete(id: String): Result<JSONObject> =
        call("schedule-delete", JSONObject().put("id", id))

    // ── stats / system / session ──────────────────────────────────────
    suspend fun stats(): Result<JSONObject> = call("stats")
    suspend fun systemInfo(): Result<JSONObject> = call("system-info")
    suspend fun sessionInfo(): Result<JSONObject> = call("session-info")
    suspend fun sessionLogout(): Result<JSONObject> = call("session-logout")

    // ── per-group toggles (security + data) ──────────────────────────
    suspend fun groupFlags(jid: String): Result<JSONObject> =
        call("group-flags", JSONObject().put("jid", jid))
    suspend fun groupSetFlags(jid: String, flags: JSONObject): Result<JSONObject> =
        call("group-set-flags", JSONObject().put("jid", jid).put("flags", flags))

    // ── blacklist / notes / filters ──────────────────────────────────
    suspend fun blacklistList(jid: String?): Result<JSONObject> =
        call("blacklist-list", scopeBody(jid))
    suspend fun blacklistAdd(jid: String?, entry: String): Result<JSONObject> =
        call("blacklist-add", scopeBody(jid).put("entry", entry))
    suspend fun blacklistRemove(jid: String?, entry: String): Result<JSONObject> =
        call("blacklist-remove", scopeBody(jid).put("entry", entry))

    suspend fun noteList(jid: String?): Result<JSONObject> = call("note-list", scopeBody(jid))
    suspend fun noteAdd(jid: String?, name: String, content: String): Result<JSONObject> =
        call("note-add", scopeBody(jid).put("name", name).put("content", content))
    suspend fun noteDelete(jid: String?, name: String): Result<JSONObject> =
        call("note-delete", scopeBody(jid).put("name", name))

    suspend fun filterList(jid: String?): Result<JSONObject> = call("filter-list", scopeBody(jid))
    suspend fun filterAdd(jid: String?, trigger: String, content: String): Result<JSONObject> =
        call("filter-add", scopeBody(jid).put("trigger", trigger).put("content", content))
    suspend fun filterDelete(jid: String?, trigger: String): Result<JSONObject> =
        call("filter-delete", scopeBody(jid).put("trigger", trigger))

    // ── registry ─────────────────────────────────────────────────────
    suspend fun regList(): Result<JSONObject> = call("reg-list")
    suspend fun regRegister(jid: String, name: String): Result<JSONObject> =
        call("reg-register", JSONObject().put("jid", jid).put("name", name))
    suspend fun regUnregister(jid: String): Result<JSONObject> =
        call("reg-unregister", JSONObject().put("jid", jid))

    /** Sets how a registered group is used: normal | management | log. */
    suspend fun regSetRole(jid: String, role: String): Result<JSONObject> =
        call("reg-set-role", JSONObject().put("jid", jid).put("role", role))

    /** Resolves a JID, bare group id or chat.whatsapp.com invite link to a group JID. */
    suspend fun regResolve(input: String): Result<JSONObject> =
        call("reg-resolve", JSONObject().put("link", input))

    // ── federation ───────────────────────────────────────────────────
    suspend fun fedList(): Result<JSONObject> = call("fed-list")
    suspend fun fedCreate(name: String, id: String?): Result<JSONObject> =
        call("fed-create", JSONObject().put("name", name).apply { id?.let { put("id", it) } })
    suspend fun fedJoin(id: String, jid: String): Result<JSONObject> =
        call("fed-join", JSONObject().put("id", id).put("jid", jid))
    suspend fun fedLeave(id: String, jid: String): Result<JSONObject> =
        call("fed-leave", JSONObject().put("id", id).put("jid", jid))

    // ── scopes (link) ────────────────────────────────────────────────
    suspend fun scopeList(feature: String?): Result<JSONObject> =
        call("scope-list", JSONObject().apply { feature?.let { put("feature", it) } })
    suspend fun scopeCreate(feature: String, groups: List<String>): Result<JSONObject> =
        call("scope-create", JSONObject().put("feature", feature).put("groups", org.json.JSONArray(groups)))

    // ── banned ───────────────────────────────────────────────────────
    suspend fun bannedList(): Result<JSONObject> = call("banned-list")
    suspend fun bannedAdd(number: String): Result<JSONObject> =
        call("banned-add", JSONObject().put("number", number))
    suspend fun bannedRemove(number: String): Result<JSONObject> =
        call("banned-remove", JSONObject().put("number", number))

    // ── moderation log / plugins / update ────────────────────────────
    suspend fun eventLogs(limit: Int = 50): Result<JSONObject> =
        call("event-logs", JSONObject().put("limit", limit))
    suspend fun pluginInfo(): Result<JSONObject> = call("plugin-info")
    suspend fun updateCheck(ref: String? = null): Result<JSONObject> =
        call("update-check", JSONObject().apply { ref?.let { put("ref", it) } })

    // ── .env editor + settings catalog ───────────────────────────────
    suspend fun envList(): Result<JSONObject> = call("env-list")
    suspend fun envSet(values: JSONObject): Result<JSONObject> =
        call("env-set", JSONObject().put("values", values))
    suspend fun settingsOptions(): Result<JSONObject> = call("settings-options")

    private fun scopeBody(jid: String?): JSONObject =
        JSONObject().apply { jid?.let { put("jid", it) } }

    override suspend fun sendInput(bytes: ByteArray) {
        // Raw bytes are meaningless to the JSON protocol; the UI uses the typed helpers.
    }

    override suspend fun disconnect() {
        closeChannel()
        events.close()
        _state.value = ConsoleState.Idle
        scope.cancel()
        if (ownsConnection) withContext(Dispatchers.IO) { runCatching { connection.disconnect() } }
    }

    private suspend fun closeChannel() {
        channel?.close()
        channel = null
    }

    companion object {
        /** The bridge prints this line once the socket is connected and events will stream. */
        const val READY_HANDSHAKE = "{\"event\":\"bridge-ready\"}"
        private const val RPC_TIMEOUT_MS = 15_000L

        /**
         * Fixed bridge: connect to the Unix socket, request `/status`-style behaviour is NOT
         * assumed — it simply proxies newline-delimited bytes both ways and announces
         * readiness on stdout. The socket path comes from argv[1].
         */
        private val BRIDGE_SCRIPT = """
            const net=require("net");
            const p=process.argv[1];
            const s=net.createConnection(p);
            s.on("connect",()=>{process.stdout.write("{\"event\":\"bridge-ready\"}\n");process.stdin.pipe(s,{end:false});s.pipe(process.stdout,{end:false});});
            s.on("error",(e)=>{process.stderr.write("bridge: "+e.message+"\n");process.exit(1);});
            s.on("close",()=>process.exit(0));
            process.stdin.on("end",()=>s.end());
            process.on("SIGTERM",()=>process.exit(0));
        """.trimIndent()
    }
}

/** Pure encode/decode helpers for the VEA control protocol (unit-tested). */
object VeaJsonCodec {
    /** Takes the next complete newline-terminated line from [buffer], or null if incomplete. */
    fun takeLine(buffer: ByteArrayOutputStream): String? {
        val bytes = buffer.toByteArray()
        val newline = bytes.indexOf('\n'.code.toByte())
        if (newline < 0) return null
        val line = String(bytes, 0, newline, Charsets.UTF_8)
        buffer.reset()
        if (newline + 1 < bytes.size) buffer.write(bytes, newline + 1, bytes.size - newline - 1)
        return line
    }

    fun decode(line: String): VeaEvent? {
        val trimmed = line.trim()
        if (trimmed.isEmpty()) return null
        val json = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
        if (json.has("event")) {
            return when (json.optString("event")) {
                "hello" -> VeaEvent.Hello(json.optString("bot", "VEA"), json.optString("version", "?"))
                "log" -> json.optJSONObject("entry")?.let {
                    VeaEvent.Log(it.optString("tag", "LOG"), it.optString("message", ""))
                }
                "incoming" -> json.optJSONObject("message")?.let {
                    VeaEvent.Incoming(
                        from = it.optString("pushName", it.optString("sender", "unknown")),
                        body = it.optString("body", ""),
                        fromMe = it.optBoolean("fromMe", false)
                    )
                }
                "broadcast-progress" -> VeaEvent.BroadcastProgress(
                    jid = json.optString("jid"),
                    ok = json.optBoolean("ok"),
                    sent = json.optInt("sent"),
                    failed = json.optInt("failed")
                )
                else -> null
            }
        }
        if (json.has("id")) {
            return VeaEvent.Reply(json.getInt("id"), json)
        }
        return null
    }

    fun status(reply: JSONObject): VeaStatus {
        val s = reply.optJSONObject("status") ?: JSONObject()
        return VeaStatus(
            connected = s.optBoolean("connected"),
            bot = s.optString("bot", "VEA"),
            uptimeMs = s.optLong("uptime"),
            pingMs = if (s.isNull("ping")) null else s.optLong("ping"),
            memoryBytes = s.optLong("memory"),
            groups = s.optInt("groups")
        )
    }

    fun targets(reply: JSONObject): List<VeaTarget> {
        val array = reply.optJSONArray("targets") ?: return emptyList()
        return List(array.length()) { index ->
            val item = array.getJSONObject(index)
            VeaTarget(
                jid = item.optString("jid"),
                name = item.optString("name", item.optString("jid")),
                alias = item.optString("alias").takeIf { it.isNotBlank() && it != "null" },
                registered = item.optBoolean("registered")
            )
        }
    }

    /** Reads and discards lines until [expected] (a JSON event line) appears. */
    suspend fun readFirstLine(exec: ExecChannel, expected: String): Boolean {
        val buffer = ByteArrayOutputStream()
        while (true) {
            val chunk = exec.read() ?: return false
            buffer.write(chunk)
            val line = takeLine(buffer) ?: continue
            if (line.trim() == expected) return true
        }
    }

    fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"
}
