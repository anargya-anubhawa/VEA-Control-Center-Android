package id.anargya.veacontrol.core.ssh

import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream

/** Reads an exec channel to EOF (bounded), returning stdout, stderr and exit status. */
internal suspend fun ExecChannel.collect(
    limitBytes: Int = 2 * 1024 * 1024,
    timeoutMs: Long = 20_000
): Triple<String, String, Int?> {
    val out = ByteArrayOutputStream()
    withTimeoutOrNull(timeoutMs) {
        while (out.size() < limitBytes) {
            val chunk = read() ?: break
            out.write(chunk)
        }
    }
    val stdout = out.toString(Charsets.UTF_8.name())
    val stderr = errors()
    val exit = exitStatusOrNull()
    return Triple(stdout, stderr, exit)
}
