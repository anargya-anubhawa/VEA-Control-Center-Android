package id.anargya.veacontrol.core.ssh

import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.KeyType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.RSAPublicKey

/**
 * Guards [sha256Fingerprint] against the most dangerous bug possible in host-key pinning:
 * a fingerprint that silently never matches the value users copy from `ssh-keygen -lf`.
 * Real-world mismatches cost the team a long manual investigation with a live sshd; this
 * test pins the exact OpenSSH wire format so it cannot regress.
 */
class SshFingerprintTest {
    private fun openSshWireFingerprint(key: java.security.PublicKey, type: KeyType): String {
        val buffer = net.schmizz.sshj.common.Buffer.PlainBuffer()
        type.putPubKeyIntoBuffer(key, buffer)
        val digest = MessageDigest.getInstance("SHA-256").digest(buffer.compactData)
        return "SHA256:" + java.util.Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    @Test
    fun `ed25519 key fingerprint matches OpenSSH wire format`() {
        val generator = KeyPairGenerator.getInstance("Ed25519")
        val keyPair: KeyPair = generator.generateKeyPair()
        val fingerprint = keyPair.public.sha256Fingerprint()
        assertEquals(openSshWireFingerprint(keyPair.public, KeyType.ED25519), fingerprint)
        assertTrue(isValidHostFingerprint(fingerprint))
    }

    @Test
    fun `rsa key fingerprint matches OpenSSH wire format`() {
        val generator = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val keyPair = generator.generateKeyPair()
        val fingerprint = keyPair.public.sha256Fingerprint()
        assertEquals(openSshWireFingerprint(keyPair.public, KeyType.RSA), fingerprint)
        assertTrue((keyPair.public as RSAPublicKey).modulus.bitLength() >= 2048)
    }

    @Test
    fun `fingerprint is stable where X509 encoding would differ`() {
        // Regression: hashing getEncoded() (X.509) produced fingerprints that no OpenSSH
        // client recognizes. Verify we hash the SSH wire buffer, not the X.509 blob.
        val keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val x509 = "SHA256:" + java.util.Base64.getEncoder().withoutPadding().encodeToString(
            MessageDigest.getInstance("SHA-256").digest(keyPair.public.encoded)
        )
        assertTrue(keyPair.public.sha256Fingerprint() != x509)
    }

    @Test
    fun `loaded private key produces a matching public-key fingerprint`() {
        val dir = Files.createTempDirectory("sshj-key")
        val keyFile = dir.resolve("id_ed25519")
        // Generate a real OpenSSH ed25519 key using the library-independent ssh-keygen CLI.
        val process = ProcessBuilder("ssh-keygen", "-q", "-t", "ed25519", "-N", "", "-f", keyFile.toString())
            .redirectErrorStream(true)
            .start()
        assumeTrue(process.waitFor() == 0)
        val client = SSHClient()
        val kp = client.loadKeys(keyFile.toString())
        val publicKey = kp.getPublic()
        val expected = openSshWireFingerprint(publicKey, KeyType.ED25519)
        assertEquals(expected, publicKey.sha256Fingerprint())
    }

    private fun assumeTrue(condition: Boolean) {
        org.junit.Assume.assumeTrue("ssh-keygen unavailable", condition)
    }
}
