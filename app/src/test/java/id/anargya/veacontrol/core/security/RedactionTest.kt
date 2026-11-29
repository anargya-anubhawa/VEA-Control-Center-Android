package id.anargya.veacontrol.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RedactionTest {
    private val password = "hunter2-secret"

    @Test
    fun `password never survives redaction`() {
        val message = "Auth failed for operator using password $password on port 22"
        val redacted = redactAll(message, password)
        assertFalse(redacted.contains(password))
        assertEquals("Auth failed for operator using password *** on port 22", redacted)
    }

    @Test
    fun `multiple secrets are all removed`() {
        val redacted = redactAll("pw=$password key=PRIVATE-KEY-MATERIAL", password, "PRIVATE-KEY-MATERIAL")
        assertFalse(redacted.contains(password))
        assertFalse(redacted.contains("PRIVATE-KEY-MATERIAL"))
    }

    @Test
    fun `null and short secrets are tolerated`() {
        assertEquals("plain", redactAll("plain", null, "a"))
    }

    @Test
    fun `text without secrets is unchanged`() {
        val text = "Host key mismatch. Reconfirm the fingerprint before connecting."
        assertEquals(text, redactAll(text, password))
    }
}
