package id.anargya.veacontrol.core.ssh

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class FingerprintFormatTest {
    private val raw = ByteArray(32) { (it * 7).toByte() }
    private val fingerprint = "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(raw)

    @Test
    fun `sha256 key digest round-trips through fingerprint format`() {
        assertArrayEquals(raw, fingerprint.toFingerprintBytes())
    }

    @Test
    fun `open ssh sha256 fingerprints are 43 unpadded base64 chars`() {
        assertTrue(isValidHostFingerprint(fingerprint))
        assertFalse(isValidHostFingerprint(fingerprint + "="))
        assertFalse(isValidHostFingerprint(fingerprint.removePrefix("SHA256:")))
    }
}
