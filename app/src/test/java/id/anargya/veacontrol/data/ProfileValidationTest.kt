package id.anargya.veacontrol.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileValidationTest {
    private val validFingerprint = "SHA256:" + "A".repeat(43)

    private fun profile() = ServerProfile(
        id = "profile-1",
        displayName = "VEA VPS",
        host = "203.0.113.10",
        username = "operator"
    )

    @Test
    fun `valid profile has no error`() {
        assertNull(profile().validationError())
        assertNull(profile().copy(hostKeyFingerprint = validFingerprint).validationError())
    }

    @Test
    fun `port must be usable`() {
        assertNotNull(profile().copy(port = 0).validationError())
        assertNotNull(profile().copy(port = 65536).validationError())
        assertNull(profile().copy(port = 22).validationError())
    }

    @Test
    fun `host and username reject whitespace and control characters`() {
        assertNotNull(profile().copy(host = "bad host").validationError())
        assertNotNull(profile().copy(host = "host\n").validationError())
        assertNotNull(profile().copy(username = "").validationError())
        assertNotNull(profile().copy(username = "root name").validationError())
        assertNull(profile().copy(host = "vps.example.com").validationError())
    }

    @Test
    fun `socket path must be absolute`() {
        assertNotNull(profile().copy(console = ConsoleConfig(socketPath = "tmp/console.sock")).validationError())
        assertNotNull(profile().copy(console = ConsoleConfig(socketPath = "")).validationError())
        assertNull(profile().copy(console = ConsoleConfig(socketPath = "/tmp/console.sock")).validationError())
    }

    @Test
    fun `fingerprint requires OpenSSH sha256 format`() {
        assertNotNull(profile().copy(hostKeyFingerprint = "SHA256:short").validationError())
        assertNotNull(profile().copy(hostKeyFingerprint = "MD5:aa:bb:cc").validationError())
        assertNull(profile().copy(hostKeyFingerprint = validFingerprint).validationError())
    }

    @Test
    fun `log settings stay within safe bounds`() {
        assertNotNull(profile().copy(logs = TmuxConfig(captureLines = 0)).validationError())
        assertNotNull(profile().copy(logs = TmuxConfig(pollingIntervalSeconds = 1)).validationError())
        assertNull(profile().copy(logs = TmuxConfig(captureLines = 300, pollingIntervalSeconds = 3)).validationError())
    }

    @Test
    fun `validation reports first failure message`() {
        val message = profile().copy(displayName = " ").validationError()
        assertEquals("Enter a valid profile name.", message)
    }
}
