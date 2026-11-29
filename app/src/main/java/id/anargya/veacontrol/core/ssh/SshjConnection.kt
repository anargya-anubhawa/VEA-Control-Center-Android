package id.anargya.veacontrol.core.ssh

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import id.anargya.veacontrol.core.security.redactAll
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.connection.channel.direct.Session
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.UserAuthException
import java.security.PublicKey

/**
 * SSHJ-backed transport. Only [SshClient] implementations touch this class, so the
 * UI and domain layers stay independent of the SSH library.
 */
internal class SshjConnection(
    private val config: SshConfig,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : SshConnection {
    private val _state = MutableStateFlow<SshState>(SshState.Disconnected)
    override val state: StateFlow<SshState> = _state.asStateFlow()

    private var client: SSHClient? = null

    override suspend fun connect() = withContext(ioDispatcher) {
        if (client != null) return@withContext
        BouncyCastleSetup.ensureInstalled()
        val observedFingerprint = arrayOfNulls<String>(1)
        val ssh = SSHClient()
        _state.value = SshState.Connecting
        try {
            ssh.addHostKeyVerifier(object : HostKeyVerifier {
                override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
                    observedFingerprint[0] = key.sha256Fingerprint()
                    return true
                }

                override fun findExistingAlgorithms(hostname: String, port: Int): List<String> = emptyList()
            })
            ssh.connectTimeout = config.connectTimeoutMillis
            ssh.timeout = config.readTimeoutMillis
            ssh.connect(config.host, config.port)

            val pinned = config.pinnedHostKeyFingerprint
            val observed = observedFingerprint[0]
            if (pinned == null) {
                _state.value = SshState.HostKeyConfirmationRequired
                throw HostKeyNotPinnedException(observed ?: "unknown")
            }
            if (observed == null || !pinned.toFingerprintBytes().contentEquals(observed.toFingerprintBytes())) {
                _state.value = SshState.Failed("Host key mismatch. Reconfirm the fingerprint before connecting.")
                throw HostKeyMismatchException()
            }

            _state.value = SshState.Authenticating
            try {
                if (config.usesKeyAuth) {
                    // Load the PEM/OpenSSH key; passphrase empty when the key is unencrypted.
                    val provider = if (config.keyPassphrase.isBlank()) {
                        ssh.loadKeys(config.privateKeyPem)
                    } else {
                        ssh.loadKeys(config.privateKeyPem, config.keyPassphrase)
                    }
                    ssh.authPublickey(config.username, provider)
                } else {
                    ssh.authPassword(config.username, config.password.toCharArray())
                }
            } catch (e: UserAuthException) {
                _state.value = SshState.Failed("Authentication failed. Check your credentials.")
                throw e
            }
            ssh.connection.keepAlive.keepAliveInterval = config.keepAliveIntervalSeconds
            client = ssh
            _state.value = SshState.Connected
        } catch (e: Exception) {
            runCatching { ssh.close() }
            if (_state.value !is SshState.Failed && _state.value !is SshState.HostKeyConfirmationRequired) {
                _state.value = SshState.Failed(
                    redactAll(e.message ?: "SSH connection failed.", config.password, config.keyPassphrase)
                )
            }
            throw e
        }
    }

    override suspend fun openExec(command: String): ExecChannel = withContext(ioDispatcher) {
        val ssh = client ?: throw IllegalStateException("SSH is not connected.")
        val session = ssh.startSession()
        val cmd = session.exec(command)
        SshjExecChannel(session, cmd)
    }

    override suspend fun openShell(term: String, cols: Int, rows: Int): ShellChannel = withContext(ioDispatcher) {
        val ssh = client ?: throw IllegalStateException("SSH is not connected.")
        val session = ssh.startSession()
        session.allocatePTY(term, cols, rows, 0, 0, emptyMap())
        val shell = session.startShell()
        SshjShellChannel(session, shell)
    }

    override suspend fun disconnect() = withContext(ioDispatcher) {
        val ssh = client
        client = null
        if (ssh != null) {
            runCatching { ssh.disconnect() }
            runCatching { ssh.close() }
        }
        _state.value = SshState.Disconnected
    }
}

/**
 * One interactive PTY shell. Bytes flow both directions unmodified, so a full-screen
 * TUI (htop, vim, tmux attach) renders exactly as it would over a normal ssh session.
 */
private class SshjShellChannel(
    private val session: Session,
    private val shell: Session.Shell
) : ShellChannel {
    private val input = shell.inputStream
    private val output = shell.outputStream

    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        output.write(bytes)
        output.flush()
    }

    override suspend fun read(bufferSize: Int): ByteArray? = withContext(Dispatchers.IO) {
        val buffer = ByteArray(bufferSize)
        val read = input.read(buffer)
        if (read < 0) null else buffer.copyOf(read)
    }

    override suspend fun resize(cols: Int, rows: Int) {
        withContext(Dispatchers.IO) {
            runCatching { shell.changeWindowDimensions(cols, rows, 0, 0) }
        }
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            runCatching { shell.close() }
            runCatching { session.close() }
        }
    }
}

/**
 * One raw SSH exec channel. Streams are read/written in chunks without line parsing so
 * console payload bytes reach the remote socket untouched.
 */
private class SshjExecChannel(
    private val session: Session,
    private val command: Session.Command
) : ExecChannel {
    private val input = command.inputStream
    private val output = command.outputStream
    private val errorInput = command.errorStream

    override suspend fun write(bytes: ByteArray) = withContext(Dispatchers.IO) {
        output.write(bytes)
        output.flush()
    }

    override suspend fun read(bufferSize: Int): ByteArray? = withContext(Dispatchers.IO) {
        val buffer = ByteArray(bufferSize)
        val read = input.read(buffer)
        if (read < 0) null else buffer.copyOf(read)
    }

    override suspend fun errors(): String = withContext(Dispatchers.IO) {
        runCatching {
            if (errorInput.available() > 0) errorInput.readBytes().toString(Charsets.UTF_8).trim() else ""
        }.getOrDefault("")
    }

    override suspend fun exitStatusOrNull(): Int? = withContext(Dispatchers.IO) {
        runCatching { command.exitStatus }.getOrNull()
    }

    override suspend fun close() {
        withContext(Dispatchers.IO) {
            runCatching { command.close() }
            runCatching { session.close() }
        }
    }
}
