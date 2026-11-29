package id.anargya.veacontrol.core.ssh

import id.anargya.veacontrol.data.ServerProfile
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class HostKeyPinningTest {
    private val key1 = ByteArray(32) { it.toByte() }
    private val key2 = ByteArray(32) { (it + 1).toByte() }

    private fun fingerprint(bytes: ByteArray) =
        "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(bytes)

    private fun profile(pin: String?) = ServerProfile(
        id = "p",
        displayName = "Server",
        host = "example.com",
        username = "user",
        hostKeyFingerprint = pin
    )

    @Test
    fun `pinned key matches identical key`() {
        assertTrue(profile(fingerprint(key1)).hostKeyMatches(fingerprint(key1)))
    }

    @Test
    fun `changed key does not match`() {
        assertFalse(profile(fingerprint(key1)).hostKeyMatches(fingerprint(key2)))
    }

    @Test
    fun `unpinned profile never matches`() {
        assertFalse(profile(null).hostKeyMatches(fingerprint(key1)))
    }

    @Test
    fun `isValidHostFingerprint accepts OpenSSH sha256`() {
        assertTrue(isValidHostFingerprint(fingerprint(key1)))
        assertFalse(isValidHostFingerprint("SHA256:"))
        assertFalse(isValidHostFingerprint("ssh-rsa AAAA"))
    }
}
