package id.anargya.veacontrol.core.ssh

data class SshConfig(
    val host: String,
    val port: Int = 22,
    val username: String,
    /** Password auth; empty when using key auth. */
    val password: String = "",
    /** PEM/OpenSSH private key text; empty when using password auth. */
    val privateKeyPem: String = "",
    /** Optional passphrase for the private key. */
    val keyPassphrase: String = "",
    val pinnedHostKeyFingerprint: String? = null,
    val connectTimeoutMillis: Int = 10_000,
    val readTimeoutMillis: Int = 15_000,
    val keepAliveIntervalSeconds: Int = 30
) {
    val usesKeyAuth: Boolean get() = privateKeyPem.isNotBlank()
}
