package id.anargya.veacontrol.core.system

import id.anargya.veacontrol.core.ssh.SshConnection
import id.anargya.veacontrol.core.ssh.collect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Runs [SystemProbe] over one SSH connection; results are always real or null. */
class SystemProbeRepository(private val connection: SshConnection) {
    suspend fun probe(): Result<SystemMetrics> = withContext(Dispatchers.IO) {
        runCatching {
            connection.connect()
            val channel = connection.openExec(SystemProbe.command)
            try {
                val (stdout, stderr, _) = channel.collect()
                if (stdout.isBlank()) {
                    error(stderr.ifBlank { "No metrics returned by the server." })
                }
                SystemProbe.parse(stdout)
            } finally {
                channel.close()
            }
        }
    }
}
