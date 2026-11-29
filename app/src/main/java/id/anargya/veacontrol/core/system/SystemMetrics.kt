package id.anargya.veacontrol.core.system

/** Raw server metrics. Any value that could not be read stays null — never simulated. */
data class SystemMetrics(
    val hostname: String?,
    val osPretty: String?,
    val kernel: String?,
    val uptimeSeconds: Long?,
    val cores: Int?,
    val loadAverage: Float?,
    val cpuPercent: Float?,
    val memTotalKb: Long?,
    val memAvailableKb: Long?,
    val diskTotalKb: Long?,
    val diskUsedKb: Long?,
    val ipAddresses: List<String> = emptyList()
) {
    val memUsedPercent: Float?
        get() {
            val total = memTotalKb ?: return null
            val available = memAvailableKb ?: return null
            if (total <= 0) return null
            return ((total - available).toFloat() / total * 100f)
        }

    val diskUsedPercent: Float?
        get() {
            val total = diskTotalKb ?: return null
            val used = diskUsedKb ?: return null
            if (total <= 0) return null
            return (used.toFloat() / total * 100f)
        }
}

/**
 * One fixed, read-only command that prints a machine-readable block. Kept allowlisted and
 * free of user input so nothing here can be influenced by profile fields.
 */
object SystemProbe {
    const val MARK = "VEA-METRICS-END"

    val command: String = listOf(
        "echo '##host'; hostname 2>/dev/null",
        "echo '##os'; (cat /etc/os-release 2>/dev/null | sed -n 's/^PRETTY_NAME=//p')",
        "echo '##kernel'; uname -r 2>/dev/null",
        "echo '##uptime'; cat /proc/uptime 2>/dev/null",
        "echo '##cores'; nproc 2>/dev/null",
        "echo '##load'; cat /proc/loadavg 2>/dev/null",
        "echo '##stat1'; head -1 /proc/stat 2>/dev/null",
        "sleep 1",
        "echo '##stat2'; head -1 /proc/stat 2>/dev/null",
        "echo '##mem'; grep -E '^(MemTotal|MemAvailable):' /proc/meminfo 2>/dev/null",
        "echo '##disk'; df -kP / 2>/dev/null | tail -1",
        "echo '##ip'; (hostname -I 2>/dev/null || hostname -i 2>/dev/null)",
        "echo '$MARK'"
    ).joinToString("; ")

    /** Parses the delimited probe output. Missing sections yield nulls, not zeroes. */
    fun parse(output: String): SystemMetrics {
        val sections = mutableMapOf<String, MutableList<String>>()
        var current = ""
        output.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.startsWith("##")) {
                current = trimmed.removePrefix("##")
                sections.getOrPut(current) { mutableListOf() }
            } else if (current.isNotEmpty() && trimmed != MARK) {
                sections[current]?.add(trimmed)
            }
        }
        fun first(key: String): String? = sections[key]?.firstOrNull { it.isNotBlank() }

        val stat1 = first("stat1")?.trim()?.split(Regex("\\s+"))?.drop(1)?.mapNotNull(String::toLongOrNull)
        val stat2 = first("stat2")?.trim()?.split(Regex("\\s+"))?.drop(1)?.mapNotNull(String::toLongOrNull)
        val cpuPercent = cpuUsage(stat1, stat2)

        val memLines = sections["mem"].orEmpty()
        val memTotal = memLines.firstOrNull { it.startsWith("MemTotal") }?.filter(Char::isDigit)?.toLongOrNull()
        val memAvailable = memLines.firstOrNull { it.startsWith("MemAvailable") }?.filter(Char::isDigit)?.toLongOrNull()

        val disk = first("disk")?.split(Regex("\\s+"))
        val diskTotal = disk?.takeIf { it.size >= 4 }?.get(1)?.toLongOrNull()
        val diskUsed = disk?.takeIf { it.size >= 4 }?.get(2)?.toLongOrNull()

        val uptimeRaw = first("uptime")?.split(" ")?.firstOrNull()?.toDoubleOrNull()

        return SystemMetrics(
            hostname = first("host"),
            osPretty = first("os")?.trim('"'),
            kernel = first("kernel"),
            uptimeSeconds = uptimeRaw?.toLong(),
            cores = first("cores")?.toIntOrNull(),
            loadAverage = first("load")?.split(" ")?.firstOrNull()?.toFloatOrNull(),
            cpuPercent = cpuPercent,
            memTotalKb = memTotal,
            memAvailableKb = memAvailable,
            diskTotalKb = diskTotal,
            diskUsedKb = diskUsed,
            ipAddresses = sections["ip"]?.flatMap { it.split(" ") }?.filter { it.isNotBlank() } ?: emptyList()
        )
    }

    /** /proc/stat deltas: idle+iowait over total. Requires two samples. */
    internal fun cpuUsage(first: List<Long>?, second: List<Long>?): Float? {
        if (first == null || second == null) return null
        if (first.size < 4 || second.size < 4 || first.size != second.size) return null
        val deltas = first.indices.map { (second[it] - first[it]).coerceAtLeast(0) }
        val total = deltas.sum()
        if (total <= 0) return null
        val idle = deltas[3] + (deltas.getOrNull(4) ?: 0)
        return ((total - idle).toFloat() / total * 100f).coerceIn(0f, 100f)
    }
}
