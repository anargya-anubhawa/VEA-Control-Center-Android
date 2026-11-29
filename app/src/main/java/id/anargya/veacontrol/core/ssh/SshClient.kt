package id.anargya.veacontrol.core.ssh

import id.anargya.veacontrol.data.ServerProfile

/** Credentials for one connection: a password, or a private key (+ optional passphrase). */
data class SshAuth(
    val password: String = "",
    val privateKeyPem: String = "",
    val keyPassphrase: String = ""
) {
    val usesKey: Boolean get() = privateKeyPem.isNotBlank()
}

/** Factory for SSH connections. Keeps the SSH library behind a replaceable interface. */
interface SshClient {
    fun open(profile: ServerProfile, password: String): SshConnection
    fun open(profile: ServerProfile, auth: SshAuth): SshConnection
}

data class SshProbeResult(
    val success: Boolean,
    val fingerprint: String?,
    val message: String
)

fun createSshClient(): SshClient {
    BouncyCastleSetup.ensureInstalled()
    return SshjClient()
}

internal class SshjClient : SshClient {
    override fun open(profile: ServerProfile, password: String): SshConnection =
        open(profile, SshAuth(password = password))

    override fun open(profile: ServerProfile, auth: SshAuth): SshConnection = SshjConnection(
        SshConfig(
            host = profile.host,
            port = profile.port,
            username = profile.username,
            password = auth.password,
            privateKeyPem = auth.privateKeyPem,
            keyPassphrase = auth.keyPassphrase,
            pinnedHostKeyFingerprint = profile.hostKeyFingerprint
        )
    )
}

/**
 * Performs a real SSH handshake and password authentication. On the first connection
 * ([ServerProfile.hostKeyFingerprint] empty) the call reports the observed fingerprint
 * so the UI can ask the user to confirm it. It never connects with an unconfirmed key.
 */
suspend fun SshClient.testConnection(profile: ServerProfile, password: String): SshProbeResult {
    val connection = open(profile, password)
    return try {
        connection.connect()
        connection.disconnect()
        SshProbeResult(true, profile.hostKeyFingerprint, "SSH connected and authenticated.")
    } catch (e: HostKeyNotPinnedException) {
        SshProbeResult(false, e.fingerprint, "Host key not confirmed yet. Fingerprint: ${e.fingerprint}")
    } catch (e: HostKeyMismatchException) {
        SshProbeResult(false, profile.hostKeyFingerprint, "Host key mismatch. Reconfirm the fingerprint.")
    } catch (e: Exception) {
        runCatching { connection.disconnect() }
        SshProbeResult(false, null, e.message ?: "SSH connection failed.")
    }
}
