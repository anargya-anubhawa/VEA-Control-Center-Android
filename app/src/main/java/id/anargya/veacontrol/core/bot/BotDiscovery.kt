package id.anargya.veacontrol.core.bot

import id.anargya.veacontrol.core.ssh.SshConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One discovered bot endpoint candidate. */
data class BotCandidate(
    val socketPath: String,
    val evidences: List<String>,
    val score: Int
) {
    val label: String get() = socketPath
}

/**
 * Read-only bot discovery over SSH (PRD v2 §3.5). Collects candidate Unix sockets and
 * process hints, scores them, and returns ordered candidates for the user to confirm.
 *
 * All remote commands are fixed and read-only; no payload is executed. Output parsing is a
 * pure function ([parse]) so it can be unit-tested with real fixtures.
 */
object BotDiscovery {
    /** Fixed, read-only probe: list sockets, vea/node processes, tmux sessions, CONSOLE_PIPE. */
    const val PROBE_COMMAND =
        "echo '##socks'; ls -1 /tmp/*.sock /run/*.sock 2>/dev/null; " +
            "echo '##procs'; ps -eo args 2>/dev/null | grep -E 'node|vea' | grep -v grep; " +
            "echo '##tmux'; tmux ls 2>/dev/null; " +
            "echo '##env'; (tr '\\0' '\\n' < /proc/\$(pgrep -f 'node|vea' | head -n1)/environ 2>/dev/null | grep CONSOLE_PIPE)"

    private val SOCKET_PRIORITY = listOf("vea-console", "gx-id-console", "console")

    fun parse(raw: String): List<BotCandidate> {
        val sections = parseSections(raw)
        val sockets = sections["socks"].orEmpty()
            .filter { it.endsWith(".sock") && it.startsWith("/") }
        val envPaths = sections["env"].orEmpty()
            .mapNotNull { line -> line.substringAfter("CONSOLE_PIPE=", "").ifBlank { null } }
        val hasVeaProcess = sections["procs"].orEmpty().any { it.contains("node", true) || it.contains("vea", true) }
        val hasTmux = sections["tmux"].orEmpty().isNotEmpty()

        val paths = (sockets + envPaths).distinct()
        return paths.map { path ->
            val evidences = mutableListOf<String>()
            var score = 10
            if (envPaths.contains(path)) { evidences.add("CONSOLE_PIPE di environment proses"); score += 40 }
            val rank = SOCKET_PRIORITY.indexOfFirst { path.contains(it, true) }
            if (rank >= 0) { evidences.add("nama socket dikenali (${SOCKET_PRIORITY[rank]})"); score += 30 - rank * 5 }
            if (hasVeaProcess) { evidences.add("proses node/vea berjalan"); score += 10 }
            if (hasTmux) { evidences.add("sesi tmux aktif"); score += 5 }
            evidences.add("socket: $path")
            BotCandidate(path, evidences, score)
        }.sortedByDescending { it.score }
    }

    private fun parseSections(raw: String): Map<String, List<String>> {
        val result = LinkedHashMap<String, MutableList<String>>()
        var current: MutableList<String>? = null
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("##")) {
                current = result.getOrPut(trimmed.removePrefix("##")) { mutableListOf() }
            } else if (trimmed.isNotEmpty()) {
                current?.add(trimmed)
            }
        }
        return result
    }

    /** Runs the probe over an already-connected SSH channel set. */
    suspend fun discover(connection: SshConnection): List<BotCandidate> = withContext(Dispatchers.IO) {
        val channel = connection.openExec(PROBE_COMMAND)
        try {
            val out = StringBuilder()
            while (true) {
                val chunk = channel.read() ?: break
                out.append(chunk.toString(Charsets.UTF_8))
                if (out.length > 256 * 1024) break
            }
            parse(out.toString())
        } finally {
            channel.close()
        }
    }
}
